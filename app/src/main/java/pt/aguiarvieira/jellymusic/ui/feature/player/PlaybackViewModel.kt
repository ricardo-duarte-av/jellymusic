package pt.aguiarvieira.jellymusic.ui.feature.player

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import pt.aguiarvieira.jellymusic.domain.model.QueueSource
import pt.aguiarvieira.jellymusic.domain.model.QueueSourceType
import pt.aguiarvieira.jellymusic.domain.model.Lyrics
import pt.aguiarvieira.jellymusic.domain.model.StreamSettings
import pt.aguiarvieira.jellymusic.domain.model.Track
import pt.aguiarvieira.jellymusic.domain.model.TrackAudioInfo
import pt.aguiarvieira.jellymusic.data.download.FavoriteDownloadSyncManager
import pt.aguiarvieira.jellymusic.data.download.LyricsStore
import pt.aguiarvieira.jellymusic.data.settings.SettingsStore
import pt.aguiarvieira.jellymusic.domain.model.BackendCapabilities
import pt.aguiarvieira.jellymusic.domain.model.ItemKind
import pt.aguiarvieira.jellymusic.domain.repository.MusicRepository
import pt.aguiarvieira.jellymusic.playback.PlaybackConnection
import pt.aguiarvieira.jellymusic.playback.ReplayGainStatus
import pt.aguiarvieira.jellymusic.playback.StreamDownloadStatus
import javax.inject.Inject

/** Lyrics availability for the current track: still fetching, none published, or here they are. */
sealed interface LyricsState {
    data object Loading : LyricsState
    data object None : LyricsState
    data class Available(val lyrics: Lyrics) : LyricsState
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlaybackViewModel @Inject constructor(
    private val connection: PlaybackConnection,
    private val musicRepository: MusicRepository,
    private val favoriteSyncManager: FavoriteDownloadSyncManager,
    private val lyricsStore: LyricsStore,
    settingsStore: SettingsStore,
    replayGainStatus: ReplayGainStatus,
    streamDownloadStatus: StreamDownloadStatus,
) : ViewModel() {

    val state = connection.state

    /** The loudness normalization actually applied to the playing track. */
    val appliedGain = replayGainStatus.current
    val progress = connection.progress
    val queue = connection.queue

    /**
     * Downloaded share of the current track, for the seek bars' middle segment; null when there's
     * nothing to show (fully downloaded, cached, or a local file).
     */
    val downloadFraction: StateFlow<Float?> =
        combine(
            connection.state,
            streamDownloadStatus.downloads,
            connection.progress.map { it.durationMs }.distinctUntilChanged(),
        ) { state, downloads, durationMs ->
            if (state.isLocal) null else state.trackId?.let { downloads[it] }?.fraction(durationMs, state.appliedStreamSettings)
        }
            .distinctUntilChanged()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // Favourite state of the currently-playing track. Re-fetched whenever the track changes and
    // flipped optimistically on toggle.
    private val _isFavorite = MutableStateFlow(false)
    val isFavorite: StateFlow<Boolean> = _isFavorite.asStateFlow()

    /** The current track's 1–5 star rating (0 = unrated); only shown when the server has ratings. */
    private val _rating = MutableStateFlow(0)
    val rating: StateFlow<Int> = _rating.asStateFlow()

    val capabilities: StateFlow<BackendCapabilities> = musicRepository.capabilities

    init {
        viewModelScope.launch {
            connection.state.map { it.trackId }.distinctUntilChanged().collectLatest { trackId ->
                _isFavorite.value =
                    trackId?.let { musicRepository.getFavorite(it, ItemKind.TRACK).getOrDefault(false) } ?: false
                // Servers without ratings answer null without a request.
                _rating.value = trackId?.let { musicRepository.getRating(it, ItemKind.TRACK).getOrNull() } ?: 0
            }
        }
    }

    fun setRating(rating: Int) {
        val trackId = state.value.trackId ?: return
        val previous = _rating.value
        _rating.value = rating
        viewModelScope.launch {
            musicRepository.setRating(trackId, rating).onFailure { _rating.value = previous }
        }
    }

    fun toggleFavorite() {
        val trackId = state.value.trackId ?: return
        val target = !_isFavorite.value
        _isFavorite.value = target
        viewModelScope.launch {
            musicRepository.setFavorite(trackId, ItemKind.TRACK, target)
                .onSuccess { favoriteSyncManager.requestSync() }
                .onFailure { _isFavorite.value = !target }
        }
    }

    /**
     * Human-readable quality of the current track: the original file's codec/rate/depth/bitrate, or
     * "original → transcoded" when it is being transcoded. Keyed off the settings the track was
     * *actually* enqueued with (from playback state), not the live settings — flipping transcode in
     * Settings only affects the next track, so the label must not change for the current one.
     */
    val qualityLabel: StateFlow<String?> =
        connection.state
            .map { Triple(it.trackId, it.appliedStreamSettings, it.isLocal) }
            .distinctUntilChanged()
            .mapLatest { (trackId, settings, isLocal) ->
                if (trackId == null) {
                    null
                } else {
                    // A downloaded transcoded file already IS the transcoded format, so the server's
                    // original details are irrelevant; skip the (possibly offline) fetch.
                    val info = if (isLocal && settings.transcode) {
                        null
                    } else {
                        musicRepository.getTrackAudioInfo(trackId).getOrNull()
                    }
                    buildQualityLabel(info, settings, isLocal)
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * Lyrics for the current track, refetched whenever the track changes. Kept out of
     * [PlaybackUiState] because it is a UI-only concern the playback service knows nothing about.
     */
    val lyrics: StateFlow<LyricsState> =
        combine(
            connection.state.map { it.trackId }.distinctUntilChanged(),
            settingsStore.lyricsEnabled,
        ) { trackId, enabled -> trackId.takeIf { enabled } }
            .distinctUntilChanged()
            .mapLatest { trackId ->
                // Null covers both "nothing playing" and "lyrics switched off" — no fetch either way.
                if (trackId == null) {
                    LyricsState.None
                } else {
                    // Lyrics saved with a download show at once and offline; otherwise ask the server.
                    (lyricsStore.load(trackId) ?: musicRepository.getLyrics(trackId).getOrNull())
                        ?.let { LyricsState.Available(it) }
                        ?: LyricsState.None
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LyricsState.Loading)

    fun play(tracks: List<Track>, startIndex: Int, source: QueueSource? = null) =
        connection.playTracks(tracks, startIndex, source = source)
    /**
     * Song radio: plays [track] at once, then fetches songs similar to it and queues them behind it,
     * so a song tapped in search doesn't end in silence (or loop alone on repeat).
     */
    fun playRadio(track: Track) {
        val source = QueueSource(QueueSourceType.RADIO, track.id, listOfNotNull(track.name, track.artist).joinToString(" · "))
        connection.playTracks(listOf(track), 0, source = source)
        viewModelScope.launch {
            musicRepository.getTrackMix(track)
                .onSuccess { connection.appendIfSource(source, it) }
                .onFailure { Log.w("PlaybackViewModel", "song radio for ${track.id} failed", it) }
        }
    }
    fun playShuffled(tracks: List<Track>, source: QueueSource? = null) =
        connection.playTracksShuffled(tracks, source)
    fun togglePlayPause() = connection.togglePlayPause()
    fun stop() = connection.stop()
    fun next() = connection.next()
    fun previous() = connection.previous()
    fun seekTo(positionMs: Long) = connection.seekTo(positionMs)
    fun toggleShuffle() = connection.toggleShuffle()
    fun cycleRepeat() = connection.cycleRepeat()
    fun playIndex(index: Int) = connection.playIndex(index)
    fun removeFromQueue(index: Int) = connection.removeFromQueue(index)

    private fun buildQualityLabel(info: TrackAudioInfo?, settings: StreamSettings, isLocal: Boolean): String? {
        val original = formatOriginal(info)
        val transcoded = "${settings.codec.label} ${settings.maxBitrateKbps} kbps"
        return when {
            // Downloaded transcoded file: you're hearing the transcoded format itself.
            settings.transcode && isLocal -> transcoded
            // Streaming with transcode: original file, transcoded on the fly.
            settings.transcode && original != null -> "$original  →  $transcoded"
            settings.transcode -> "→  $transcoded"
            // Original (streamed or downloaded original).
            else -> original
        }
    }

    private fun formatOriginal(info: TrackAudioInfo?): String? {
        if (info == null) return null
        val parts = buildList {
            info.codec?.let { add(it.uppercase()) }
            info.sampleRateHz?.let { add("%.1f kHz".format(it / 1000.0)) }
            info.bitDepth?.let { add("$it-bit") }
            info.bitrateKbps?.let { add("$it kbps") }
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }
}
