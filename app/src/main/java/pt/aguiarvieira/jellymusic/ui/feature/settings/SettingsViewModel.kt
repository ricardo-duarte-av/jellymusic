package pt.aguiarvieira.jellymusic.ui.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import pt.aguiarvieira.jellymusic.core.image.ImageCacheManager
import pt.aguiarvieira.jellymusic.data.download.FavoriteDownloadSyncManager
import pt.aguiarvieira.jellymusic.data.listenbrainz.ListenBrainzAccount
import pt.aguiarvieira.jellymusic.data.listenbrainz.ListenBrainzConnection
import pt.aguiarvieira.jellymusic.data.listenbrainz.ListenBrainzScrobbler
import pt.aguiarvieira.jellymusic.data.settings.SettingsStore
import pt.aguiarvieira.jellymusic.playback.PlaybackConnection
import pt.aguiarvieira.jellymusic.playback.StreamCache
import pt.aguiarvieira.jellymusic.domain.model.BackendCapabilities
import pt.aguiarvieira.jellymusic.domain.model.UserSession
import pt.aguiarvieira.jellymusic.domain.repository.AuthRepository
import pt.aguiarvieira.jellymusic.domain.repository.MusicRepository
import pt.aguiarvieira.jellymusic.domain.model.AudioCodec
import pt.aguiarvieira.jellymusic.domain.model.DEFAULT_STREAM_CACHE_GB
import pt.aguiarvieira.jellymusic.domain.model.ReplayGainMode
import pt.aguiarvieira.jellymusic.domain.model.ReplayGainSettings
import pt.aguiarvieira.jellymusic.domain.model.StreamSettings
import java.io.IOException
import javax.inject.Inject

/** Progress of connecting a ListenBrainz account from Settings. */
sealed interface ListenBrainzStatus {
    data object Idle : ListenBrainzStatus
    data object Connecting : ListenBrainzStatus
    data class Error(val message: String) : ListenBrainzStatus
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsStore: SettingsStore,
    private val favoriteSyncManager: FavoriteDownloadSyncManager,
    private val imageCache: ImageCacheManager,
    private val streamCache: StreamCache,
    private val listenBrainzAccount: ListenBrainzAccount,
    private val listenBrainz: ListenBrainzScrobbler,
    private val authRepository: AuthRepository,
    private val playbackConnection: PlaybackConnection,
    musicRepository: MusicRepository,
) : ViewModel() {

    /** The signed-in account (shown with a sign-out button). */
    val session: StateFlow<UserSession?> = authRepository.session

    /** What the active server supports (e.g. which transcode codecs it offers). */
    val capabilities: StateFlow<BackendCapabilities> = musicRepository.capabilities

    /** Signs out; the app returns to the connect screen once the session clears. */
    fun signOut() {
        playbackConnection.stop()
        authRepository.logout()
    }

    /** The connected ListenBrainz account, null when not connected. */
    val listenBrainzConnection: StateFlow<ListenBrainzConnection?> = listenBrainzAccount.connection

    /** Listens recorded but not yet sent (offline, or waiting to batch on mobile data). */
    val pendingListens = listenBrainz.pendingCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _listenBrainzStatus = MutableStateFlow<ListenBrainzStatus>(ListenBrainzStatus.Idle)
    val listenBrainzStatus: StateFlow<ListenBrainzStatus> = _listenBrainzStatus.asStateFlow()

    fun connectListenBrainz(token: String) {
        val trimmed = token.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            _listenBrainzStatus.value = ListenBrainzStatus.Connecting
            _listenBrainzStatus.value = try {
                if (listenBrainz.connect(trimmed) != null) {
                    ListenBrainzStatus.Idle
                } else {
                    ListenBrainzStatus.Error("ListenBrainz didn't accept that token.")
                }
            } catch (_: IOException) {
                ListenBrainzStatus.Error("Couldn't reach ListenBrainz. Check your connection.")
            }
        }
    }

    fun disconnectListenBrainz() {
        viewModelScope.launch {
            listenBrainz.disconnect()
            _listenBrainzStatus.value = ListenBrainzStatus.Idle
        }
    }

    val streamSettings = settingsStore.streamSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StreamSettings())

    val mobileStreamSettings = settingsStore.mobileStreamSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StreamSettings())

    val streamCacheGb = settingsStore.streamCacheGb
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DEFAULT_STREAM_CACHE_GB)

    private val _streamCacheUsedBytes = MutableStateFlow<Long?>(null)

    /** Disk used by the streaming cache; null until measured. */
    val streamCacheUsedBytes: StateFlow<Long?> = _streamCacheUsedBytes.asStateFlow()

    init {
        refreshStreamCacheUsage()
        viewModelScope.launch(Dispatchers.IO) { listenBrainzAccount.load() }
    }

    val downloadSettings = settingsStore.downloadSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StreamSettings())

    val replayGainSettings = settingsStore.replayGainSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReplayGainSettings())

    val dynamicAlbumTheme = settingsStore.dynamicAlbumTheme
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val autoplay = settingsStore.autoplay
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val lyricsEnabled = settingsStore.lyricsEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val downloadFavorites = settingsStore.downloadFavorites
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val downloadFavoritesOnMetered = settingsStore.downloadFavoritesOnMetered
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun setReplayGainMode(mode: ReplayGainMode) {
        viewModelScope.launch { settingsStore.setReplayGainMode(mode) }
    }

    fun setReplayGainPreampDb(db: Float) {
        viewModelScope.launch { settingsStore.setReplayGainPreampDb(db) }
    }

    fun setDynamicAlbumTheme(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setDynamicAlbumTheme(enabled) }
    }

    fun setAutoplay(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setAutoplay(enabled) }
    }

    fun setLyricsEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setLyricsEnabled(enabled) }
    }

    fun setDownloadFavorites(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setDownloadFavorites(enabled)
            if (enabled) favoriteSyncManager.requestSync() else favoriteSyncManager.requestDisable()
        }
    }

    fun setDownloadFavoritesOnMetered(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setDownloadFavoritesOnMetered(enabled)
            // Re-run so the favourite worker picks up the new network constraint.
            if (settingsStore.downloadFavorites.first()) favoriteSyncManager.requestSync()
        }
    }

    fun setTranscode(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setStreamTranscode(enabled) }
    }

    fun setCodec(codec: AudioCodec) {
        viewModelScope.launch { settingsStore.setStreamCodec(codec) }
    }

    fun setBitrate(kbps: Int) {
        viewModelScope.launch { settingsStore.setStreamBitrate(kbps) }
    }

    fun setMobileTranscode(enabled: Boolean) = updateMobile { it.copy(transcode = enabled) }

    fun setMobileCodec(codec: AudioCodec) = updateMobile { it.copy(codec = codec) }

    fun setMobileBitrate(kbps: Int) = updateMobile { it.copy(maxBitrateKbps = kbps) }

    private fun updateMobile(change: (StreamSettings) -> StreamSettings) {
        viewModelScope.launch {
            settingsStore.setMobileStreamSettings(change(settingsStore.mobileStreamSettings.first()))
        }
    }

    fun setStreamCacheGb(gb: Int) {
        viewModelScope.launch {
            settingsStore.setStreamCacheGb(gb)
            refreshStreamCacheUsage()
        }
    }

    fun refreshStreamCacheUsage() {
        viewModelScope.launch { _streamCacheUsedBytes.value = streamCache.usedBytes() }
    }

    /** Empties the streaming cache (except the track playing), then invokes [onCleared]. */
    fun clearStreamCache(onCleared: () -> Unit) {
        viewModelScope.launch {
            streamCache.clear()
            _streamCacheUsedBytes.value = streamCache.usedBytes()
            onCleared()
        }
    }

    fun setDownloadTranscode(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setDownloadTranscode(enabled) }
    }

    fun setDownloadCodec(codec: AudioCodec) {
        viewModelScope.launch { settingsStore.setDownloadCodec(codec) }
    }

    fun setDownloadBitrate(kbps: Int) {
        viewModelScope.launch { settingsStore.setDownloadBitrate(kbps) }
    }

    /** Wipes Coil's entire image cache (memory + disk), then invokes [onCleared] on completion. */
    fun clearImageCache(onCleared: () -> Unit) {
        viewModelScope.launch {
            imageCache.clearAll()
            onCleared()
        }
    }
}
