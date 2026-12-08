package pt.aguiarvieira.jellymusic.playback

import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import pt.aguiarvieira.jellymusic.data.listenbrainz.Listen
import pt.aguiarvieira.jellymusic.data.listenbrainz.ListenBrainzScrobbler
import pt.aguiarvieira.jellymusic.data.listenbrainz.ListenMetadata

/** ListenBrainz counts a listen after half the track or 4 minutes, whichever comes first. */
private const val MAX_LISTEN_THRESHOLD_MS = 4 * 60_000L

/** Lets the timer land just past the threshold, so clock rounding never leaves it a hair short. */
private const val TIMER_SLACK_MS = 500L

/**
 * Watches the player and hands finished listens to [ListenBrainzScrobbler]. A play counts once it
 * has actually been *heard* for long enough: time is measured while playing, so seeking ahead or
 * sitting paused doesn't count. The listen is submitted the moment the threshold is reached (one
 * timer per stretch of playing, no periodic polling). Main thread only.
 */
class ListenTracker(
    private val scrobbler: ListenBrainzScrobbler,
    private val scope: CoroutineScope,
    private val isPlaying: () -> Boolean,
    /** Also told about each qualifying listen (mediaId, start time in ms) — server-side scrobbling. */
    private val onListened: (mediaId: String, startedAtMs: Long) -> Unit = { _, _ -> },
) : Player.Listener {

    private class Play(val mediaId: String, val metadata: ListenMetadata, val startedAtSec: Long) {
        var heardMs = 0L
        var playingSince: Long? = null
        var announced = false
        var recorded = false

        val thresholdMs: Long =
            metadata.durationMs?.takeIf { it > 0 }?.let { minOf(it / 2, MAX_LISTEN_THRESHOLD_MS) }
                ?: MAX_LISTEN_THRESHOLD_MS
    }

    private var play: Play? = null
    private var thresholdJob: Job? = null

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        // The same track re-prepared in place (stream seek reload, player rebuild) is not a new play.
        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED && mediaItem?.mediaId == play?.mediaId) {
            return
        }
        finish()
        play = mediaItem?.let(::newPlay)
        if (isPlaying()) startCounting()
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (isPlaying) startCounting() else stopCounting()
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_ENDED) finish()
    }

    /** Closes the current play (counting it if it qualified). Call when the service goes away. */
    fun finish() {
        stopCounting()
        play = null
    }

    private fun newPlay(item: MediaItem): Play? {
        val meta = item.mediaMetadata
        val title = meta.title?.toString()?.takeIf { it.isNotBlank() } ?: return null
        val artist = meta.artist?.toString()?.takeIf { it.isNotBlank() } ?: return null
        return Play(
            mediaId = item.mediaId,
            metadata = ListenMetadata(
                trackName = title,
                artistName = artist,
                releaseName = meta.albumTitle?.toString()?.takeIf { it.isNotBlank() },
                durationMs = meta.durationMs,
            ),
            startedAtSec = System.currentTimeMillis() / 1000,
        )
    }

    private fun startCounting() {
        val current = play ?: return
        // Already counting (e.g. a player rebuild that never reported the old player pausing): bank it.
        accumulate(current)
        current.playingSince = SystemClock.elapsedRealtime()
        if (!current.announced) {
            current.announced = true
            scrobbler.playingNow(current.metadata)
        }
        if (current.recorded) return
        thresholdJob?.cancel()
        thresholdJob = scope.launch {
            delay((current.thresholdMs - current.heardMs).coerceAtLeast(0L) + TIMER_SLACK_MS)
            accumulate(current)
            current.playingSince = SystemClock.elapsedRealtime()
            recordIfQualified(current)
        }
    }

    private fun stopCounting() {
        thresholdJob?.cancel()
        thresholdJob = null
        val current = play ?: return
        accumulate(current)
        recordIfQualified(current)
    }

    private fun accumulate(play: Play) {
        val since = play.playingSince ?: return
        play.heardMs += SystemClock.elapsedRealtime() - since
        play.playingSince = null
    }

    private fun recordIfQualified(play: Play) {
        if (play.recorded || play.heardMs < play.thresholdMs) return
        play.recorded = true
        scrobbler.recordListen(Listen(play.startedAtSec, play.metadata))
        onListened(play.mediaId, play.startedAtSec * 1000)
    }
}
