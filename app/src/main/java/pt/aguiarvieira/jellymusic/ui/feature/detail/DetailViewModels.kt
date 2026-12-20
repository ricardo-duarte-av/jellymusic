package pt.aguiarvieira.jellymusic.ui.feature.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pt.aguiarvieira.jellymusic.core.image.ImageCacheManager
import pt.aguiarvieira.jellymusic.data.download.FavoriteDownloadSyncManager
import pt.aguiarvieira.jellymusic.domain.model.Album
import pt.aguiarvieira.jellymusic.domain.model.ArtistInfo
import pt.aguiarvieira.jellymusic.domain.model.BackendCapabilities
import pt.aguiarvieira.jellymusic.domain.model.ItemKind
import pt.aguiarvieira.jellymusic.domain.model.Track
import pt.aguiarvieira.jellymusic.domain.playlist.PlaylistEditor
import pt.aguiarvieira.jellymusic.domain.repository.MusicRepository
import pt.aguiarvieira.jellymusic.ui.common.ContentState
import pt.aguiarvieira.jellymusic.ui.common.toContentState
import pt.aguiarvieira.jellymusic.ui.navigation.Routes
import javax.inject.Inject

@HiltViewModel
class AlbumDetailViewModel @Inject constructor(
    private val musicRepository: MusicRepository,
    private val favoriteSyncManager: FavoriteDownloadSyncManager,
    private val imageCache: ImageCacheManager,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val args = savedStateHandle.toRoute<Routes.AlbumDetail>()
    val title: String = args.albumName
    val albumId: String = args.albumId

    /** Cover URL from the grid, used to render the hero before tracks (its usual source) load. */
    val heroArtworkUrl: String? = args.artworkUrl

    private val _tracks = MutableStateFlow<ContentState<List<Track>>>(ContentState.Loading)
    val tracks = _tracks.asStateFlow()

    private val _isFavorite = MutableStateFlow(false)
    val isFavorite = _isFavorite.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing = _isRefreshing.asStateFlow()

    val capabilities: StateFlow<BackendCapabilities> = musicRepository.capabilities

    /** The album's 1–5 star rating (0 = unrated), on servers with ratings. */
    private val _rating = MutableStateFlow(0)
    val rating = _rating.asStateFlow()

    init {
        viewModelScope.launch {
            _tracks.value = musicRepository.getAlbumTracks(args.albumId).toContentState()
        }
        // Servers without ratings answer null at no cost, so no need to wait for capabilities.
        viewModelScope.launch {
            musicRepository.getRating(args.albumId, ItemKind.ALBUM).onSuccess { _rating.value = it ?: 0 }
        }
        viewModelScope.launch {
            musicRepository.getFavorite(args.albumId, ItemKind.ALBUM).onSuccess { _isFavorite.value = it }
        }
    }

    /**
     * Re-fetch tracks + favourite from the server. Picks up a cover art change made on the server
     * (the fresh tracks carry the album's new image tag, so the URL changes and Coil fetches the new
     * cover). Also evicts the current artwork from Coil's cache and cache-busts the reloaded URLs, so
     * a poisoned/corrupt cached image recovers on refresh instead of needing an app cache clear.
     */
    fun refresh() {
        if (_isRefreshing.value) return
        _isRefreshing.value = true
        viewModelScope.launch {
            _tracks.value = musicRepository.getAlbumTracks(args.albumId).refreshArtwork(imageCache)
            musicRepository.getFavorite(args.albumId, ItemKind.ALBUM).onSuccess { _isFavorite.value = it }
            _isRefreshing.value = false
        }
    }

    fun toggleFavorite() =
        toggleFavoriteIn(_isFavorite, musicRepository, favoriteSyncManager, args.albumId, ItemKind.ALBUM)

    fun setRating(rating: Int) {
        val previous = _rating.value
        _rating.value = rating
        viewModelScope.launch {
            musicRepository.setRating(args.albumId, rating).onFailure { _rating.value = previous }
        }
    }

    fun toggleTrackFavorite(track: Track) =
        toggleTrackFavoriteIn(_tracks, musicRepository, favoriteSyncManager, track)
}

@HiltViewModel
class PlaylistDetailViewModel @Inject constructor(
    private val musicRepository: MusicRepository,
    private val favoriteSyncManager: FavoriteDownloadSyncManager,
    private val imageCache: ImageCacheManager,
    private val playlistEditor: PlaylistEditor,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val args = savedStateHandle.toRoute<Routes.PlaylistDetail>()
    val title: String = args.playlistName
    val playlistId: String = args.playlistId

    /** The playlist's own image from the card, if the server has one; the hero prefers it. */
    val heroArtworkUrl: String? = args.artworkUrl

    /** Whether the server can favourite playlists at all. */
    val canFavorite: Boolean = musicRepository.capabilities.value.playlistFavorites

    private val _canEdit = MutableStateFlow(false)

    /**
     * Whether songs can be removed from this playlist: the server edits playlists and this one is
     * the user's own (not someone else's public playlist). False until that's known.
     */
    val canEdit = _canEdit.asStateFlow()

    private val removals = Mutex()

    private val _tracks = MutableStateFlow<ContentState<List<Track>>>(ContentState.Loading)
    val tracks = _tracks.asStateFlow()

    private val _isFavorite = MutableStateFlow(false)
    val isFavorite = _isFavorite.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing = _isRefreshing.asStateFlow()

    init {
        viewModelScope.launch {
            _tracks.value = musicRepository.getPlaylistTracks(args.playlistId).toContentState()
        }
        if (canFavorite) {
            viewModelScope.launch {
                musicRepository.getFavorite(args.playlistId, ItemKind.PLAYLIST).onSuccess { _isFavorite.value = it }
            }
        }
        if (musicRepository.capabilities.value.playlistEditing) {
            viewModelScope.launch { _canEdit.value = playlistEditor.find(args.playlistId)?.canEdit == true }
        }
        // Songs added from elsewhere (the add sheet) or removed here: show the server's new order.
        viewModelScope.launch {
            playlistEditor.changes.collect {
                musicRepository.getPlaylistTracks(args.playlistId).onSuccess { _tracks.value = ContentState.Data(it) }
            }
        }
    }

    /**
     * Removes the song at [index]. It leaves the list at once; a failure puts it back. The reload
     * that follows the edit then brings in the server's order.
     */
    fun removeAt(index: Int) {
        val before = _tracks.value as? ContentState.Data ?: return
        if (index !in before.value.indices) return
        _tracks.value = ContentState.Data(before.value.filterIndexed { i, _ -> i != index })
        viewModelScope.launch {
            // One edit at a time, so each index matches the server's list when it lands.
            removals.withLock {
                playlistEditor.removeAt(args.playlistId, index).onFailure { _tracks.value = before }
            }
        }
    }

    /**
     * Re-fetch the playlist's tracks + favourite from the server (pull-to-refresh). Evicts the
     * current artwork from Coil's cache and cache-busts the reloaded URLs so a poisoned cached cover
     * recovers on refresh.
     */
    fun refresh() {
        if (_isRefreshing.value) return
        _isRefreshing.value = true
        viewModelScope.launch {
            _tracks.value = musicRepository.getPlaylistTracks(args.playlistId).refreshArtwork(imageCache)
            musicRepository.getFavorite(args.playlistId, ItemKind.PLAYLIST).onSuccess { _isFavorite.value = it }
            _isRefreshing.value = false
        }
    }

    fun toggleFavorite() =
        toggleFavoriteIn(_isFavorite, musicRepository, favoriteSyncManager, args.playlistId, ItemKind.PLAYLIST)

    fun toggleTrackFavorite(track: Track) =
        toggleTrackFavoriteIn(_tracks, musicRepository, favoriteSyncManager, track)
}

@HiltViewModel
class ArtistDetailViewModel @Inject constructor(
    private val musicRepository: MusicRepository,
    private val favoriteSyncManager: FavoriteDownloadSyncManager,
    private val imageCache: ImageCacheManager,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val args = savedStateHandle.toRoute<Routes.ArtistDetail>()
    val title: String = args.artistName
    val artistId: String = args.artistId

    /** The artist's image from the tapped card; the avatar shown (and shared-element target). */
    val heroArtworkUrl: String? = args.artworkUrl

    private val _albums = MutableStateFlow<ContentState<List<Album>>>(ContentState.Loading)
    val albums = _albums.asStateFlow()

    private val _isFavorite = MutableStateFlow(false)
    val isFavorite = _isFavorite.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing = _isRefreshing.asStateFlow()

    private val _info = MutableStateFlow<ArtistInfo?>(null)

    /** Biography and similar artists, when the server has them. */
    val info = _info.asStateFlow()

    private val _mixLoading = MutableStateFlow(false)
    val mixLoading = _mixLoading.asStateFlow()

    init {
        viewModelScope.launch {
            _albums.value = musicRepository.getArtistAlbums(args.artistId).toContentState()
        }
        viewModelScope.launch {
            _info.value = musicRepository.getArtistInfo(args.artistId).getOrNull()
        }
        viewModelScope.launch {
            musicRepository.getFavorite(args.artistId, ItemKind.ARTIST).onSuccess { _isFavorite.value = it }
        }
    }

    /**
     * Re-fetch the artist's albums + favourite from the server (pull-to-refresh). Evicts the current
     * album covers from Coil's cache and cache-busts the reloaded URLs so a poisoned cached cover
     * recovers on refresh.
     */
    fun refresh() {
        if (_isRefreshing.value) return
        _isRefreshing.value = true
        viewModelScope.launch {
            _albums.value = musicRepository.getArtistAlbums(args.artistId).refreshAlbumArtwork(imageCache)
            musicRepository.getFavorite(args.artistId, ItemKind.ARTIST).onSuccess { _isFavorite.value = it }
            _isRefreshing.value = false
        }
    }

    fun toggleFavorite() =
        toggleFavoriteIn(_isFavorite, musicRepository, favoriteSyncManager, args.artistId, ItemKind.ARTIST)

    /** Fetches a mix seeded by this artist and hands it to [onReady] (empty when there's none). */
    fun loadMix(onReady: (List<Track>) -> Unit) {
        if (_mixLoading.value) return
        _mixLoading.value = true
        viewModelScope.launch {
            val tracks = musicRepository.getArtistMix(args.artistId).getOrDefault(emptyList())
            _mixLoading.value = false
            onReady(tracks)
        }
    }
}

/**
 * Optimistically flips [itemId]'s favourite state in [flow] and pushes it to the server, reverting
 * on failure. On success, kicks the favourite-download sync so the change is reflected offline.
 * Shared by the detail viewmodels' top-bar heart toggle.
 */
private fun ViewModel.toggleFavoriteIn(
    flow: MutableStateFlow<Boolean>,
    repository: MusicRepository,
    syncManager: FavoriteDownloadSyncManager,
    itemId: String,
    kind: ItemKind,
) {
    val target = !flow.value
    flow.value = target
    viewModelScope.launch {
        repository.setFavorite(itemId, kind, target)
            .onSuccess { syncManager.requestSync() }
            .onFailure { flow.value = !target }
    }
}

/** Optimistically flips one track's favourite state within a track-list state flow. */
private fun ViewModel.toggleTrackFavoriteIn(
    flow: MutableStateFlow<ContentState<List<Track>>>,
    repository: MusicRepository,
    syncManager: FavoriteDownloadSyncManager,
    track: Track,
) {
    val target = !track.isFavorite
    fun setInList(value: Boolean) = flow.update { state ->
        if (state is ContentState.Data) {
            ContentState.Data(state.value.map { if (it.id == track.id) it.copy(isFavorite = value) else it })
        } else {
            state
        }
    }
    setInList(target)
    viewModelScope.launch {
        repository.setFavorite(track.id, ItemKind.TRACK, target)
            .onSuccess { syncManager.requestSync() }
            .onFailure { setInList(!target) }
    }
}

/**
 * On a successful refetch, evicts the items' current artwork from Coil's cache and returns them with
 * a one-shot cache-bust on each URL. Eviction un-poisons a corrupt cached image for every screen;
 * the cache-bust makes the reloaded screen re-request rather than re-show the failed placeholder
 * (Coil latches a failed URL until it changes). On failure the result is passed through untouched.
 */
private suspend fun Result<List<Track>>.refreshArtwork(
    imageCache: ImageCacheManager,
): ContentState<List<Track>> {
    val tracks = getOrNull() ?: return toContentState()
    imageCache.evict(tracks.mapNotNull { it.artworkUrl })
    val bust = System.currentTimeMillis()
    return ContentState.Data(tracks.map { it.copy(artworkUrl = it.artworkUrl?.cacheBust(bust)) })
}

/** [refreshArtwork] for an album list (artist viewer). */
private suspend fun Result<List<Album>>.refreshAlbumArtwork(
    imageCache: ImageCacheManager,
): ContentState<List<Album>> {
    val albums = getOrNull() ?: return toContentState()
    imageCache.evict(albums.mapNotNull { it.artworkUrl })
    val bust = System.currentTimeMillis()
    return ContentState.Data(albums.map { it.copy(artworkUrl = it.artworkUrl?.cacheBust(bust)) })
}

/** Appends a one-shot query param so Coil treats this as a fresh URL, bypassing its cache. */
private fun String.cacheBust(nonce: Long): String =
    this + (if (contains('?')) "&" else "?") + "cb=" + nonce
