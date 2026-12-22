package pt.aguiarvieira.jellymusic.data.routing

import androidx.paging.PagingData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import pt.aguiarvieira.jellymusic.data.repository.JellyfinMusicRepository
import pt.aguiarvieira.jellymusic.data.session.SessionManager
import pt.aguiarvieira.jellymusic.data.subsonic.SubsonicMusicRepository
import pt.aguiarvieira.jellymusic.domain.model.Album
import pt.aguiarvieira.jellymusic.domain.model.AlbumSort
import pt.aguiarvieira.jellymusic.domain.model.Artist
import pt.aguiarvieira.jellymusic.domain.model.ArtistInfo
import pt.aguiarvieira.jellymusic.domain.model.BackendCapabilities
import pt.aguiarvieira.jellymusic.domain.model.Folder
import pt.aguiarvieira.jellymusic.domain.model.FolderContents
import pt.aguiarvieira.jellymusic.domain.model.ItemDetails
import pt.aguiarvieira.jellymusic.domain.model.ItemKind
import pt.aguiarvieira.jellymusic.domain.model.Lyrics
import pt.aguiarvieira.jellymusic.domain.model.Playlist
import pt.aguiarvieira.jellymusic.domain.model.RemoteQueue
import pt.aguiarvieira.jellymusic.domain.model.SearchResults
import pt.aguiarvieira.jellymusic.domain.model.ServerType
import pt.aguiarvieira.jellymusic.domain.model.Track
import pt.aguiarvieira.jellymusic.domain.model.TrackAudioInfo
import pt.aguiarvieira.jellymusic.domain.repository.MusicRepository
import javax.inject.Inject
import javax.inject.Singleton

/** The app's [MusicRepository]: forwards every call to the signed-in server's implementation. */
@Suppress("TooManyFunctions") // one forwarder per repository method
@Singleton
class RoutingMusicRepository @Inject constructor(
    private val sessionManager: SessionManager,
    private val jellyfin: JellyfinMusicRepository,
    private val subsonic: SubsonicMusicRepository,
) : MusicRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val current: MusicRepository
        get() = forType(sessionManager.type)

    private fun forType(type: ServerType?): MusicRepository =
        if (type == ServerType.SUBSONIC) subsonic else jellyfin

    @OptIn(ExperimentalCoroutinesApi::class)
    override val capabilities: StateFlow<BackendCapabilities> = sessionManager.session
        .flatMapLatest { forType(it?.type).capabilities }
        .stateIn(scope, SharingStarted.Eagerly, BackendCapabilities.JELLYFIN)

    override suspend fun getAlbums(
        libraryId: String?,
        sort: AlbumSort,
        descending: Boolean,
        favoritesOnly: Boolean,
    ): Result<List<Album>> = current.getAlbums(libraryId, sort, descending, favoritesOnly)

    override fun albumsPager(
        libraryId: String?,
        sort: AlbumSort,
        descending: Boolean,
        favoritesOnly: Boolean,
    ): Flow<PagingData<Album>> = current.albumsPager(libraryId, sort, descending, favoritesOnly)

    override suspend fun getRecentlyPlayedAlbums(libraryId: String?): Result<List<Album>> =
        current.getRecentlyPlayedAlbums(libraryId)

    override suspend fun getMostPlayedAlbums(libraryId: String?): Result<List<Album>> =
        current.getMostPlayedAlbums(libraryId)

    override suspend fun getRecentlyAddedAlbums(libraryId: String?): Result<List<Album>> =
        current.getRecentlyAddedAlbums(libraryId)

    override suspend fun getArtists(libraryId: String?, favoritesOnly: Boolean): Result<List<Artist>> =
        current.getArtists(libraryId, favoritesOnly)

    override suspend fun getPlaylists(libraryId: String?, favoritesOnly: Boolean): Result<List<Playlist>> =
        current.getPlaylists(libraryId, favoritesOnly)

    override suspend fun getFavoriteTracks(libraryId: String?): Result<List<Track>> =
        current.getFavoriteTracks(libraryId)

    override suspend fun getFavorite(itemId: String, kind: ItemKind): Result<Boolean> =
        current.getFavorite(itemId, kind)

    override suspend fun setFavorite(itemId: String, kind: ItemKind, favorite: Boolean): Result<Unit> =
        current.setFavorite(itemId, kind, favorite)

    override suspend fun getTrackAudioInfo(trackId: String): Result<TrackAudioInfo?> =
        current.getTrackAudioInfo(trackId)

    override suspend fun getItemDetails(itemId: String, kind: ItemKind): Result<ItemDetails> =
        current.getItemDetails(itemId, kind)

    override suspend fun getLyrics(trackId: String): Result<Lyrics?> = current.getLyrics(trackId)

    override suspend fun getAlbumTracks(albumId: String): Result<List<Track>> = current.getAlbumTracks(albumId)

    override suspend fun getNormalizationGains(itemIds: Collection<String>): Result<Map<String, Float?>> =
        current.getNormalizationGains(itemIds)

    override suspend fun getArtistAlbums(artistId: String): Result<List<Album>> = current.getArtistAlbums(artistId)

    override suspend fun getPlaylistTracks(playlistId: String): Result<List<Track>> =
        current.getPlaylistTracks(playlistId)

    override suspend fun search(query: String, libraryId: String?): Result<SearchResults> =
        current.search(query, libraryId)

    override suspend fun getRating(itemId: String, kind: ItemKind): Result<Int?> = current.getRating(itemId, kind)

    override suspend fun setRating(itemId: String, rating: Int): Result<Unit> = current.setRating(itemId, rating)

    override suspend fun getArtistInfo(artistId: String): Result<ArtistInfo?> = current.getArtistInfo(artistId)

    override suspend fun getArtistMix(artistId: String): Result<List<Track>> = current.getArtistMix(artistId)

    override suspend fun getTrackMix(track: Track): Result<List<Track>> = current.getTrackMix(track)

    override suspend fun getFolderRoots(libraryId: String?): Result<List<Folder>> = current.getFolderRoots(libraryId)

    override suspend fun getFolder(folderId: String): Result<FolderContents> = current.getFolder(folderId)

    override suspend fun createPlaylist(name: String, trackIds: List<String>, public: Boolean): Result<Playlist> =
        current.createPlaylist(name, trackIds, public)

    override suspend fun setPlaylistPublic(playlistId: String, public: Boolean): Result<Unit> =
        current.setPlaylistPublic(playlistId, public)

    override suspend fun renamePlaylist(playlistId: String, name: String): Result<Unit> =
        current.renamePlaylist(playlistId, name)

    override suspend fun deletePlaylist(playlistId: String): Result<Unit> = current.deletePlaylist(playlistId)

    override suspend fun addToPlaylist(playlistId: String, trackIds: List<String>): Result<Unit> =
        current.addToPlaylist(playlistId, trackIds)

    override suspend fun removeFromPlaylist(playlistId: String, indexes: List<Int>): Result<Unit> =
        current.removeFromPlaylist(playlistId, indexes)

    override suspend fun getRemoteQueue(): Result<RemoteQueue?> = current.getRemoteQueue()

    override suspend fun saveRemoteQueue(trackIds: List<String>, currentId: String?, positionMs: Long): Result<Unit> =
        current.saveRemoteQueue(trackIds, currentId, positionMs)
}
