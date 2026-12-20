package pt.aguiarvieira.jellymusic.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.DefaultAudioTrackBufferSizeProvider
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import pt.aguiarvieira.jellymusic.domain.model.PlayMethod
import pt.aguiarvieira.jellymusic.BuildConfig
import pt.aguiarvieira.jellymusic.MainActivity
import pt.aguiarvieira.jellymusic.data.listenbrainz.ListenBrainzScrobbler
import pt.aguiarvieira.jellymusic.data.settings.QueueStore
import pt.aguiarvieira.jellymusic.data.settings.SettingsStore
import pt.aguiarvieira.jellymusic.domain.model.PersistedQueue
import pt.aguiarvieira.jellymusic.domain.model.QueueSourceType
import pt.aguiarvieira.jellymusic.domain.model.QueueTrack
import pt.aguiarvieira.jellymusic.domain.model.ReplayGainMode
import pt.aguiarvieira.jellymusic.domain.model.toTrack
import androidx.glance.appwidget.updateAll
import pt.aguiarvieira.jellymusic.widget.NowPlayingWidget
import pt.aguiarvieira.jellymusic.widget.NowPlayingWidgetData
import pt.aguiarvieira.jellymusic.widget.nowPlayingWidgetData
import pt.aguiarvieira.jellymusic.widget.writeNowPlayingWidgetData
import javax.inject.Inject

// Slow heartbeat (only while playing) that keeps the server's "Now Playing" position and resume point
// fresh between events — matters mainly for a long, single, uninterrupted track where no track
// transition fires. Track-boundary/pause/seek reporting is event-driven; this just fills the gaps.
// On mobile data PlaybackReporter batches these, so the tick itself doesn't wake the radio.
private const val PROGRESS_REPORT_INTERVAL_MS = 30_000L

/** How far ahead in the queue to look for the streamed tracks to keep downloaded. */
private const val STREAM_WINDOW_SCAN = 12
private const val TAG = "PlaybackService"

// Custom session commands backing the notification / Android Auto shuffle & repeat buttons.
private const val CMD_TOGGLE_SHUFFLE = "pt.aguiarvieira.jellymusic.TOGGLE_SHUFFLE"
private const val CMD_CYCLE_REPEAT = "pt.aguiarvieira.jellymusic.CYCLE_REPEAT"

/**
 * Max children returned for a single browse node. Android Auto requests all children in one Binder
 * transaction (see [PlaybackService.LibraryCallback.onGetChildren]); this keeps even the largest
 * node (Albums) safely under the ~1MB transaction limit.
 */
private const val MAX_CHILDREN_PER_NODE = 500

/** Upper bound on the blocking final queue write in [PlaybackService.onDestroy]. */
private const val QUEUE_SAVE_TIMEOUT_MS = 1_000L

/** How long a paused session stays a foreground service (media3's default is 10 minutes). */
private const val FOREGROUND_SERVICE_TIMEOUT_MS = 2 * 60_000L

/**
 * How deep into a track "previous" still means *previous track*. Past this point every previous
 * button — widget, player screen, notification, Android Auto, headset — restarts the current track
 * instead. Media3's default is 3s; 5s is the familiar behaviour from most music players.
 */
private const val MAX_SEEK_TO_PREVIOUS_MS = 5_000L

/** Browse nodes whose contents depend on the selected library; re-queried when it changes. */
private val LIBRARY_SCOPED_BROWSE_NODES = listOf(
    MediaItemTree.ROOT_ID,
    MediaItemTree.RECENTLY_PLAYED_ID,
    MediaItemTree.MOST_PLAYED_ID,
    MediaItemTree.RECENTLY_ADDED_ID,
    MediaItemTree.FAVORITES_ID,
    MediaItemTree.ALBUMS_ID,
    MediaItemTree.ARTISTS_ID,
    MediaItemTree.PLAYLISTS_ID,
)

/** Browse nodes carrying the "Continue listening" entry; re-queried when the saved track changes. */
private val RESUME_BEARING_BROWSE_NODES = listOf(
    MediaItemTree.ROOT_ID,
    MediaItemTree.RESUME_ROOT_ID,
)

/**
 * The single [MediaLibraryService] that powers playback on the phone/tablet AND Android Auto. It
 * owns one [ExoPlayer] wrapped in a [MediaLibraryService.MediaLibrarySession]; the browse tree is
 * served from [MediaItemTree].
 */
@UnstableApi
@AndroidEntryPoint
class PlaybackService : MediaLibraryService() {

    @Inject
    lateinit var mediaItemTree: MediaItemTree

    @Inject
    lateinit var queueStore: QueueStore

    @Inject
    lateinit var settingsStore: SettingsStore

    @Inject
    lateinit var playbackReporter: PlaybackReporter

    @Inject
    lateinit var streamCache: StreamCache

    @Inject
    lateinit var listenScrobbler: ListenBrainzScrobbler

    /** Records ListenBrainz listens (a no-op until an account is connected in Settings). */
    private val listenTracker by lazy {
        ListenTracker(
            scrobbler = listenScrobbler,
            scope = serviceScope,
            isPlaying = { player.isPlaying },
            onListened = { mediaId, startedAtMs ->
                playbackReporter.reportListened(mediaId.removePrefix("track/"), startedAtMs)
            },
        )
    }

    @Inject
    lateinit var authRepository: pt.aguiarvieira.jellymusic.domain.repository.AuthRepository

    @Inject
    lateinit var sessionManager: pt.aguiarvieira.jellymusic.data.session.SessionManager

    @Inject
    lateinit var remoteQueueSync: RemoteQueueSync

    @Inject
    lateinit var musicRepository: pt.aguiarvieira.jellymusic.domain.repository.MusicRepository

    /** Extends a queue that's about to end with similar songs (Settings → Autoplay). */
    private val queueAutoplay by lazy {
        QueueAutoplay(
            player = { player },
            repository = musicRepository,
            settingsStore = settingsStore,
            mediaItemTree = mediaItemTree,
            streamCache = streamCache,
            scope = serviceScope,
            trackAt = { i -> if (i in 0 until player.mediaItemCount) queueTrackAt(i).toTrack() else null },
        )
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** The most recent Android Auto search, reused when Auto fetches its result pages. */
    private var lastSearch: Pair<String, List<MediaItem>>? = null
    private lateinit var player: ExoPlayer

    // The session drives `player` through StreamSeekPlayer, so partially-downloaded transcodes can
    // still be seeked (see StreamSeekHandler). Lazy: it needs the injected streamCache.
    private val streamSeeks by lazy { StreamSeekHandler({ player }, streamCache, serviceScope) }
    private lateinit var mediaSession: MediaLibrarySession

    @Inject
    lateinit var albumGainCache: AlbumGainCache

    @Inject
    lateinit var replayGainStatus: ReplayGainStatus

    /** Applies per-track ReplayGain in the audio pipeline; it tracks the playing stream itself. */
    private val gainProcessor = GainAudioProcessor(
        albumGainDb = { albumGainCache.gainDb(it) },
        onApplied = { mediaId, applied -> serviceScope.launch { onGainApplied(mediaId, applied) } },
    )
    private var replayGainMode = ReplayGainMode.TRACK

    // What the processor applied to recently processed tracks, by mediaId. The processor runs ahead of
    // playout, so the next track's entry lands before it's audible; [publishAppliedGain] picks the
    // audible one. Main thread only; bounded, since only the current and next few ever matter.
    private val appliedGains = object : LinkedHashMap<String, AppliedGain>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, AppliedGain>) = size > 16
    }

    private fun onGainApplied(mediaId: String, applied: AppliedGain) {
        appliedGains[mediaId] = applied
        publishAppliedGain()
    }

    /** Publishes the gain of the audible track for the now-playing screen. */
    private fun publishAppliedGain() {
        replayGainStatus.publish(
            // Off bypasses the processor entirely (float output), so it reports no streams — say so here.
            if (replayGainMode == ReplayGainMode.OFF) {
                AppliedGain(GainSource.OFF, null, 0f)
            } else {
                player.currentMediaItem?.mediaId?.let { appliedGains[it] }
            },
        )
    }

    // Whether the current player's audio sink was built with float output. Float output preserves
    // hi-res FLAC fidelity but routes decoded audio down a sink branch that bypasses our custom
    // gain processor (see buildPlayer), so it's only usable when ReplayGain is off. Flipping the
    // ReplayGain toggle therefore requires rebuilding the player in the other mode (rebuildPlayer).
    private var usingFloatOutput = false

    // Track being reported to the server, and its last observed position.
    private var reportedItemId: String? = null
    private var lastPositionMs: Long = 0L

    /** Reports playback lifecycle to Jellyfin (play counts, resume points, now-playing). */
    private val reporterListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            // The same track re-prepared in place (StreamSeekHandler's reload) is not a new play.
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED &&
                mediaItem?.mediaId?.removePrefix("track/") == reportedItemId
            ) {
                return
            }
            reportedItemId?.let { playbackReporter.reportStop(it, lastPositionMs) }
            reportedItemId = mediaItem?.mediaId?.removePrefix("track/")
            lastPositionMs = player.currentPosition
            reportedItemId?.let { playbackReporter.reportStart(it, lastPositionMs, currentPlayMethod()) }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            lastPositionMs = player.currentPosition
            reportedItemId?.let { playbackReporter.reportProgress(it, lastPositionMs, !isPlaying, currentPlayMethod()) }
            setProgressReporting(isPlaying)
            // A pause is when the resume point matters; don't leave it sitting in a mobile-data batch.
            if (!isPlaying) {
                playbackReporter.flush()
                listenScrobbler.flush()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                reportedItemId?.let { playbackReporter.reportStop(it, lastPositionMs) }
                reportedItemId = null
            }
        }

        // A manual scrub jumps the position with no other event, so report it immediately — otherwise
        // the server's resume point/now-playing would stay wrong until the next heartbeat. Auto
        // track-to-track transitions come through onMediaItemTransition, so only handle explicit seeks.
        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            if (reason != Player.DISCONTINUITY_REASON_SEEK) return
            lastPositionMs = newPosition.positionMs
            reportedItemId?.let {
                playbackReporter.reportProgress(it, lastPositionMs, !player.isPlaying, currentPlayMethod())
            }
        }
    }

    private fun currentPlayMethod(): PlayMethod {
        val extras = player.currentMediaItem?.mediaMetadata?.extras
        val transcode = StreamSettingsExtras.settingsFrom(extras).transcode
        val isLocal = StreamSettingsExtras.isLocal(extras)
        return if (transcode && !isLocal) PlayMethod.TRANSCODE else PlayMethod.DIRECT_PLAY
    }

    /**
     * Keeps album gains cached for everything queued, and is the fallback gain path — see
     * [applyGainForCurrentItem]. Shuffle is mirrored for the Auto mode's album-run detection.
     */
    private val gainListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            applyGainForCurrentItem()
            publishAppliedGain()
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) = prefetchAlbumGains()
        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            gainProcessor.shuffleEnabled = shuffleModeEnabled
        }

        // A queue started from an album plays on album gain in Auto mode, even shuffled; an artist
        // mix or song radio always plays on track gain.
        override fun onPlaylistMetadataChanged(mediaMetadata: androidx.media3.common.MediaMetadata) {
            val source = QueueSourceMetadata.fromMetadata(mediaMetadata)
            gainProcessor.queueAlbumId = source?.takeIf { it.type == QueueSourceType.ALBUM }?.id
            gainProcessor.queueIsMix = source?.type == QueueSourceType.ARTIST || source?.type == QueueSourceType.RADIO
            gainProcessor.refresh()
        }
    }

    /**
     * Fetches the album gains of every queued track. Called as soon as the queue changes, so for a new
     * album the gain normally lands before its first samples are processed; if the network is slower
     * than that, the first track starts on its own gain and switches to the album's once it arrives.
     */
    private fun prefetchAlbumGains() {
        val timeline = player.currentTimeline
        val window = Timeline.Window()
        val albumIds = (0 until timeline.windowCount).mapNotNullTo(mutableSetOf()) {
            StreamSettingsExtras.albumIdFrom(timeline.getWindow(it, window).mediaItem.mediaMetadata.extras)
        }
        if (albumIds.isEmpty()) return
        serviceScope.launch { if (albumGainCache.ensure(albumIds)) gainProcessor.refresh() }
    }

    /**
     * DIAGNOSTIC (temporary): logs every audio-sink underrun — the moment the AudioTrack buffer runs
     * dry and playback glitches. `bufferSizeMs` is how much cushion the buffer holds; a small value
     * with `elapsedSinceLastFeedMs` spiking past it is a starved-CPU underrun (our screen-off stutter
     * theory). Correlate these timestamps with the audible stutters, then remove this listener.
     */
    private val underrunLogger = object : AnalyticsListener {
        override fun onAudioUnderrun(
            eventTime: AnalyticsListener.EventTime,
            bufferSize: Int,
            bufferSizeMs: Long,
            elapsedSinceLastFeedMs: Long,
        ) {
            val line = "AUDIO UNDERRUN: bufferSize=$bufferSize bytes, bufferSizeMs=$bufferSizeMs, " +
                "elapsedSinceLastFeedMs=$elapsedSinceLastFeedMs, positionMs=${player.currentPosition}"
            android.util.Log.w(TAG, line)
            recordDiagnostic(line)
        }
    }

    /** Per-track offload diagnostics, visible in release builds too: `adb logcat -s AudioPath`. */
    private val audioPathLogger by lazy { AudioPathLogger(this) }

    /**
     * DIAGNOSTIC (debug builds only): appends a timestamped line to <externalFilesDir>/underruns.log
     * so underruns can be captured with the device **fully disconnected** — no live adb session, which
     * keeps the phone charging/awake and would mask the very low-power state we're hunting. Reproduce
     * unplugged, then pull afterwards (debug build id has the `.debug` suffix):
     *   adb pull /sdcard/Android/data/pt.aguiarvieira.jellymusic.debug/files/underruns.log
     *
     * The log grows without bound, so it must never run in release — [underrunLogger] is only
     * attached in debug builds (see [buildPlayer]) and this is a second guard on the write itself.
     */
    private fun recordDiagnostic(line: String) {
        if (!BuildConfig.DEBUG) return
        serviceScope.launch(Dispatchers.IO) {
            runCatching {
                val stamp = java.text.SimpleDateFormat("HH:mm:ss.SSS", java.util.Locale.US)
                    .format(java.util.Date())
                java.io.File(getExternalFilesDir(null), "underruns.log").appendText("$stamp  $line\n")
            }
        }
    }

    /**
     * Points [gainProcessor] at the current track — but only until the
     * processor starts resolving tracks from the audio stream itself (see [GainAudioProcessor]). This
     * transition-time path fires after the new track's audio has already been processed, so once the
     * processor follows streams, applying it here would only reintroduce that lag.
     */
    private fun applyGainForCurrentItem() {
        if (gainProcessor.followsStreams) return
        gainProcessor.setStream(player.currentTimeline, player.currentMediaItemIndex)
    }

    /**
     * Tells the [streamCache] which streamed tracks to keep downloaded: the current one and the next
     * few in play order (following shuffle and repeat).
     */
    private val streamWindowListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = updateStreamWindow()
        override fun onTimelineChanged(timeline: Timeline, reason: Int) = updateStreamWindow()
        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = updateStreamWindow()
        override fun onRepeatModeChanged(repeatMode: Int) = updateStreamWindow()
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = updateStreamWindow()
    }

    private fun updateStreamWindow() {
        // Only look ahead once there's intent to play: a queue restored at launch, sitting paused,
        // shouldn't download anything. A pause mid-queue keeps the window as it was.
        if (player.currentTimeline.isEmpty || player.playWhenReady) {
            streamCache.setWindow(player.upcomingStreamTrackIds(STREAM_WINDOW_SCAN))
        }
    }

    /**
     * Keeps the shuffle/repeat buttons' icons in sync with the player (whatever toggled them — the
     * in-app UI, the notification, or Android Auto) and persists the modes so they survive a restart.
     */
    private val modeListener = object : Player.Listener {
        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = onPlaybackModesChanged()
        override fun onRepeatModeChanged(repeatMode: Int) = onPlaybackModesChanged()
    }

    private fun onPlaybackModesChanged() {
        android.util.Log.d(TAG, "playback modes changed: shuffle=${player.shuffleModeEnabled} repeat=${player.repeatMode}")
        mediaSession.setMediaButtonPreferences(mediaButtonPreferences())
        serviceScope.launch { settingsStore.setPlaybackModes(player.shuffleModeEnabled, player.repeatMode) }
    }

    /**
     * Mirrors the player's now-playing state into the home-screen widget's store and refreshes it.
     * The widget renders from that store (not a live player), so it must be kept current here — the
     * one place always alive during playback.
     */
    private val widgetListener = object : Player.Listener {
        override fun onMediaMetadataChanged(mediaMetadata: androidx.media3.common.MediaMetadata) = pushWidgetUpdate()
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = pushWidgetUpdate()
        override fun onIsPlayingChanged(isPlaying: Boolean) = pushWidgetUpdate()
        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) = pushWidgetUpdate()
        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = pushWidgetUpdate()
        override fun onRepeatModeChanged(repeatMode: Int) = pushWidgetUpdate()
    }

    /** Last snapshot pushed to the widget; main thread only. */
    private var lastWidgetData: NowPlayingWidgetData? = null

    private fun pushWidgetUpdate() {
        val data = player.nowPlayingWidgetData()
        // Most of the events above (timeline/metadata updates especially) fire several times per
        // track without changing anything the widget shows. Each push is a DataStore write plus a
        // Glance recomposition and RemoteViews round-trip to the launcher, so skip the no-ops.
        if (data == lastWidgetData) return
        lastWidgetData = data
        serviceScope.launch {
            // The write is what actually refreshes the widget: its composition collects this store as
            // state (see NowPlayingWidget), so a write recomposes the live session. updateAll() stays
            // as a belt-and-suspenders trigger for the case where no session is currently running.
            applicationContext.writeNowPlayingWidgetData(data)
            NowPlayingWidget().updateAll(applicationContext)
        }
    }

    /**
     * Persists the play queue on every change, whoever caused it.
     *
     * This has to live in the service, not in the app-side [PlaybackConnection]: Android Auto drives
     * this same player with no app UI alive, so with persistence on the UI side a queue picked in the
     * car was never written. Both restore paths — [onPlaybackResumption] on reconnect and the app's
     * restore-on-launch — then replayed whatever the phone had saved last, making an Auto selection
     * look like a throwaway session.
     */
    private val queuePersistenceListener = object : Player.Listener {
        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) =
            persistQueueIfChanged()

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) =
            persistQueueIfChanged(syncRemote = true)

        // Pausing is exactly when the resume point matters, and the position has moved since the last
        // structural change — so save it even though the queue itself is untouched.
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!isPlaying) persistQueue(syncRemote = true)
        }

        // The queue's origin is saved with it, so a restored queue still knows what it was playing.
        override fun onPlaylistMetadataChanged(mediaMetadata: androidx.media3.common.MediaMetadata) =
            persistQueue()
    }

    private var lastPersistedCount = -1
    private var lastPersistedIndex = -1

    /** Saves only on a real structural change; timeline events fire far more often than that. */
    private fun persistQueueIfChanged(syncRemote: Boolean = false) {
        if (player.mediaItemCount == lastPersistedCount && player.currentMediaItemIndex == lastPersistedIndex) return
        persistQueue(syncRemote)
    }

    /**
     * Saves the queue locally; with [syncRemote], also on the server for other clients (track changes,
     * pauses and teardown only — not the periodic resume-point tick).
     */
    private fun persistQueue(syncRemote: Boolean = false) {
        val snapshot = queueSnapshot() ?: return
        if (syncRemote) remoteQueueSync.push(snapshot)
        val trackChanged = player.currentMediaItemIndex != lastPersistedIndex
        lastPersistedCount = player.mediaItemCount
        lastPersistedIndex = player.currentMediaItemIndex
        serviceScope.launch {
            queueStore.save(snapshot)
            // The "Continue listening" entry describes the saved track, so a connected browser
            // (Android Auto) needs to re-read it when that track changes. Best-effort, with the same
            // caveat as LIBRARY_SCOPED_BROWSE_NODES: Auto only re-queries nodes it's looking at.
            if (trackChanged && ::mediaSession.isInitialized) {
                RESUME_BEARING_BROWSE_NODES.forEach {
                    mediaSession.notifyChildrenChanged(it, Int.MAX_VALUE, null)
                }
            }
        }
    }

    /**
     * The current queue as a persistable snapshot, or null when there is nothing worth saving.
     *
     * An empty player never overwrites a stored queue: clearing is an explicit user action that wipes
     * the store itself (see [PlaybackConnection.stop]), while a player is also transiently empty during
     * teardown and while a restore is being loaded in.
     */
    private fun queueSnapshot(): PersistedQueue? {
        val count = player.mediaItemCount
        if (count == 0) return null
        return PersistedQueue(
            items = (0 until count).map(::queueTrackAt),
            index = player.currentMediaItemIndex.coerceAtLeast(0),
            positionMs = player.currentPosition.coerceAtLeast(0L),
            savedAtMs = System.currentTimeMillis(),
            source = QueueSourceMetadata.fromMetadata(player.playlistMetadata),
        )
    }

    /** The queue entry at [i] as its persistable form. */
    private fun queueTrackAt(i: Int): QueueTrack {
        val item = player.getMediaItemAt(i)
        val md = item.mediaMetadata
        return QueueTrack(
            id = item.mediaId.removePrefix("track/"),
            title = md.title?.toString().orEmpty(),
            artist = md.artist?.toString().orEmpty(),
            album = md.albumTitle?.toString(),
            albumId = StreamSettingsExtras.albumIdFrom(md.extras),
            artistId = StreamSettingsExtras.artistIdFrom(md.extras),
            artworkUrl = md.artworkUri?.toString(),
            durationMs = md.durationMs,
            normalizationGainDb = StreamSettingsExtras.gainDbFrom(md.extras),
        )
    }

    /** The custom buttons (expanded-notification overflow + Android Auto), reflecting current state. */
    private fun mediaButtonPreferences(): List<CommandButton> = listOf(
        CommandButton.Builder(
            if (player.shuffleModeEnabled) CommandButton.ICON_SHUFFLE_ON else CommandButton.ICON_SHUFFLE_OFF,
        )
            .setDisplayName(if (player.shuffleModeEnabled) "Shuffle on" else "Shuffle off")
            .setSessionCommand(SessionCommand(CMD_TOGGLE_SHUFFLE, Bundle.EMPTY))
            // Overflow slot only → shows in the expanded notification (not the compact view) and Auto.
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .build(),
        CommandButton.Builder(
            when (player.repeatMode) {
                Player.REPEAT_MODE_ONE -> CommandButton.ICON_REPEAT_ONE
                Player.REPEAT_MODE_ALL -> CommandButton.ICON_REPEAT_ALL
                else -> CommandButton.ICON_REPEAT_OFF
            },
        )
            .setDisplayName(
                when (player.repeatMode) {
                    Player.REPEAT_MODE_ONE -> "Repeat one"
                    Player.REPEAT_MODE_ALL -> "Repeat all"
                    else -> "Repeat off"
                },
            )
            .setSessionCommand(SessionCommand(CMD_CYCLE_REPEAT, Bundle.EMPTY))
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .build(),
    )

    /**
     * Builds an [ExoPlayer] with the ReplayGain [gainProcessor] installed in its audio pipeline, with
     * all playback listeners attached.
     *
     * [floatOutput] selects the audio-sink output mode, and it is a hard either/or with ReplayGain:
     *
     * `false` (int): the decoder emits native integer PCM, everything flows through DefaultAudioSink's
     * *int16* pipeline branch, and the gain processor runs — this is the only mode ReplayGain works in.
     * DefaultAudioSink only adds custom AudioProcessors on the int16 branch: configure() appends our
     * chain solely in the `!shouldUseFloatOutput` case.
     *
     * `true` (float): enabling float output makes MediaCodecAudioRenderer.getMediaFormat() request
     * ENCODING_PCM_FLOAT straight from the decoder (getFormatSupport reports float as supported), which
     * the FLAC decoder honors for every FLAC (16- or 24-bit). That float PCM then trips
     * shouldUseFloatOutput() and takes the branch that appends only ToFloatPcmAudioProcessor and stops
     * — bypassing the gain processor entirely. So float preserves hi-res fidelity (no forced 16-bit
     * downconvert) but silently disables ReplayGain. media3 offers no way to run a custom processor on
     * the float path, hence the mode switch: we use float only while ReplayGain is off.
     */
    private fun buildPlayer(floatOutput: Boolean): ExoPlayer {
        // Constant-bitrate seeking lets ADTS-AAC/MP3 files be scrubbed even though they carry no seek
        // index — this is what makes seeking work on downloaded (transcoded-AAC) tracks, which are
        // played as local progressive files. Without it, seekTo on those is a no-op.
        val extractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setConstantBitrateSeekingAlwaysEnabled(true)
        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(floatOutput)
                .setAudioProcessors(arrayOf(gainProcessor))
                // Ride out audio-thread stalls. The default AudioTrack buffer is ~500ms, but on a busy
                // 2.4GHz environment (Wi-Fi/BT coexistence, screen off) the feed thread can be starved
                // for ~1s at a time — measured via onAudioUnderrun — which drains a 500ms buffer dry and
                // glitches. A 2–5s cushion absorbs those stalls silently. Cost is higher play/pause/skip
                // latency and ~a few MB RAM, both acceptable for a music player.
                .setAudioTrackBufferSizeProvider(
                    DefaultAudioTrackBufferSizeProvider.Builder()
                        .setMinPcmBufferDurationUs(2_500_000)
                        .setMaxPcmBufferDurationUs(5_000_000)
                        .build(),
                )
                .build()
        }
        // Streamed tracks are read from the streaming cache, which downloads each one whole (see
        // StreamCache); downloaded files and anything else go through the default data source.
        val dataSourceFactory = StreamCacheDataSource.Factory(streamCache, DefaultDataSource.Factory(this))
        return ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            // Threshold for Player.seekToPrevious(): below it "previous" steps back a track, above it
            // it restarts the current one. Every previous button in the app goes through
            // seekToPrevious(), so setting it here is what makes them all behave the same.
            .setMaxSeekToPreviousPositionMs(MAX_SEEK_TO_PREVIOUS_MS)
            // Hold a partial wake lock *while playing* so the CPU can't doze mid-track with the screen
            // off and starve the audio pipeline — the classic screen-off stutter. media3 acquires it
            // only during active playback and releases it on pause/stop.
            // LOCAL, not NETWORK: NETWORK adds a Wi-Fi lock that disables Wi-Fi power saving for the
            // whole time music plays. The player never reads the network — StreamCache downloads each
            // track whole in a burst and the radio then sits idle — so that lock bought nothing and was
            // a large, constant battery drain. The CPU wake lock alone keeps those bursts running.
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
            .also {
                // Never select metadata or text tracks: the app reads neither, and DefaultTrackSelector
                // refuses offload whenever any non-audio track is selected. The ADTS extractor always
                // declares an ID3 metadata track (even when the stream has no tag), so transcoded AAC
                // streams were silently kept off offload by it.
                it.trackSelectionParameters = it.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_METADATA, true)
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    .build()
                // Audio offload: the DSP decodes and plays while the CPU sleeps, the single largest
                // battery saving for long screen-off listening (media3 also drops its wake lock while
                // "sleeping for offload"). Only possible in float mode, i.e. ReplayGain off: offload
                // sends the encoded stream straight to the hardware, so no PCM processor can run.
                // Formats/routes the device can't offload silently fall back to normal decoding.
                if (floatOutput) {
                    it.trackSelectionParameters = it.trackSelectionParameters.buildUpon()
                        .setAudioOffloadPreferences(
                            AudioOffloadPreferences.Builder()
                                .setAudioOffloadMode(AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED)
                                .setIsGaplessSupportRequired(true)
                                .build(),
                        )
                        .build()
                }
                it.addAudioOffloadListener(audioPathLogger)
                it.addAnalyticsListener(audioPathLogger)
                it.addListener(reporterListener)
                it.addListener(listenTracker)
                it.addListener(modeListener)
                it.addListener(widgetListener)
                it.addListener(gainListener)
                it.addListener(queuePersistenceListener)
                it.addListener(streamWindowListener)
                it.addListener(queueAutoplay)
                // Keeps songs autoplay appends at the end of a shuffled queue's play order.
                it.setShuffleOrder(AppendingShuffleOrder())
                // Diagnostic only — see [underrunLogger]. Keep it out of release builds entirely.
                if (BuildConfig.DEBUG) it.addAnalyticsListener(underrunLogger)
            }
    }

    /**
     * Detaches every listener [buildPlayer] attached. All of them read the `player` *field*, which by
     * the time a replaced player is released already points at its successor — so any late callback
     * from the dying player would be applied to the live one (e.g. an `onIsPlayingChanged(false)`
     * cancelling the new player's progress heartbeat). Cheap to do, and it removes the dependency on
     * exactly what media3 dispatches during `release()`.
     */
    private fun detachListeners(target: ExoPlayer) {
        target.removeAudioOffloadListener(audioPathLogger)
        target.removeAnalyticsListener(audioPathLogger)
        target.removeListener(reporterListener)
        target.removeListener(listenTracker)
        target.removeListener(modeListener)
        target.removeListener(widgetListener)
        target.removeListener(gainListener)
        target.removeListener(queuePersistenceListener)
        target.removeListener(streamWindowListener)
        target.removeListener(queueAutoplay)
        if (BuildConfig.DEBUG) target.removeAnalyticsListener(underrunLogger)
    }

    /**
     * Swaps the running player for a fresh one built in the given [floatOutput] mode, carrying over the
     * queue, current index, position, play/pause and shuffle/repeat so the switch is as seamless as
     * possible (a brief re-buffer of the current track is unavoidable). Called only when the ReplayGain
     * toggle flips the required audio-sink mode.
     */
    private fun rebuildPlayer(floatOutput: Boolean) {
        val old = player
        val items = (0 until old.mediaItemCount).map { old.getMediaItemAt(it) }
        val index = old.currentMediaItemIndex.coerceAtLeast(0)
        val position = old.currentPosition.coerceAtLeast(0L)
        val resumePlayback = old.playWhenReady
        val shuffle = old.shuffleModeEnabled
        val repeat = old.repeatMode
        val playlistMetadata = old.playlistMetadata

        val fresh = buildPlayer(floatOutput)
        fresh.shuffleModeEnabled = shuffle
        fresh.repeatMode = repeat
        fresh.playlistMetadata = playlistMetadata
        if (items.isNotEmpty()) {
            fresh.setMediaItems(items, index, position)
            fresh.playWhenReady = resumePlayback
            fresh.prepare()
        }
        player = fresh
        usingFloatOutput = floatOutput
        mediaSession.setPlayer(StreamSeekPlayer(fresh, streamSeeks))
        detachListeners(old)
        old.release()
    }

    override fun onCreate() {
        super.onCreate()
        // Once paused, drop out of the foreground after a couple of minutes instead of media3's default
        // 10 (observed lingering 15–28 min). The notification stays and still resumes playback; the
        // system can then stop the idle service and freeze the process sooner.
        setForegroundServiceTimeoutMs(FOREGROUND_SERVICE_TIMEOUT_MS)
        // Start in int (ReplayGain-capable) mode; the replayGainSettings collector below rebuilds
        // into float mode if ReplayGain is off (see buildPlayer / rebuildPlayer). At startup nothing
        // is playing yet, so that initial rebuild is seamless.
        player = buildPlayer(floatOutput = false)
        usingFloatOutput = false

        mediaSession = MediaLibrarySession.Builder(this, StreamSeekPlayer(player, streamSeeks), LibraryCallback())
            .setSessionActivity(openPlayerPendingIntent())
            .build()

        // Restore persisted shuffle/repeat, then keep them (and the buttons) in sync going forward.
        // Setting the modes here also refreshes the layout via [modeListener] when they differ from
        // the player's defaults. Reads the `player` field lazily so it targets whatever player is
        // current if a rebuild races this.
        serviceScope.launch {
            settingsStore.applyRepeatDefaultOnce()
            val modes = settingsStore.playbackModes.first()
            player.shuffleModeEnabled = modes.shuffle
            player.repeatMode = modes.repeatMode
            mediaSession.setMediaButtonPreferences(mediaButtonPreferences())
        }
        pushWidgetUpdate()

        // Load the stored album gains into memory up front, so the first track can use them.
        serviceScope.launch { if (albumGainCache.ensure(emptyList())) gainProcessor.refresh() }

        // Keep ReplayGain settings live: re-apply to the current track whenever the toggle or preamp
        // changes (and once on startup to seed the values). Float output (better hi-res FLAC
        // fidelity) is only possible while ReplayGain is off, so switch the player's audio-sink mode
        // to match whenever the toggle flips.
        serviceScope.launch {
            settingsStore.replayGainSettings.collect { rg ->
                replayGainMode = rg.mode
                gainProcessor.setSettings(rg.mode, rg.preampDb)
                publishAppliedGain()
                val wantFloatOutput = !rg.enabled
                if (wantFloatOutput != usingFloatOutput) rebuildPlayer(floatOutput = wantFloatOutput)
                applyGainForCurrentItem()
            }
        }

        // Library selection is a phone-only action (Android Auto is read-only for it). When it
        // changes in the app, the browse nodes now serve a different library — tell any subscribed
        // browser (Android Auto) to re-query. Note: Auto ignores this for tabs that aren't currently
        // focused (verified in DHU) and only re-reads a node when navigated to, so this is best-effort;
        // the reliable path is Auto re-querying on (re)connect / tab open. Skip the initial emission.
        serviceScope.launch {
            settingsStore.selectedLibrary
                .drop(1)
                .distinctUntilChanged()
                .collect { lib ->
                    android.util.Log.d(TAG, "selectedLibrary changed -> ${lib?.id} (${lib?.name}); notifying browse nodes")
                    LIBRARY_SCOPED_BROWSE_NODES.forEach {
                        mediaSession.notifyChildrenChanged(it, Int.MAX_VALUE, null)
                    }
                }
        }

        // Keep queued items' recorded quality in line with what the streaming cache picks, and send
        // any batched Jellyfin reports whenever it powers the radio up for a download anyway.
        serviceScope.launch { streamCache.pins.collect { player.applyPinnedQualities(it) } }
        // Mobile data → Wi-Fi mid-track: switch the playing track to the better copy once it's fetched.
        StreamUpgradeHandler({ player }, streamCache, serviceScope)
        streamCache.onFetchStarted = {
            playbackReporter.flush()
            listenScrobbler.flush()
        }

        // The progress-report heartbeat is started/stopped by onIsPlayingChanged (see reporterListener)
        // so it only ticks while audio is actually playing — no periodic wakeup sitting paused/stopped.
    }

    /**
     * Runs the progress-report heartbeat for as long as audio is playing, and nothing when it isn't.
     * Driven by [Player.Listener.onIsPlayingChanged]; the job is cancelled the moment playback pauses
     * or stops, so a paused/idle session costs no periodic wakeups.
     */
    private var progressReportJob: Job? = null

    private fun setProgressReporting(playing: Boolean) {
        if (playing) {
            if (progressReportJob?.isActive == true) return
            progressReportJob = serviceScope.launch {
                while (isActive) {
                    delay(PROGRESS_REPORT_INTERVAL_MS)
                    lastPositionMs = player.currentPosition
                    reportedItemId?.let {
                        playbackReporter.reportProgress(it, lastPositionMs, isPaused = false, currentPlayMethod())
                    }
                    // Keep the local resume point fresh too: the queue is otherwise only written on
                    // structural changes, on pause and in onDestroy, so a kill *while playing* would
                    // resume from wherever playback last paused. Piggybacks this existing tick.
                    persistQueue()
                }
            }
        } else {
            progressReportJob?.cancel()
            progressReportJob = null
        }
    }

    /** Tapping the media notification opens the app on the full-screen player. */
    private fun openPlayerPendingIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_OPEN_PLAYER, true)
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession =
        mediaSession

    /**
     * Restores the persisted server session if none is active. Idempotent and cheap when already
     * signed in; needed because the browse/playback entry points can run before (or without) the app
     * UI, which is otherwise the only thing that restores the session.
     */
    private suspend fun ensureSession() {
        if (sessionManager.session.value == null) authRepository.restoreSession()
    }

    /**
     * The persisted queue rebuilt into playable items at its saved index/position, for every
     * cold-resume entry point (see [LibraryCallback.onPlaybackResumption] and
     * [LibraryCallback.onSetMediaItems]). Throws when there is nothing saved, which is how media3
     * expects "not resumable" to be reported.
     *
     * When [isForPlayback] is false the caller only renders metadata, so build just the current item.
     */
    private suspend fun resumeItems(isForPlayback: Boolean): MediaSession.MediaItemsWithStartPosition {
        ensureSession()
        val saved = queueStore.load()
        if (saved == null || saved.items.isEmpty()) {
            throw UnsupportedOperationException("No saved queue to resume")
        }
        val index = saved.index.coerceIn(0, saved.items.lastIndex)
        mediaItemTree.awaitDownloadsLoaded()
        val settings = streamCache.currentStreamSettings()
        val source = if (isForPlayback) saved.items else listOf(saved.items[index])
        val items = source.map { mediaItemTree.trackMediaItem(it.toTrack(), settings) }
        // The player keeps its playlist metadata across setMediaItems, so restore the queue's origin
        // here; the session then loads these items into the same player.
        if (isForPlayback) player.playlistMetadata = QueueSourceMetadata.toMetadata(saved.source)
        return MediaSession.MediaItemsWithStartPosition(
            items,
            if (isForPlayback) index else 0,
            saved.positionMs.coerceAtLeast(0L),
        )
    }

    override fun onDestroy() {
        replayGainStatus.publish(null)
        reportedItemId?.let { playbackReporter.reportStop(it, player.currentPosition) }
        playbackReporter.flush()
        listenTracker.finish()
        streamCache.onFetchStarted = null
        streamCache.setWindow(emptyList())
        // Final snapshot before teardown, so the stored resume point is the position we actually
        // stopped at rather than the last structural change. Bounded and blocking on purpose:
        // [serviceScope] is cancelled just below and the process often dies right after, so a
        // fire-and-forget write here would usually not land.
        queueSnapshot()?.let { snapshot ->
            remoteQueueSync.push(snapshot)
            runBlocking { withTimeoutOrNull(QUEUE_SAVE_TIMEOUT_MS) { queueStore.save(snapshot) } }
        }
        mediaSession.release()
        player.release()
        serviceScope.cancel()
        super.onDestroy()
    }

    private inner class LibraryCallback : MediaLibrarySession.Callback {

        /**
         * Advertise the custom shuffle/repeat commands and publish the initial button layout.
         *
         * The Bluetooth stack is denied shuffle/repeat: over AVRCP, car head units and headsets push
         * their own "player application settings" on connect (typically repeat off), which the stack
         * forwards as setRepeatMode/setShuffleMode — and [modeListener] then persists it as if the
         * user had chosen it. Those modes are user settings, so only a real tap may change them.
         */
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
                .buildUpon()
                .add(SessionCommand(CMD_TOGGLE_SHUFFLE, Bundle.EMPTY))
                .add(SessionCommand(CMD_CYCLE_REPEAT, Bundle.EMPTY))
                .build()
            val isBluetooth = controller.packageName.contains("bluetooth", ignoreCase = true)
            val isLegacy = controller.controllerVersion == MediaSession.ControllerInfo.LEGACY_CONTROLLER_VERSION
            android.util.Log.d(TAG, "onConnect by ${controller.packageName} (legacy=$isLegacy, bluetooth=$isBluetooth)")
            val playerCommands = if (isBluetooth) {
                MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon()
                    .removeAll(Player.COMMAND_SET_REPEAT_MODE, Player.COMMAND_SET_SHUFFLE_MODE)
                    .build()
            } else {
                MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS
            }
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .setAvailablePlayerCommands(playerCommands)
                .setMediaButtonPreferences(mediaButtonPreferences())
                .build()
        }

        /**
         * Diagnostic: log which nodes Android Auto subscribes to and when. Tells us whether AA keeps a
         * live subscription to the top-level tabs (so notifyChildrenChanged could refresh them) or only
         * subscribes to the currently-focused node. Behaviour is otherwise the framework default.
         */
        override fun onSubscribe(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> {
            android.util.Log.d(TAG, "onSubscribe($parentId) by ${browser.packageName}")
            return Futures.immediateFuture(LibraryResult.ofVoid(params))
        }

        override fun onUnsubscribe(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
        ): ListenableFuture<LibraryResult<Void>> {
            android.util.Log.d(TAG, "onUnsubscribe($parentId) by ${browser.packageName}")
            return Futures.immediateFuture(LibraryResult.ofVoid())
        }

        /** Toggle shuffle / cycle repeat when a button is tapped; [modeListener] refreshes the icons. */
        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                CMD_TOGGLE_SHUFFLE -> player.shuffleModeEnabled = !player.shuffleModeEnabled
                CMD_CYCLE_REPEAT -> player.repeatMode = when (player.repeatMode) {
                    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                    else -> Player.REPEAT_MODE_OFF
                }
                else -> return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED))
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        /**
         * Resolve items played from the Android Auto browse tree into playable ones. Media3 strips the
         * stream URI from a MediaItem when it crosses the process boundary, so the raw items Auto sends
         * back carry only their mediaId — [MediaItemTree.resolveForPlayback] re-attaches the URI (and
         * expands an album/playlist mediaId into its tracks). Without this, tapping a track in Auto is
         * a no-op.
         */
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
        ): ListenableFuture<List<MediaItem>> = serviceScope.future {
            ensureSession()
            android.util.Log.d(TAG, "onAddMediaItems: ${mediaItems.map { it.mediaId }}")
            val resolved = mediaItemTree.resolveForPlayback(mediaItems)
            val haveUris = resolved.map { it.localConfiguration?.uri != null }
            android.util.Log.d(TAG, "onAddMediaItems resolved ${resolved.size} items, uris=$haveUris")
            resolved
        }

        /**
         * Play a browse selection. Delegates to [onAddMediaItems] for the normal case, but
         * intercepts the "Continue listening" marker item ([MediaItemTree.RESUME_ITEM_ID]), which
         * stands in for the whole persisted queue and carries no URI of its own: playing it must
         * restore every track *and* the saved index/position, which only this callback can express.
         */
        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = serviceScope.future {
            if (mediaItems.singleOrNull()?.mediaId == MediaItemTree.RESUME_ITEM_ID) {
                android.util.Log.d(TAG, "onSetMediaItems: resuming saved queue")
                return@future resumeItems(isForPlayback = true)
            }
            ensureSession()
            val resolved = mediaItemTree.resolveForPlayback(mediaItems)
            // The app sets the queue's origin itself (QueueSourceMetadata) before replacing the queue;
            // any other controller (Android Auto) starting a queue gets one derived from what it
            // played, so a stale origin from the phone doesn't linger on the car's queue.
            if (controller.packageName != packageName) {
                player.playlistMetadata = QueueSourceMetadata.toMetadata(
                    mediaItemTree.queueSourceFor(mediaItems, resolved),
                )
            }
            MediaSession.MediaItemsWithStartPosition(resolved, startIndex, startPositionMs)
        }

        /**
         * Resume from cold (Bluetooth/media button, or the system's media resumption UI) using the
         * saved queue. Only reachable because the app declares a manifest ACTION_MEDIA_BUTTON
         * receiver — see the comment on it in AndroidManifest.xml.
         *
         * [isForPlayback] is false when the caller only wants metadata to render a resumption
         * affordance (media3 asks this at device boot to populate the notification-tray player), so
         * skip rebuilding the rest of the queue for it.
         */
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            isForPlayback: Boolean,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = serviceScope.future {
            resumeItems(isForPlayback)
        }

        /**
         * Android Auto asks for the "recent" tree when the car connects, to offer resuming without
         * touching the phone. Media3 only answers that itself for the system UI controller, so serve
         * it here: a root whose single child is the "Continue listening" item. With no saved queue
         * there is nothing to resume — fall back to the normal root so the car still gets a library.
         */
        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> {
            if (params?.isRecent != true) {
                return Futures.immediateFuture(LibraryResult.ofItem(mediaItemTree.rootItem(), params))
            }
            return serviceScope.future {
                val hasResume = mediaItemTree.resumeItem() != null
                android.util.Log.d(TAG, "onGetLibraryRoot(isRecent) by ${browser.packageName}, hasResume=$hasResume")
                val root = if (hasResume) mediaItemTree.recentRootItem() else mediaItemTree.rootItem()
                LibraryResult.ofItem(root, params)
            }
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
            serviceScope.future {
                // Android Auto can start this service cold (car connected, app never opened), in which
                // case no Jellyfin session has been restored and every query returns empty. Restore it
                // before serving any browse request so the tree is populated without opening the app.
                // The resume node is the exception: it's served straight from the persisted queue, so
                // don't make the car wait on the network for the one thing it asks for on connect.
                if (parentId != MediaItemTree.RESUME_ROOT_ID) ensureSession()
                // Serve only the requested page (and cap unpaged requests) — see [page].
                val children = mediaItemTree.getChildren(parentId).page(page, pageSize)
                android.util.Log.d(TAG, "onGetChildren($parentId, page=$page, pageSize=$pageSize) -> ${children.size} items")
                LibraryResult.ofItemList(ImmutableList.copyOf(children), params)
            }

        /**
         * Android Auto's search box. The legacy browser API Auto speaks has a single search call that
         * only completes once the session announces the result via notifySearchResultChanged — until
         * then Auto shows a spinner (forever, if we never do). So run the query here, keep the result
         * for the follow-up [onGetSearchResult], and announce it.
         */
        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> = serviceScope.future {
            ensureSession()
            val results = mediaItemTree.search(query)
            lastSearch = query to results
            android.util.Log.d(TAG, "onSearch(\"$query\") by ${browser.packageName} -> ${results.size} items")
            session.notifySearchResultChanged(browser, query, results.size, params)
            LibraryResult.ofVoid(params)
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = serviceScope.future {
            val results = lastSearch?.takeIf { it.first == query }?.second
                ?: run { ensureSession(); mediaItemTree.search(query) }
            val items = results.page(page, pageSize)
            android.util.Log.d(TAG, "onGetSearchResult(\"$query\", page=$page, pageSize=$pageSize) -> ${items.size} items")
            LibraryResult.ofItemList(ImmutableList.copyOf(items), params)
        }
    }

    /**
     * Slices out the requested page. Media3 rejects (as an error, which Auto shows as an empty list)
     * any result larger than `pageSize`, so a paged request — e.g. from Auto's A–Z jump — must get
     * exactly its page, not the whole list. An unpaged request (pageSize = Int.MAX_VALUE, how Auto
     * normally browses) sends everything in one Binder transaction, so cap it at
     * [MAX_CHILDREN_PER_NODE] to stay under the ~1MB transaction limit.
     */
    private fun List<MediaItem>.page(page: Int, pageSize: Int): List<MediaItem> {
        if (pageSize == Int.MAX_VALUE) return take(MAX_CHILDREN_PER_NODE)
        val from = page.toLong() * pageSize
        if (page < 0 || pageSize <= 0 || from >= size) return emptyList()
        return subList(from.toInt(), minOf(size.toLong(), from + pageSize).toInt())
    }
}
