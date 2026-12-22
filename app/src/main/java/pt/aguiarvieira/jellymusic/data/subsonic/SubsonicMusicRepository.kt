package pt.aguiarvieira.jellymusic.data.subsonic

import androidx.paging.ExperimentalPagingApi
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import pt.aguiarvieira.jellymusic.core.util.Logx
import pt.aguiarvieira.jellymusic.data.db.JellyMusicDatabase
import pt.aguiarvieira.jellymusic.data.db.toAlbum
import pt.aguiarvieira.jellymusic.data.db.toArtist
import pt.aguiarvieira.jellymusic.data.db.toCached
import pt.aguiarvieira.jellymusic.data.db.toDomainTrack
import pt.aguiarvieira.jellymusic.data.db.toPlaylist
import pt.aguiarvieira.jellymusic.domain.model.Album
import pt.aguiarvieira.jellymusic.domain.model.AlbumSort
import pt.aguiarvieira.jellymusic.domain.model.Artist
import pt.aguiarvieira.jellymusic.domain.model.ArtistInfo
import pt.aguiarvieira.jellymusic.domain.model.AudioCodec
import pt.aguiarvieira.jellymusic.domain.model.BackendCapabilities
import pt.aguiarvieira.jellymusic.domain.model.Folder
import pt.aguiarvieira.jellymusic.domain.model.FolderContents
import pt.aguiarvieira.jellymusic.domain.model.ItemDetails
import pt.aguiarvieira.jellymusic.domain.model.ItemKind
import pt.aguiarvieira.jellymusic.domain.model.Lyrics
import pt.aguiarvieira.jellymusic.domain.model.MusicLibrary
import pt.aguiarvieira.jellymusic.domain.model.Playlist
import pt.aguiarvieira.jellymusic.domain.model.RemoteQueue
import pt.aguiarvieira.jellymusic.domain.model.SearchResults
import pt.aguiarvieira.jellymusic.domain.model.ServerType
import pt.aguiarvieira.jellymusic.domain.model.Track
import pt.aguiarvieira.jellymusic.domain.model.TrackAudioInfo
import pt.aguiarvieira.jellymusic.domain.repository.MusicRepository
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

private const val ALBUM_PAGE_SIZE = 100

/** `getAlbumList2` caps `size` at 500. */
private const val ALBUM_LIST_MAX = 500
private const val SEARCH_LIMIT = 40

/**
 * How many results per kind to ask `search3` for before ranking them locally (see [rankedBy]):
 * some servers return unranked substring matches, so the best match can sit far down the list.
 */
private const val SEARCH_FETCH = 500
private const val SMART_NODE_LIMIT = 100
private const val GAIN_LOOKUP_CONCURRENCY = 4
private const val MIX_SIZE = 50
private const val MAX_YEAR = 9999

/**
 * Song ids per playlist request. Edits are GETs with one query parameter per song, so a whole
 * artist's catalogue in one URL would overrun server/proxy URL limits (often 8 KB).
 */
private const val PLAYLIST_EDIT_CHUNK = 100

/** Album sorts `getAlbumList2` can express (the rest are hidden in the UI for Subsonic servers). */
private val SUBSONIC_ALBUM_SORTS = listOf(
    AlbumSort.NAME,
    AlbumSort.ALBUM_ARTIST,
    AlbumSort.DATE_ADDED,
    AlbumSort.DATE_RELEASED,
    AlbumSort.PLAY_COUNT,
    AlbumSort.COMMUNITY_RATING,
    AlbumSort.RANDOM,
)

/** The `getAlbumList2` parameters for a sort (and favourites filter). */
internal fun albumListParams(sort: AlbumSort, descending: Boolean, favoritesOnly: Boolean): List<Pair<String, Any?>> {
    if (favoritesOnly) return listOf("type" to "starred")
    return when (sort) {
        AlbumSort.ALBUM_ARTIST -> listOf("type" to "alphabeticalByArtist")
        AlbumSort.DATE_ADDED -> listOf("type" to "newest")
        AlbumSort.PLAY_COUNT -> listOf("type" to "frequent")
        AlbumSort.RANDOM -> listOf("type" to "random")
        AlbumSort.COMMUNITY_RATING, AlbumSort.CRITIC_RATING -> listOf("type" to "highest")
        // byYear runs fromYear → toYear, so swapping them reverses the order.
        AlbumSort.DATE_RELEASED -> if (descending) {
            listOf("type" to "byYear", "fromYear" to MAX_YEAR, "toYear" to 0)
        } else {
            listOf("type" to "byYear", "fromYear" to 0, "toYear" to MAX_YEAR)
        }
        AlbumSort.NAME, AlbumSort.ID -> listOf("type" to "alphabeticalByName")
    }
}

/** [MusicRepository] for Subsonic / OpenSubsonic servers. */
@Suppress("TooManyFunctions") // the full repository surface plus small per-endpoint helpers
@Singleton
class SubsonicMusicRepository @Inject constructor(
    private val client: SubsonicClient,
    private val urlBuilder: SubsonicUrlBuilder,
    private val database: JellyMusicDatabase,
) : MusicRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mapper = SubsonicMapper(currentUser = { client.session?.userName }, art = urlBuilder::coverArtUrl)

    override val capabilities: StateFlow<BackendCapabilities> = client.extensions
        .map { capabilitiesFor(client.session?.flavor) }
        .stateIn(scope, SharingStarted.Eagerly, capabilitiesFor(null))

    private fun capabilitiesFor(flavor: String?) = BackendCapabilities(
        serverType = ServerType.SUBSONIC,
        albumSorts = SUBSONIC_ALBUM_SORTS,
        reversibleSorts = setOf(AlbumSort.DATE_RELEASED),
        sortLabels = mapOf(AlbumSort.COMMUNITY_RATING to "Rating"),
        playlistFavorites = false,
        playlistEditing = true,
        playlistVisibility = true,
        ratings = true,
        queueSync = true,
        folders = true,
        quickConnect = false,
        // Gonic only has Opus and MP3 transcode profiles; asking it for AAC silently yields Opus.
        transcodeCodecs = if (flavor.equals("gonic", ignoreCase = true)) {
            listOf(AudioCodec.OPUS, AudioCodec.MP3)
        } else {
            AudioCodec.entries
        },
    )

    // ---- Albums ----

    override suspend fun getAlbums(
        libraryId: String?,
        sort: AlbumSort,
        descending: Boolean,
        favoritesOnly: Boolean,
    ): Result<List<Album>> = query {
        val params = albumListParams(sort, descending, favoritesOnly) + folderParam(libraryId)
        val all = mutableListOf<AlbumDto>()
        while (true) {
            val page = albumList(params + listOf("size" to ALBUM_LIST_MAX, "offset" to all.size))
            all += page
            if (page.size < ALBUM_LIST_MAX) break
        }
        all.map(mapper::album)
    }

    @OptIn(ExperimentalPagingApi::class)
    override fun albumsPager(
        libraryId: String?,
        sort: AlbumSort,
        descending: Boolean,
        favoritesOnly: Boolean,
    ): Flow<PagingData<Album>> {
        val queryKey = "${libraryId ?: MusicLibrary.ALL_ID}|${sort.name}|$descending|fav=$favoritesOnly"
        val params = albumListParams(sort, descending, favoritesOnly) + folderParam(libraryId)
        return Pager(
            config = PagingConfig(pageSize = ALBUM_PAGE_SIZE, enablePlaceholders = false),
            remoteMediator = SubsonicAlbumRemoteMediator(database, queryKey) { offset, size ->
                albumList(params + listOf("size" to size, "offset" to offset)).map(mapper::album)
            },
            pagingSourceFactory = { database.albumDao().pagingSource(queryKey) },
        ).flow.map { pagingData -> pagingData.map { it.toAlbum() } }
    }

    override suspend fun getRecentlyPlayedAlbums(libraryId: String?): Result<List<Album>> = smartList("recent", libraryId)

    override suspend fun getMostPlayedAlbums(libraryId: String?): Result<List<Album>> = smartList("frequent", libraryId)

    override suspend fun getRecentlyAddedAlbums(libraryId: String?): Result<List<Album>> = smartList("newest", libraryId)

    private suspend fun smartList(type: String, libraryId: String?) = query {
        albumList(listOf("type" to type, "size" to SMART_NODE_LIMIT) + folderParam(libraryId)).map(mapper::album)
    }

    private suspend fun albumList(params: List<Pair<String, Any?>>): List<AlbumDto> =
        client.get("getAlbumList2", "albumList2", AlbumListDto.serializer(), params)?.album.orEmpty()

    override suspend fun getAlbumTracks(albumId: String): Result<List<Track>> {
        val remote = query {
            val dto = album(albumId)
            dto.song.map(mapper::track)
                // Plain Subsonic songs carry no album artist; the album itself does.
                .map { t ->
                    if (t.albumArtistId != null || dto.artistId == null) t
                    else t.copy(albumArtist = dto.displayArtist?.takeIf { it.isNotBlank() } ?: dto.artist, albumArtistId = dto.artistId)
                }
                .sortedWith(compareBy({ it.discNumber ?: 0 }, { it.trackNumber ?: Int.MAX_VALUE }, { it.name }))
        }
        remote.getOrNull()?.takeIf { it.isNotEmpty() }?.let { return remote }
        val local = database.downloadDao().completedTracksForAlbum(albumId).map { it.toDomainTrack() }
        return if (local.isNotEmpty()) Result.success(local) else remote
    }

    private suspend fun album(albumId: String): AlbumDto =
        client.get("getAlbum", "album", AlbumDto.serializer(), listOf("id" to albumId))
            ?: error("Album $albumId not found")

    override suspend fun getNormalizationGains(itemIds: Collection<String>): Result<Map<String, Float?>> =
        query {
            // Subsonic has no batch lookup; an album's gain rides on each of its songs.
            val permits = Semaphore(GAIN_LOOKUP_CONCURRENCY)
            coroutineScope {
                itemIds.map { id ->
                    async {
                        permits.withPermit {
                            runCatching { album(id) }.getOrNull()?.let { dto ->
                                id to dto.song.firstNotNullOfOrNull { it.replayGain?.albumGain }
                            }
                        }
                    }
                }.awaitAll().filterNotNull().toMap()
            }
        }

    // ---- Artists ----

    override suspend fun getArtists(libraryId: String?, favoritesOnly: Boolean): Result<List<Artist>> {
        if (favoritesOnly) return query { starred()?.artist.orEmpty().map(mapper::artist) }
        val key = libraryId ?: MusicLibrary.ALL_ID
        val remote = query {
            client.get("getArtists", "artists", IndexesDto.serializer(), folderParam(libraryId))
                ?.index.orEmpty().flatMap { it.artist }.map(mapper::artist)
                .sortedBy { it.name.lowercase() }
        }
        remote.getOrNull()?.let { artists ->
            database.browseCacheDao().replaceArtists(key, artists.map { it.toCached(key) })
            return remote
        }
        val cached = database.browseCacheDao().artistsForLibrary(key).map { it.toArtist() }
        return if (cached.isNotEmpty()) Result.success(cached) else remote
    }

    override suspend fun getArtistAlbums(artistId: String): Result<List<Album>> = query {
        artist(artistId).album.map(mapper::album)
            .sortedWith(compareByDescending<Album> { it.year ?: 0 }.thenBy { it.name.lowercase() })
    }

    private suspend fun artist(artistId: String): ArtistDto =
        client.get("getArtist", "artist", ArtistDto.serializer(), listOf("id" to artistId))
            ?: error("Artist $artistId not found")

    override suspend fun getArtistInfo(artistId: String): Result<ArtistInfo?> = query {
        val info = client.get(
            "getArtistInfo2", "artistInfo2", ArtistInfoDto.serializer(), listOf("id" to artistId, "count" to 12),
        ) ?: return@query null
        val bio = info.biography?.stripHtml()?.takeIf { it.isNotBlank() }
        val similar = info.similarArtist.map(mapper::artist)
        if (bio == null && similar.isEmpty()) null else ArtistInfo(biography = bio, similarArtists = similar)
    }

    override suspend fun getArtistMix(artistId: String): Result<List<Track>> = query {
        val similar = runCatching {
            client.get(
                "getSimilarSongs2", "similarSongs2", SongListDto.serializer(),
                listOf("id" to artistId, "count" to MIX_SIZE),
            )?.song.orEmpty()
        }.getOrDefault(emptyList())
        if (similar.isNotEmpty()) return@query similar.map(mapper::track)
        // No similarity data (servers without Last.fm): fall back to the artist's top songs, then
        // to the artist's own catalogue, shuffled.
        val top = runCatching { topSongs(artistId) }.getOrDefault(emptyList())
        if (top.isNotEmpty()) return@query top.map(mapper::track).shuffled()
        artistTracks(artistId).shuffled().take(MIX_SIZE)
    }

    override suspend fun getTrackMix(track: Track): Result<List<Track>> {
        val similar = query {
            client.get(
                "getSimilarSongs", "similarSongs", SongListDto.serializer(),
                listOf("id" to track.id, "count" to MIX_SIZE),
            )?.song.orEmpty().map(mapper::track)
        }.getOrDefault(emptyList())
        // No similarity data (servers without Last.fm, e.g. Gonic): an artist mix of the song's artist.
        val tracks = similar.ifEmpty {
            val artistId = track.artistId ?: return Result.success(emptyList())
            getArtistMix(artistId).getOrElse { return Result.failure(it) }
        }
        return Result.success(tracks.filter { it.id != track.id }.distinctBy { it.id })
    }

    private suspend fun topSongs(artistId: String): List<SongDto> {
        val params = if (SubsonicClient.EXT_TOP_SONGS_BY_ID in client.extensions.value) {
            listOf("id" to artistId, "count" to MIX_SIZE)
        } else {
            listOf("artist" to artist(artistId).name, "count" to MIX_SIZE)
        }
        return client.get("getTopSongs", "topSongs", SongListDto.serializer(), params)?.song.orEmpty()
    }

    private suspend fun artistTracks(artistId: String): List<Track> = coroutineScope {
        artist(artistId).album.map { async { runCatching { album(it.id).song }.getOrDefault(emptyList()) } }
            .awaitAll().flatten().map(mapper::track)
    }

    // ---- Playlists ----

    override suspend fun getPlaylists(libraryId: String?, favoritesOnly: Boolean): Result<List<Playlist>> {
        // Subsonic can't star playlists, so "favourites only" is always empty.
        if (favoritesOnly) return Result.success(emptyList())
        val remote = query { playlists().map(mapper::playlist).sortedBy { it.name.lowercase() } }
        remote.getOrNull()?.let { playlists ->
            database.browseCacheDao().replacePlaylists(playlists.map { it.toCached() })
            return remote
        }
        val cached = database.browseCacheDao().playlists().map { it.toPlaylist() }
        return if (cached.isNotEmpty()) Result.success(cached) else remote
    }

    private suspend fun playlists(): List<PlaylistDto> =
        client.get("getPlaylists", "playlists", PlaylistsDto.serializer())?.playlist.orEmpty()

    override suspend fun getPlaylistTracks(playlistId: String): Result<List<Track>> = query {
        playlist(playlistId)?.entry.orEmpty().map(mapper::track)
    }

    private suspend fun playlist(playlistId: String): PlaylistDto? =
        client.get("getPlaylist", "playlist", PlaylistDto.serializer(), listOf("id" to playlistId))

    override suspend fun createPlaylist(name: String, trackIds: List<String>, public: Boolean): Result<Playlist> = query {
        val chunks = trackIds.chunked(PLAYLIST_EDIT_CHUNK)
        val response = client.call(
            "createPlaylist",
            listOf("name" to name) + chunks.firstOrNull().orEmpty().map { "songId" to it },
        )
        // Servers on API 1.14+ answer with the new playlist; older ones answer with nothing, so
        // look it up: the newest playlist of that name is the one just made.
        val created = client.http.decode(response, "playlist", PlaylistDto.serializer())
            ?: playlists().lastOrNull { it.name == name }
            ?: error("The server didn't return the new playlist")
        chunks.drop(1).forEach { chunk ->
            client.call("updatePlaylist", listOf("playlistId" to created.id) + chunk.map { "songIdToAdd" to it })
        }
        // createPlaylist has no visibility parameter; new playlists start private.
        if (public) client.call("updatePlaylist", listOf("playlistId" to created.id, "public" to true))
        mapper.playlist(created).copy(trackCount = trackIds.size, isPublic = public, canEdit = true)
    }

    override suspend fun setPlaylistPublic(playlistId: String, public: Boolean): Result<Unit> = query {
        client.call("updatePlaylist", listOf("playlistId" to playlistId, "public" to public))
        Unit
    }

    override suspend fun renamePlaylist(playlistId: String, name: String): Result<Unit> = query {
        client.call("updatePlaylist", listOf("playlistId" to playlistId, "name" to name))
        Unit
    }

    override suspend fun deletePlaylist(playlistId: String): Result<Unit> = query {
        client.call("deletePlaylist", listOf("id" to playlistId))
        Unit
    }

    override suspend fun addToPlaylist(playlistId: String, trackIds: List<String>): Result<Unit> = query {
        trackIds.chunked(PLAYLIST_EDIT_CHUNK).forEach { chunk ->
            client.call("updatePlaylist", listOf("playlistId" to playlistId) + chunk.map { "songIdToAdd" to it })
        }
    }

    override suspend fun removeFromPlaylist(playlistId: String, indexes: List<Int>): Result<Unit> = query {
        // One request, so every index still refers to the playlist as it was before the removal.
        client.call(
            "updatePlaylist",
            listOf("playlistId" to playlistId) + indexes.distinct().map { "songIndexToRemove" to it },
        )
        Unit
    }

    // ---- Favourites & ratings ----

    private suspend fun starred(libraryId: String? = null): StarredDto? =
        client.get("getStarred2", "starred2", StarredDto.serializer(), folderParam(libraryId))

    override suspend fun getFavoriteTracks(libraryId: String?): Result<List<Track>> = query {
        starred(libraryId)?.song.orEmpty().map(mapper::track)
    }

    override suspend fun getFavorite(itemId: String, kind: ItemKind): Result<Boolean> = query {
        when (kind) {
            ItemKind.TRACK -> song(itemId).starred != null
            ItemKind.ALBUM -> album(itemId).starred != null
            ItemKind.ARTIST -> artist(itemId).starred != null
            ItemKind.PLAYLIST -> false
        }
    }

    override suspend fun setFavorite(itemId: String, kind: ItemKind, favorite: Boolean): Result<Unit> = query {
        val param = when (kind) {
            ItemKind.TRACK -> "id"
            ItemKind.ALBUM -> "albumId"
            ItemKind.ARTIST -> "artistId"
            ItemKind.PLAYLIST -> throw UnsupportedOperationException("Subsonic playlists can't be starred")
        }
        client.call(if (favorite) "star" else "unstar", listOf(param to itemId))
        Unit
    }

    override suspend fun getRating(itemId: String, kind: ItemKind): Result<Int?> = query {
        when (kind) {
            ItemKind.TRACK -> song(itemId).userRating
            ItemKind.ALBUM -> album(itemId).userRating
            ItemKind.ARTIST -> artist(itemId).userRating
            ItemKind.PLAYLIST -> null
        }?.takeIf { it > 0 }
    }

    override suspend fun setRating(itemId: String, rating: Int): Result<Unit> = query {
        client.call("setRating", listOf("id" to itemId, "rating" to rating.coerceIn(0, 5)))
        Unit
    }

    // ---- Tracks ----

    private suspend fun song(id: String): SongDto =
        client.get("getSong", "song", SongDto.serializer(), listOf("id" to id)) ?: error("Song $id not found")

    override suspend fun getTrackAudioInfo(trackId: String): Result<TrackAudioInfo?> = query {
        mapper.audioInfo(song(trackId))
    }

    override suspend fun getItemDetails(itemId: String, kind: ItemKind): Result<ItemDetails> = query {
        when (kind) {
            ItemKind.TRACK -> mapper.details(song(itemId))
            ItemKind.ALBUM -> mapper.details(album(itemId))
            ItemKind.PLAYLIST -> mapper.details(playlist(itemId) ?: error("Playlist $itemId not found"))
            ItemKind.ARTIST -> throw UnsupportedOperationException("Artists have their own page")
        }
    }

    override suspend fun getLyrics(trackId: String): Result<Lyrics?> = query {
        val structured = if (SubsonicClient.EXT_SONG_LYRICS in client.extensions.value) {
            notFoundAsNull {
                client.get("getLyricsBySongId", "lyricsList", LyricsListDto.serializer(), listOf("id" to trackId))
            }?.structuredLyrics?.toLyrics()
        } else {
            null
        }
        structured ?: legacyLyrics(trackId)
    }

    /** Classic `getLyrics` by artist + title (plain text). Best-effort: many servers don't implement it. */
    private suspend fun legacyLyrics(trackId: String): Lyrics? = runCatching {
        val song = song(trackId)
        val title = song.title ?: return@runCatching null
        client.get(
            "getLyrics", "lyrics", LegacyLyricsDto.serializer(),
            listOf("artist" to (song.artist ?: song.displayArtist), "title" to title),
        )?.value?.toPlainLyrics()
    }.getOrNull()

    // ---- Search ----

    override suspend fun search(query: String, libraryId: String?): Result<SearchResults> = query {
        coroutineScope {
            val main = async {
                client.get(
                    "search3", "searchResult3", SearchResultDto.serializer(),
                    listOf(
                        "query" to query,
                        "songCount" to SEARCH_FETCH,
                        "albumCount" to SEARCH_FETCH,
                        "artistCount" to SEARCH_FETCH,
                    ) + folderParam(libraryId),
                )
            }
            // search3 doesn't cover playlists; filter the (usually short) list by name.
            val playlists = async {
                runCatching { playlists() }.getOrDefault(emptyList())
                    .filter { it.name.contains(query.trim(), ignoreCase = true) }
                    .rankedBy(query, SEARCH_LIMIT) { it.name }
                    .map(mapper::playlist)
            }
            val result = main.await()
            SearchResults(
                tracks = result?.song.orEmpty().rankedBy(query, SEARCH_LIMIT) { it.title }.map(mapper::track),
                albums = result?.album.orEmpty().rankedBy(query, SEARCH_LIMIT) { it.name ?: it.title }.map(mapper::album),
                artists = result?.artist.orEmpty().rankedBy(query, SEARCH_LIMIT) { it.name }.map(mapper::artist),
                playlists = playlists.await(),
            )
        }
    }

    // ---- Folders ----

    override suspend fun getFolderRoots(libraryId: String?): Result<List<Folder>> = query {
        val indexes = client.get("getIndexes", "indexes", IndexesDto.serializer(), folderParam(libraryId))
        indexes?.index.orEmpty().flatMap { it.artist }.map(mapper::folder) +
            indexes?.child.orEmpty().filter { it.isDir }.map(mapper::folder)
    }

    override suspend fun getFolder(folderId: String): Result<FolderContents> = query {
        val dir = client.get("getMusicDirectory", "directory", DirectoryDto.serializer(), listOf("id" to folderId))
            ?: error("Folder $folderId not found")
        FolderContents(
            id = dir.id,
            name = dir.name,
            folders = dir.child.filter { it.isDir }.map(mapper::folder),
            tracks = dir.child.filter { !it.isDir }.map(mapper::track),
        )
    }

    // ---- Queue sync ----

    override suspend fun getRemoteQueue(): Result<RemoteQueue?> = query {
        val queue = client.get("getPlayQueue", "playQueue", PlayQueueDto.serializer())
        if (queue == null || queue.entry.isEmpty()) return@query null
        val tracks = queue.entry.map(mapper::track)
        RemoteQueue(
            tracks = tracks,
            currentIndex = tracks.indexOfFirst { it.id == queue.current }.coerceAtLeast(0),
            positionMs = queue.position ?: 0L,
            changedAtMs = queue.changed?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() } ?: 0L,
            changedBy = queue.changedBy,
        )
    }

    override suspend fun saveRemoteQueue(trackIds: List<String>, currentId: String?, positionMs: Long): Result<Unit> =
        query {
            client.call(
                "savePlayQueue",
                trackIds.map { "id" to it } + listOf("current" to currentId, "position" to positionMs),
            )
            Unit
        }

    // ---- Helpers ----

    private fun folderParam(libraryId: String?): List<Pair<String, Any?>> =
        if (libraryId == null || libraryId == MusicLibrary.ALL_ID) emptyList() else listOf("musicFolderId" to libraryId)

    private suspend fun <T> notFoundAsNull(block: suspend () -> T?): T? = try {
        block()
    } catch (e: SubsonicException) {
        if (e.code == SubsonicException.NOT_FOUND) null else throw e
    }

    private suspend fun <T> query(block: suspend () -> T): Result<T> = withContext(Dispatchers.IO) {
        try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            Logx.d(TAG, "query failed: ${e.message}")
            Result.failure(e)
        }
    }

    private companion object {
        const val TAG = "SubsonicRepository"
    }
}

/** Last.fm biographies come as HTML with a trailing "Read more" link; keep the text. */
internal fun String.stripHtml(): String =
    replace(Regex("<a [^>]*>.*?</a>", RegexOption.DOT_MATCHES_ALL), "")
        .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("<[^>]+>"), "")
        .replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
        .replace("&lt;", "<").replace("&gt;", ">")
        .trim()
