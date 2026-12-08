package pt.aguiarvieira.jellymusic.domain.repository

import androidx.paging.PagingData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import pt.aguiarvieira.jellymusic.domain.model.Album
import pt.aguiarvieira.jellymusic.domain.model.AlbumSort
import pt.aguiarvieira.jellymusic.domain.model.Artist
import pt.aguiarvieira.jellymusic.domain.model.BackendCapabilities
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
}
