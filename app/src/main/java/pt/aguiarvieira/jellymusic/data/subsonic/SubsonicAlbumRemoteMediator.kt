package pt.aguiarvieira.jellymusic.data.subsonic

import androidx.paging.ExperimentalPagingApi
import androidx.paging.LoadType
import androidx.paging.PagingState
import androidx.paging.RemoteMediator
import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import pt.aguiarvieira.jellymusic.data.db.CachedAlbumEntity
import pt.aguiarvieira.jellymusic.data.db.JellyMusicDatabase
import pt.aguiarvieira.jellymusic.domain.model.Album

/**
 * The Subsonic twin of [pt.aguiarvieira.jellymusic.data.repository.AlbumRemoteMediator]: pages
 * `getAlbumList2` (offset/size) into the same Room album cache. Subsonic lists carry no total count,
 * so a short page marks the end.
 */
@OptIn(ExperimentalPagingApi::class)
class SubsonicAlbumRemoteMediator(
    private val database: JellyMusicDatabase,
    private val queryKey: String,
    private val fetchPage: suspend (offset: Int, size: Int) -> List<Album>,
) : RemoteMediator<Int, CachedAlbumEntity>() {

    private val dao = database.albumDao()

    override suspend fun load(
        loadType: LoadType,
        state: PagingState<Int, CachedAlbumEntity>,
    ): MediatorResult {
        val startIndex = when (loadType) {
            LoadType.REFRESH -> 0
            LoadType.PREPEND -> return MediatorResult.Success(endOfPaginationReached = true)
            LoadType.APPEND -> (dao.maxPosition(queryKey) ?: -1) + 1
        }
        return try {
            val pageSize = state.config.pageSize
            val albums = fetchPage(startIndex, pageSize)
            val entities = albums.mapIndexed { offset, album ->
                CachedAlbumEntity(
                    queryKey = queryKey,
                    position = startIndex + offset,
                    albumId = album.id,
                    name = album.name,
                    artist = album.artist,
                    year = album.year,
                    artworkUrl = album.artworkUrl,
                    isFavorite = album.isFavorite,
                    artistId = album.artistId,
                )
            }
            database.withTransaction {
                if (loadType == LoadType.REFRESH) dao.clear(queryKey)
                dao.upsert(entities)
            }
            MediatorResult.Success(endOfPaginationReached = albums.size < pageSize)
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            MediatorResult.Error(e)
        }
    }
}
