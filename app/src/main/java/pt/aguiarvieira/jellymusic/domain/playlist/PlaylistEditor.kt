package pt.aguiarvieira.jellymusic.domain.playlist

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import pt.aguiarvieira.jellymusic.domain.model.Album
import pt.aguiarvieira.jellymusic.domain.model.Playlist
import pt.aguiarvieira.jellymusic.domain.model.Track
import pt.aguiarvieira.jellymusic.domain.repository.MusicRepository
import javax.inject.Inject
import javax.inject.Singleton

/** Something the user asked to add to a playlist, from a long-press menu. */
sealed interface PlaylistAddTarget {
    /** What the sheet calls it ("Song title", "Album name", …). */
    val label: String
    val artworkUrl: String?

    data class Tracks(val tracks: List<Track>, override val label: String, override val artworkUrl: String?) :
        PlaylistAddTarget

    data class Album(val id: String, override val label: String, override val artworkUrl: String?) :
        PlaylistAddTarget

    data class Artist(val id: String, override val label: String, override val artworkUrl: String?) :
        PlaylistAddTarget

    companion object {
        fun of(track: Track) = Tracks(listOf(track), track.name, track.artworkUrl)
    }
}

/** How an add went: [added] songs went in, [skipped] were already in the playlist. */
data class PlaylistAddResult(val added: Int, val skipped: Int)

/**
 * Playlist edits shared by the add-to-playlist sheet, the manage screen and the playlist page.
 * Every successful edit is announced on [changes] so lists showing playlists can reload.
 */
@Singleton
class PlaylistEditor @Inject constructor(
    private val musicRepository: MusicRepository,
) {
    private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Emits after any playlist was created, renamed, deleted or had songs added/removed. */
    val changes: SharedFlow<Unit> = _changes.asSharedFlow()

    suspend fun playlists(): Result<List<Playlist>> = musicRepository.getPlaylists(libraryId = null)

    /** The songs [target] stands for: an album's tracks, or an artist's whole catalogue (oldest album first). */
    suspend fun resolve(target: PlaylistAddTarget): Result<List<Track>> = when (target) {
        is PlaylistAddTarget.Tracks -> Result.success(target.tracks)
        is PlaylistAddTarget.Album -> musicRepository.getAlbumTracks(target.id)
        is PlaylistAddTarget.Artist -> musicRepository.getArtistAlbums(target.id).mapCatching { albums ->
            artistTracks(albums.sortedWith(compareBy<Album> { it.year ?: Int.MAX_VALUE }.thenBy { it.name }))
        }
    }

    private suspend fun artistTracks(albums: List<Album>): List<Track> = coroutineScope {
        val permits = Semaphore(ALBUM_FETCH_CONCURRENCY)
        albums.map { album ->
            async { permits.withPermit { musicRepository.getAlbumTracks(album.id).getOrThrow() } }
        }.awaitAll().flatten()
    }

    suspend fun create(name: String, tracks: List<Track>, public: Boolean = false): Result<Playlist> =
        musicRepository.createPlaylist(name.trim(), tracks.map { it.id }.distinct(), public).announce()

    suspend fun setPublic(playlistId: String, public: Boolean): Result<Unit> =
        musicRepository.setPlaylistPublic(playlistId, public).announce()

    /** Playlists the user may add songs to (their own; not others' public ones). */
    suspend fun editablePlaylists(): Result<List<Playlist>> = playlists().map { list -> list.filter { it.canEdit } }

    /** One playlist's details, from the list (Subsonic has no cheaper single lookup that includes the owner). */
    suspend fun find(playlistId: String): Playlist? = playlists().getOrNull()?.firstOrNull { it.id == playlistId }

    suspend fun rename(playlistId: String, name: String): Result<Unit> =
        musicRepository.renamePlaylist(playlistId, name.trim()).announce()

    suspend fun delete(playlistId: String): Result<Unit> = musicRepository.deletePlaylist(playlistId).announce()

    /**
     * Appends [tracks] to the playlist, leaving out songs it already holds (and repeats within
     * [tracks]), so adding an album twice doesn't double it up.
     */
    suspend fun add(playlistId: String, tracks: List<Track>): Result<PlaylistAddResult> {
        val existing = musicRepository.getPlaylistTracks(playlistId).getOrElse { return Result.failure(it) }
            .mapTo(HashSet()) { it.id }
        val wanted = tracks.map { it.id }.distinct()
        val fresh = wanted.filterNot { it in existing }
        val result = PlaylistAddResult(added = fresh.size, skipped = tracks.size - fresh.size)
        if (fresh.isEmpty()) return Result.success(result)
        return musicRepository.addToPlaylist(playlistId, fresh).map { result }.announce()
    }

    /** Removes the song at [index] (its position in the playlist, as listed). */
    suspend fun removeAt(playlistId: String, index: Int): Result<Unit> =
        musicRepository.removeFromPlaylist(playlistId, listOf(index)).announce()

    private fun <T> Result<T>.announce(): Result<T> = onSuccess { _changes.tryEmit(Unit) }

    private companion object {
        const val ALBUM_FETCH_CONCURRENCY = 4
    }
}
