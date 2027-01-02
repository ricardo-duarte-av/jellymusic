package pt.aguiarvieira.jellymusic.data.download

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import pt.aguiarvieira.jellymusic.core.util.Logx
import pt.aguiarvieira.jellymusic.data.db.DownloadDao
import pt.aguiarvieira.jellymusic.data.db.TrackDownloadEntity
import pt.aguiarvieira.jellymusic.data.settings.SettingsStore
import pt.aguiarvieira.jellymusic.domain.model.DownloadState
import pt.aguiarvieira.jellymusic.domain.repository.MusicRepository
import pt.aguiarvieira.jellymusic.playback.AlbumGainCache
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Fills in what completed downloads are missing, so they keep working offline. Run by
 * [DownloadRepairWorker] once per app start, as soon as there's a network:
 *
 * - covers that were never saved (the fetch failed at download time), were deleted, or are cut off;
 * - audio files that have gone from disk while their row still says COMPLETED — those would show as
 *   downloaded but quietly stream, and not play at all offline — are queued to download again;
 * - lyrics not saved yet (downloads from before lyrics were saved with them, or a failed fetch);
 * - album loudness gains, so Album/Auto normalization works offline.
 *
 * Each step checks the disk first, so when nothing is missing the pass costs a few file stats.
 */
@Singleton
class DownloadRepairer @Inject constructor(
    private val dao: DownloadDao,
    private val downloadManager: MusicDownloadManager,
    private val artworkCache: ArtworkCache,
    private val lyricsStore: LyricsStore,
    private val musicRepository: MusicRepository,
    private val albumGainCache: AlbumGainCache,
    private val settingsStore: SettingsStore,
) {
    suspend fun repair() = withContext(Dispatchers.IO) {
        val completed = dao.completedTracks()
        val present = requeueMissingAudio(completed)
        repairCovers()
        saveMissingLyrics(present)
        val albumIds = present.mapNotNullTo(mutableSetOf()) { it.albumId }
        if (albumIds.isNotEmpty()) albumGainCache.ensure(albumIds)
    }

    /** Re-queues rows whose file is gone; returns the rows whose file is still there. */
    private suspend fun requeueMissingAudio(completed: List<TrackDownloadEntity>): List<TrackDownloadEntity> {
        val (present, missing) = completed.partition { row -> row.filePath?.let { File(it).exists() } == true }
        if (missing.isEmpty()) return present
        Logx.w(TAG, "Re-downloading ${missing.size} track(s) whose file is missing")
        val now = System.currentTimeMillis()
        missing.forEach { dao.updateProgress(it.trackId, DownloadState.QUEUED.name, 0, 0, null, now) }
        // Manual rows drain through the any-network worker; favourite-only ones keep their Wi-Fi rule.
        if (missing.any { it.manualRequest }) downloadManager.scheduleManualWork()
        if (missing.any { !it.manualRequest && it.favoriteRequest }) {
            downloadManager.scheduleFavoriteWork(allowMetered = settingsStore.downloadFavoritesOnMetered.first())
        }
        return present
    }

    /**
     * Makes sure every saved cover is on disk and whole. [ArtworkCache.cache] returns an intact file
     * as is and refetches a missing or cut-off one, so calling it for each cover is the whole check.
     * Rows whose path was never set (or changed) are then pointed at the file.
     */
    private suspend fun repairCovers() {
        val albums = dao.observeAlbums().first()
        val playlists = dao.observePlaylists().first()
        val tracks = dao.observeTracks().first()
        albums.forEach { row ->
            val path = artworkCache.cache(row.albumId, row.artworkUrl) ?: return@forEach
            if (path != row.artworkPath) dao.setAlbumArtworkPath(row.albumId, path)
        }
        playlists.forEach { row ->
            val path = artworkCache.cache(row.playlistId, row.artworkUrl) ?: return@forEach
            if (path != row.artworkPath) dao.setPlaylistArtworkPath(row.playlistId, path)
        }
        // Tracks share one cover per album (the key the download used), so fetch each key once.
        tracks.groupBy { it.albumId ?: it.trackId }.forEach { (key, rows) ->
            val url = rows.firstNotNullOfOrNull { it.artworkUrl } ?: return@forEach
            val path = artworkCache.cache(key, url) ?: return@forEach
            if (rows.any { it.artworkPath != path }) dao.setTrackArtworkPath(key, path)
        }
    }

    /** Fetches lyrics for downloaded tracks that have none saved. A failed fetch is retried next start. */
    private suspend fun saveMissingLyrics(rows: List<TrackDownloadEntity>) {
        var saved = 0
        for (row in rows) {
            if (lyricsStore.has(row.trackId)) continue
            try {
                // Success(null) means the server has none: recorded too, so it isn't asked again.
                val result = musicRepository.getLyrics(row.trackId)
                if (result.isSuccess) {
                    lyricsStore.save(row.trackId, result.getOrNull())
                    saved++
                }
            } catch (c: CancellationException) {
                throw c
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                Logx.w(TAG, "Saving lyrics for ${row.trackId} failed", e)
            }
        }
        if (saved > 0) Logx.d(TAG, "Saved lyrics state for $saved downloaded track(s)")
    }

    private companion object {
        const val TAG = "DownloadRepair"
    }
}
