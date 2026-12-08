package pt.aguiarvieira.jellymusic.data.session

import pt.aguiarvieira.jellymusic.core.image.ImageCacheManager
import pt.aguiarvieira.jellymusic.data.db.AlbumDao
import pt.aguiarvieira.jellymusic.data.db.BrowseCacheDao
import pt.aguiarvieira.jellymusic.data.download.MusicDownloadManager
import pt.aguiarvieira.jellymusic.data.settings.QueueStore
import pt.aguiarvieira.jellymusic.data.settings.SettingsStore
import pt.aguiarvieira.jellymusic.playback.AlbumGainCache
import pt.aguiarvieira.jellymusic.playback.StreamCache
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Forgets everything tied to one server's item ids: browse caches, album gains, downloads, the
 * streaming cache, artwork and the saved queue. Run when a different server/account signs in.
 */
@Singleton
class ServerDataWiper @Inject constructor(
    private val albumDao: AlbumDao,
    private val browseCacheDao: BrowseCacheDao,
    private val albumGainCache: AlbumGainCache,
    private val downloadManager: MusicDownloadManager,
    private val streamCache: StreamCache,
    private val imageCache: ImageCacheManager,
    private val queueStore: QueueStore,
    private val settingsStore: SettingsStore,
) {
    suspend fun wipe() {
        runCatching { albumDao.clearAll() }
        runCatching { browseCacheDao.clearAllArtists() }
        runCatching { browseCacheDao.clearPlaylists() }
        runCatching { albumGainCache.reset() }
        runCatching { downloadManager.removeAll() }
        runCatching { streamCache.clear() }
        runCatching { imageCache.clearAll() }
        runCatching { queueStore.clear() }
        runCatching { settingsStore.clearSelectedLibrary() }
    }
}
