package pt.aguiarvieira.jellymusic.domain.repository

import androidx.paging.PagingData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import pt.aguiarvieira.jellymusic.domain.model.Album
import pt.aguiarvieira.jellymusic.domain.model.AlbumSort
import pt.aguiarvieira.jellymusic.domain.model.Artist
import pt.aguiarvieira.jellymusic.domain.model.ArtistInfo
import pt.aguiarvieira.jellymusic.domain.model.Folder
import pt.aguiarvieira.jellymusic.domain.model.FolderContents
import pt.aguiarvieira.jellymusic.domain.model.RemoteQueue
import pt.aguiarvieira.jellymusic.domain.model.BackendCapabilities
import pt.aguiarvieira.jellymusic.domain.model.ItemDetails
import pt.aguiarvieira.jellymusic.domain.model.ItemKind
import pt.aguiarvieira.jellymusic.domain.model.Lyrics
import pt.aguiarvieira.jellymusic.domain.model.Playlist
import pt.aguiarvieira.jellymusic.domain.model.SearchResults
import pt.aguiarvieira.jellymusic.domain.model.Track
import pt.aguiarvieira.jellymusic.domain.model.TrackAudioInfo

/**
 * Reads music content from the active server session (Jellyfin or Subsonic). A `null` (or "all music") library id means
 * "search across every music library".
 */
@Suppress("TooManyFunctions") // the app's single content API
interface MusicRepository {
    /** What the active server supports; the UI hides the rest. */
    val capabilities: StateFlow<BackendCapabilities>

    suspend fun getAlbums(
        libraryId: String?,
        sort: AlbumSort = AlbumSort.DEFAULT,
        descending: Boolean = false,
        favoritesOnly: Boolean = false,
    ): Result<List<Album>>

    /** Paged album stream (first page renders fast); reflects [libraryId]/[sort]/[descending]. */
    fun albumsPager(
        libraryId: String?,
        sort: AlbumSort,
        descending: Boolean,
        favoritesOnly: Boolean = false,
    ): Flow<PagingData<Album>>

    /**
     * Albums ordered by Jellyfin's server-side play history (most recently played first). Backed by
     * each item's `UserData.LastPlayedDate`, which JellyMusic itself keeps current via
     * [pt.aguiarvieira.jellymusic.playback.PlaybackReporter]. Used by the Android Auto home nodes.
     */
    suspend fun getRecentlyPlayedAlbums(libraryId: String?): Result<List<Album>>

    /** Albums ordered by highest server-side play count (`UserData.PlayCount`). */
    suspend fun getMostPlayedAlbums(libraryId: String?): Result<List<Album>>

    /** Albums ordered by most recently added to the server (`DateCreated`). */
    suspend fun getRecentlyAddedAlbums(libraryId: String?): Result<List<Album>>
    suspend fun getArtists(libraryId: String?, favoritesOnly: Boolean = false): Result<List<Artist>>
    suspend fun getPlaylists(libraryId: String?, favoritesOnly: Boolean = false): Result<List<Playlist>>

    /** The user's favourite tracks (individual hearted songs) in [libraryId], or all music when null. */
    suspend fun getFavoriteTracks(libraryId: String?): Result<List<Track>>

    /** Reads the current favourite state of a single item of [kind]. */
    suspend fun getFavorite(itemId: String, kind: ItemKind): Result<Boolean>

    /** Adds or removes [itemId] from the user's favourites (Subsonic: starred items). */
    suspend fun setFavorite(itemId: String, kind: ItemKind, favorite: Boolean): Result<Unit>

    /** Original audio-stream details (codec/sample rate/bit depth/bitrate) for a track. */
    suspend fun getTrackAudioInfo(trackId: String): Result<TrackAudioInfo?>

    /** Everything the server knows about a track, album or playlist, for its info sheet. */
    suspend fun getItemDetails(itemId: String, kind: ItemKind): Result<ItemDetails>

    /**
     * The track's lyrics, or `null` when the server has none for it (a 404, which is the common
     * case and not an error). May be plain text or synchronized — see [Lyrics.synced].
     */
    suspend fun getLyrics(trackId: String): Result<Lyrics?>

    suspend fun getAlbumTracks(albumId: String): Result<List<Track>>

    /**
     * Jellyfin's LUFS `NormalizationGain` (dB) for each of [itemIds] — for albums, the album gain.
     * Every requested id the server returns is in the map, with null when it has no gain.
     */
    suspend fun getNormalizationGains(itemIds: Collection<String>): Result<Map<String, Float?>>
    suspend fun getArtistAlbums(artistId: String): Result<List<Album>>
    suspend fun getPlaylistTracks(playlistId: String): Result<List<Track>>

    /** Searches tracks/albums/artists/playlists in [libraryId] (or all music) for [query]. */
    suspend fun search(query: String, libraryId: String?): Result<SearchResults>

    // --- Server-specific extras. Defaults mean "not supported"; check [capabilities] first. ---

    /** The user's 1–5 star rating of [itemId], or null when unrated. */
    suspend fun getRating(itemId: String, kind: ItemKind): Result<Int?> = Result.success(null)

    /** Sets the user's 1–5 star rating on [itemId]; 0 clears it. */
    suspend fun setRating(itemId: String, rating: Int): Result<Unit> = unsupported()

    /** Biography and similar artists, or null when the server has nothing. */
    suspend fun getArtistInfo(artistId: String): Result<ArtistInfo?> = Result.success(null)

    /** A playable mix seeded by an artist (similar songs, top songs, or the artist's own tracks). */
    suspend fun getArtistMix(artistId: String): Result<List<Track>> = unsupported()

    /**
     * A "song radio" seeded by [track]: songs similar to it, falling back to an artist mix. Never
     * contains [track] itself — the caller plays it first and appends this behind it.
     */
    suspend fun getTrackMix(track: Track): Result<List<Track>> = unsupported()

    /** Top-level folders of [libraryId] (or all music folders when null). */
    suspend fun getFolderRoots(libraryId: String?): Result<List<Folder>> = unsupported()

    /** One folder's subfolders and tracks. */
    suspend fun getFolder(folderId: String): Result<FolderContents> = unsupported()

    /**
     * Creates a playlist named [name] holding [trackIds] (may be empty) and returns it. Check
     * [BackendCapabilities.playlistEditing] first, like the other playlist edits below.
     */
    suspend fun createPlaylist(name: String, trackIds: List<String>, public: Boolean = false): Result<Playlist> =
        unsupported()

    /** Makes the playlist visible to other users of the server, or private again. */
    suspend fun setPlaylistPublic(playlistId: String, public: Boolean): Result<Unit> = unsupported()

    suspend fun renamePlaylist(playlistId: String, name: String): Result<Unit> = unsupported()

    suspend fun deletePlaylist(playlistId: String): Result<Unit> = unsupported()

    /** Appends [trackIds] to the end of the playlist, in order. */
    suspend fun addToPlaylist(playlistId: String, trackIds: List<String>): Result<Unit> = unsupported()

    /** Removes the songs at [indexes] (0-based positions in the playlist, so duplicates are addressable). */
    suspend fun removeFromPlaylist(playlistId: String, indexes: List<Int>): Result<Unit> = unsupported()

    /** The queue saved on the server (by any client), or null when there is none. */
    suspend fun getRemoteQueue(): Result<RemoteQueue?> = Result.success(null)

    /** Saves the current queue on the server so other clients can pick it up. */
    suspend fun saveRemoteQueue(trackIds: List<String>, currentId: String?, positionMs: Long): Result<Unit> =
        Result.success(Unit)
}

private fun <T> unsupported(): Result<T> =
    Result.failure(UnsupportedOperationException("Not supported by this server"))
