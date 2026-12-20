package pt.aguiarvieira.jellymusic.domain.playlist

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import pt.aguiarvieira.jellymusic.domain.model.Playlist
import pt.aguiarvieira.jellymusic.domain.model.Track
import pt.aguiarvieira.jellymusic.domain.repository.MusicRepository
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** Tiles in a full playlist mosaic (2×2). */
const val COLLAGE_SIZE = 4

/**
 * The covers for a playlist mosaic: the first song of each distinct album, in playlist order, up to
 * [COLLAGE_SIZE]. Keyed on the album rather than the cover URL, since some servers (Gonic) give every
 * song its own cover id, so five whole albums still yield four different covers. Songs without
 * artwork are skipped.
 */
fun collageCovers(tracks: List<Track>): List<String> = tracks
    .filter { it.artworkUrl != null }
    .distinctBy { it.albumId ?: it.album ?: it.id }
    .take(COLLAGE_SIZE)
    .mapNotNull { it.artworkUrl }

/**
 * Cover mosaics for playlists the server gives no image (Gonic). Built on request — only for
 * playlists actually on screen — from the playlist's songs, and kept in memory until the playlist's
 * [Playlist.changedAt] or track count says it was edited.
 */
@Singleton
class PlaylistCollageLoader @Inject constructor(
    private val musicRepository: MusicRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val permits = Semaphore(CONCURRENCY)

    /** Version key per playlist id for loads in flight or done, so each version is fetched once. */
    private val requested = ConcurrentHashMap<String, String>()

    private val _covers = MutableStateFlow<Map<String, Collage>>(emptyMap())

    /** Playlist id → its mosaic covers (possibly empty), for the version last loaded. */
    val covers: StateFlow<Map<String, Collage>> = _covers.asStateFlow()

    /** Loads [playlist]'s mosaic unless the server has its own image or this version is already loaded. */
    fun request(playlist: Playlist) {
        if (playlist.artworkUrl != null) return
        val key = playlist.versionKey()
        if (requested.put(playlist.id, key) == key) return
        scope.launch {
            val tracks = permits.withPermit { musicRepository.getPlaylistTracks(playlist.id) }
            tracks.onSuccess { list ->
                _covers.update { it + (playlist.id to Collage(key, collageCovers(list))) }
            }.onFailure {
                // Offline or a hiccup: forget the attempt so the next time it's shown tries again.
                requested.remove(playlist.id, key)
            }
        }
    }

    /**
     * Requests the mosaics of every playlist in [playlists] that has no image, waits up to [waitMs]
     * for them, and returns what's loaded by then (playlist id → covers). Playlists still loading are
     * missing from the result; they are there on the next call.
     */
    suspend fun awaitCovers(playlists: List<Playlist>, waitMs: Long): Map<String, List<String>> {
        val missing = playlists.filter { it.artworkUrl == null }
        if (missing.isEmpty()) return emptyMap()
        missing.forEach(::request)
        withTimeoutOrNull(waitMs) { covers.first { loaded -> missing.all { it.id in loaded } } }
        val loaded = covers.value
        return missing.mapNotNull { p -> loaded[p.id]?.let { p.id to it.urls } }.toMap()
    }

    data class Collage(val key: String, val urls: List<String>)

    private companion object {
        const val CONCURRENCY = 4
    }
}

private fun Playlist.versionKey(): String = "${changedAt.orEmpty()}|${trackCount ?: -1}"
