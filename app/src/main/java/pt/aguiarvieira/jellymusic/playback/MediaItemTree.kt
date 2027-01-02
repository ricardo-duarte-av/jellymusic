package pt.aguiarvieira.jellymusic.playback

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaConstants
import kotlinx.coroutines.flow.first
import pt.aguiarvieira.jellymusic.data.download.MusicDownloadManager
import pt.aguiarvieira.jellymusic.data.settings.QueueStore
import pt.aguiarvieira.jellymusic.data.settings.SettingsStore
import pt.aguiarvieira.jellymusic.domain.model.Album
import pt.aguiarvieira.jellymusic.domain.model.Artist
import pt.aguiarvieira.jellymusic.domain.model.Playlist
import pt.aguiarvieira.jellymusic.domain.model.QueueSource
import pt.aguiarvieira.jellymusic.domain.model.QueueSourceType
import pt.aguiarvieira.jellymusic.domain.model.StreamSettings
import pt.aguiarvieira.jellymusic.domain.model.Track
import pt.aguiarvieira.jellymusic.domain.model.toTrack
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Builds the browsable media tree consumed by Android Auto (and any MediaBrowser) and converts
 * domain models into Media3 [MediaItem]s. The tree mirrors the in-app IA:
 *
 * ```
 * root → { Recently Played, Most Played, Favourites, Recently Added, Albums, Artists, Playlists }
 *   Recently Played / Most Played / Favourites / Recently Added → album/<id> → track/<id>
 *   Albums    → A..Z,# → album/<id>    → track/<id> (playable)
 *   Artists   → A..Z,# → artist/<id>   → album/<id> → track/<id>
 *   Playlists → playlist/<id> → track/<id>
 * ```
 *
 * The four "smart" rows at the top exist because a flat, alphabetical album list is unusable in the
 * car: they surface quick, one-tap entry points backed by Jellyfin's server-side play statistics
 * (see [pt.aguiarvieira.jellymusic.domain.repository.MusicRepository.getRecentlyPlayedAlbums]) so you
 * can start something without reaching for the phone.
 *
 * The whole tree is scoped to whatever library the **app** has selected; there is deliberately no
 * library switcher here. Android Auto caches browse nodes aggressively and ignores notifyChildren
 * changes for tabs that aren't currently focused, so an in-car switch couldn't reliably re-scope the
 * pinned tabs. Library selection stays a phone-only action; the car simply re-reads the current
 * selection each time a node is (re)opened.
 *
 * Albums and Artists get an A–Z index level: Android Auto can't paginate a flat list (it requests
 * every child in one Binder transaction, and a large catalogue overflows the ~1MB transaction
 * limit, surfacing as an empty tab), so each catalogue is split by initial letter to keep every
 * node small and every item reachable. This structure only affects the browse tree consumed by
 * Android Auto / external MediaBrowsers — the in-app UI reads the repository directly.
 */
@Singleton
class MediaItemTree @Inject constructor(
    private val musicRepository: pt.aguiarvieira.jellymusic.domain.repository.MusicRepository,
    private val settingsStore: SettingsStore,
    private val streamCache: StreamCache,
    private val downloadManager: MusicDownloadManager,
    private val queueStore: QueueStore,
    private val playlistCollages: pt.aguiarvieira.jellymusic.domain.playlist.PlaylistCollageLoader,
) {
    fun rootItem(): MediaItem = browsable(ROOT_ID, "Onda", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)

    /**
     * Root served to a browser that asked for the *recent* tree (`LibraryParams.isRecent`), i.e. the
     * "continue where you left off" query Android Auto makes when the car connects. Its only child is
     * [resumeItem]. See [PlaybackService.LibraryCallback.onGetLibraryRoot].
     */
    fun recentRootItem(): MediaItem =
        browsable(RESUME_ROOT_ID, "Onda", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)

    suspend fun getChildren(parentId: String): List<MediaItem> = when {
        parentId == ROOT_ID -> contentNodes()

        parentId == RESUME_ROOT_ID -> listOfNotNull(resumeItem())

        parentId == RECENTLY_PLAYED_ID ->
            musicRepository.getRecentlyPlayedAlbums(libraryId()).getOrDefault(emptyList()).map { it.toMediaItem() }

        parentId == MOST_PLAYED_ID ->
            musicRepository.getMostPlayedAlbums(libraryId()).getOrDefault(emptyList()).map { it.toMediaItem() }

        parentId == RECENTLY_ADDED_ID ->
            musicRepository.getRecentlyAddedAlbums(libraryId()).getOrDefault(emptyList()).map { it.toMediaItem() }

        parentId == FAVORITES_ID ->
            musicRepository.getAlbums(libraryId(), favoritesOnly = true)
                .getOrDefault(emptyList()).map { it.toMediaItem() }

        parentId == ALBUMS_ID ->
            letterNodes(albums().map { it.name }, ALBUM_LETTER_PREFIX, MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS)

        parentId == ARTISTS_ID ->
            letterNodes(artists().map { it.name }, ARTIST_LETTER_PREFIX, MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS)

        parentId.startsWith(ALBUM_LETTER_PREFIX) -> {
            val letter = parentId.removePrefix(ALBUM_LETTER_PREFIX)
            albums().filter { letterOf(it.name) == letter }.map { it.toMediaItem() }
        }

        parentId.startsWith(ARTIST_LETTER_PREFIX) -> {
            val letter = parentId.removePrefix(ARTIST_LETTER_PREFIX)
            artists().filter { letterOf(it.name) == letter }.map { it.toMediaItem() }
        }

        parentId == PLAYLISTS_ID -> {
            val playlists = musicRepository.getPlaylists(libraryId()).getOrDefault(emptyList())
            val covers = playlistCollages.awaitCovers(playlists, COLLAGE_WAIT_MS)
            playlists.map { it.toMediaItem(covers[it.id]?.firstOrNull()) }
        }

        parentId.startsWith(ARTIST_PREFIX) ->
            musicRepository.getArtistAlbums(parentId.removePrefix(ARTIST_PREFIX))
                .getOrDefault(emptyList()).map { it.toMediaItem() }

        parentId.startsWith(ALBUM_PREFIX) -> {
            val settings = streamCache.currentStreamSettings()
            musicRepository.getAlbumTracks(parentId.removePrefix(ALBUM_PREFIX))
                .getOrDefault(emptyList()).map { trackMediaItem(it, settings) }
        }

        parentId.startsWith(PLAYLIST_PREFIX) -> {
            val settings = streamCache.currentStreamSettings()
            musicRepository.getPlaylistTracks(parentId.removePrefix(PLAYLIST_PREFIX))
                .getOrDefault(emptyList()).map { trackMediaItem(it, settings) }
        }

        else -> emptyList()
    }

    /**
     * Search results for Android Auto's search box, as one flat list grouped (via
     * [MediaConstants.EXTRAS_KEY_CONTENT_STYLE_GROUP_TITLE]) into Artists, Albums, Songs and
     * Playlists. Each item is the same node the browse tree serves, so tapping an artist/album opens
     * it and playing resolves through [resolveForPlayback] as usual.
     */
    suspend fun search(query: String): List<MediaItem> {
        if (query.isBlank()) return emptyList()
        val results = musicRepository.search(query.trim(), libraryId()).getOrNull() ?: return emptyList()
        val settings = streamCache.currentStreamSettings()
        return results.artists.map { it.toMediaItem().inGroup("Artists") } +
            results.albums.map { it.toMediaItem().inGroup("Albums") } +
            results.tracks.map { trackMediaItem(it, settings).inGroup("Songs") } +
            results.playlists.map { it.toMediaItem(cachedCover(it)).inGroup("Playlists") }
    }

    private fun MediaItem.inGroup(title: String): MediaItem {
        val extras = Bundle(mediaMetadata.extras ?: Bundle.EMPTY)
        extras.putString(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_GROUP_TITLE, title)
        return buildUpon()
            .setMediaMetadata(mediaMetadata.buildUpon().setExtras(extras).build())
            .build()
    }

    /**
     * The per-library content menu shown both at the root and after picking a library: the four
     * play-history "smart" rows followed by the full A–Z catalogues. All entries read the currently
     * selected library via [libraryId], so the same nodes re-serve the newly picked library's items.
     *
     * "Continue listening" is prepended when there is a saved queue, so resuming after the app was
     * killed is one tap even on a head unit that doesn't auto-resume on connect.
     *
     * Order matters: Android Auto shows only the first few root children (typically 4) as tabs and
     * moves the rest into its overflow menu, so Playlists sits right after Recently Played to stay a
     * tab even with "Continue listening" taking a slot.
     */
    private suspend fun contentNodes(): List<MediaItem> = listOfNotNull(resumeItem()) + listOf(
        browsable(RECENTLY_PLAYED_ID, "Recently Played", MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS),
        browsable(PLAYLISTS_ID, "Playlists", MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS),
        browsable(MOST_PLAYED_ID, "Most Played", MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS),
        browsable(FAVORITES_ID, "Favourites", MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS),
        browsable(RECENTLY_ADDED_ID, "Recently Added", MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS),
        browsable(ALBUMS_ID, "Albums", MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS),
        browsable(ARTISTS_ID, "Artists", MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS),
    )

    /**
     * The "Continue listening" entry: a single playable item standing in for the whole persisted
     * queue, or null when nothing was ever played. Playing it is intercepted in
     * [PlaybackService.LibraryCallback.onSetMediaItems], which swaps it for the full saved queue at
     * its saved index/position — this item itself carries no URI.
     *
     * Built purely from [QueueStore], so it needs neither the network nor a restored Jellyfin
     * session: it can be served the instant a cold Android Auto connection queries the tree.
     */
    suspend fun resumeItem(): MediaItem? {
        val saved = queueStore.load()?.takeIf { it.items.isNotEmpty() } ?: return null
        val track = saved.items.getOrNull(saved.index.coerceIn(0, saved.items.lastIndex)) ?: return null
        val metadata = MediaMetadata.Builder()
            .setTitle("Continue listening")
            .setSubtitle(listOfNotNull(track.title.ifEmpty { null }, track.artist.ifEmpty { null }).joinToString(" — "))
            .setArtist(track.artist.ifEmpty { null })
            .setArtworkUri(track.artworkUrl?.toUri())
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            .build()
        return MediaItem.Builder().setMediaId(RESUME_ITEM_ID).setMediaMetadata(metadata).build()
    }

    /**
     * Resolves browse items into fully playable ones for Android Auto. When a controller in another
     * process plays an item from the browse tree, Media3 delivers it back with only its [mediaId] and
     * metadata — the stream URI (localConfiguration) is stripped crossing the process boundary — so the
     * player has nothing to play. Re-attach it here:
     *
     * - `track/<id>`    → the same item with its stream/local URI restored.
     * - `album/<id>`    → expanded into all the album's tracks (so tapping "play" on an album plays it).
     * - `playlist/<id>` → expanded into all the playlist's tracks.
     * - [RESUME_ITEM_ID] → expanded into the whole persisted queue. (The resume *position* can only be
     *   restored by `onSetMediaItems`, which intercepts this id before we get here; this is the
     *   fallback for a controller that adds it instead of setting it.)
     *
     * Called from [PlaybackService]'s `onAddMediaItems`.
     */
    suspend fun resolveForPlayback(items: List<MediaItem>): List<MediaItem> {
        awaitDownloadsLoaded()
        val settings = streamCache.currentStreamSettings()
        return items.flatMap { item ->
            val id = item.mediaId
            when {
                id == RESUME_ITEM_ID ->
                    queueStore.load()?.items.orEmpty().map { trackMediaItem(it.toTrack(), settings) }

                id.startsWith(TRACK_PREFIX) ->
                    listOf(resolveTrackUri(item, id.removePrefix(TRACK_PREFIX)))

                id.startsWith(ALBUM_PREFIX) ->
                    musicRepository.getAlbumTracks(id.removePrefix(ALBUM_PREFIX))
                        .getOrDefault(emptyList()).map { trackMediaItem(it, settings) }

                id.startsWith(PLAYLIST_PREFIX) ->
                    musicRepository.getPlaylistTracks(id.removePrefix(PLAYLIST_PREFIX))
                        .getOrDefault(emptyList()).map { trackMediaItem(it, settings) }

                // Already playable / has a URI, or something we don't recognise — pass through.
                else -> listOf(item)
            }
        }
    }

    /**
     * The origin of a queue an external controller (Android Auto) started: the album or playlist when
     * it played one such node, otherwise null (single tracks, resume, mixed selections).
     * [resolved] supplies the album name when the request item carried no title.
     */
    fun queueSourceFor(requested: List<MediaItem>, resolved: List<MediaItem>): QueueSource? {
        val item = requested.singleOrNull() ?: return null
        val id = item.mediaId
        val title = item.mediaMetadata.title?.toString()
        return when {
            id.startsWith(ALBUM_PREFIX) -> QueueSource(
                QueueSourceType.ALBUM,
                id.removePrefix(ALBUM_PREFIX),
                title ?: resolved.firstOrNull()?.mediaMetadata?.albumTitle?.toString().orEmpty(),
            )
            id.startsWith(PLAYLIST_PREFIX) ->
                QueueSource(QueueSourceType.PLAYLIST, id.removePrefix(PLAYLIST_PREFIX), title.orEmpty())
            else -> null
        }
    }

    /** Re-attaches the stream (or local) URI to a track item that lost it crossing the process boundary. */
    private fun resolveTrackUri(item: MediaItem, trackId: String): MediaItem =
        item.buildUpon()
            .setUri(downloadManager.localFileUri(trackId) ?: StreamCache.streamUri(trackId))
            .build()

    /**
     * Waits for the download list to load, so [trackMediaItem] picks local copies. Call before
     * building items right after a cold start (restoring a saved queue); otherwise downloaded tracks
     * come out as streams.
     */
    suspend fun awaitDownloadsLoaded() = downloadManager.awaitLoaded()

    /** Public so the in-app player ([PlaybackConnection]) builds identical playable items. */
    fun trackMediaItem(track: Track, settings: StreamSettings): MediaItem {
        // Prefer a completed offline copy; fall back to streaming. When local, the item's real format
        // is the download's format, not the current streaming settings.
        val localUri = downloadManager.localFileUri(track.id)
        val isLocal = localUri != null
        val playbackSettings = if (isLocal) downloadManager.localFormat(track.id) ?: settings else settings
        val metadata = MediaMetadata.Builder()
            .setTitle(track.name)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            // A downloaded track shows the cover saved with it, so it has art offline too.
            .setArtworkUri((downloadManager.localArtworkUri(track.id) ?: track.artworkUrl)?.toUri())
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            // Jellyfin knows each track's exact duration; stamp it into the metadata so the seek bar
            // has a correct length from the first frame. A transcoded HTTP-progressive stream reports
            // an unknown timeline duration (TIME_UNSET) until ~15s of buffering, which otherwise left
            // the bar and time labels stuck at 0:00 (and made seeks compute a target of 0).
            .setDurationMs(track.durationMs)
            // Record what's actually playing (format + local/stream) so the UI can report it. For a
            // streamed track this is the quality expected now; PlaybackService swaps in the one the
            // streaming cache really picks (e.g. an original already cached) once it's decided.
            .setExtras(
                StreamSettingsExtras.toBundle(
                    playbackSettings,
                    isLocal,
                    track.normalizationGainDb,
                    track.albumId,
                    track.artistId,
                ),
            )
            .build()
        // Streamed tracks play through the streaming cache, which picks their quality when they're
        // fetched (see StreamCache); the PlaybackService then corrects the extras above to match.
        return MediaItem.Builder()
            .setMediaId(TRACK_PREFIX + track.id)
            .setUri(localUri ?: StreamCache.streamUri(track.id))
            .setMediaMetadata(metadata)
            .build()
    }

    private suspend fun libraryId(): String? = settingsStore.selectedLibrary.first()?.id

    // The A–Z index calls getChildren once for the letter list and again for each opened letter.
    // Cache the (name-sorted) catalogue briefly so navigating between letters doesn't re-download the
    // whole list every tap; a short TTL keeps it fresh enough after library edits.
    private var albumCache: CatalogCache<Album>? = null
    private var artistCache: CatalogCache<Artist>? = null

    private suspend fun albums(): List<Album> {
        val libraryId = libraryId()
        albumCache?.takeIf { it.isFresh(libraryId) }?.let { return it.items }
        val items = musicRepository.getAlbums(libraryId).getOrDefault(emptyList())
        // Only cache a real catalogue: caching an empty result (e.g. a transient failure or a
        // not-yet-restored session) would wrongly show an empty Albums tab for the whole TTL.
        if (items.isNotEmpty()) albumCache = CatalogCache(libraryId, items)
        return items
    }

    private suspend fun artists(): List<Artist> {
        val libraryId = libraryId()
        artistCache?.takeIf { it.isFresh(libraryId) }?.let { return it.items }
        val items = musicRepository.getArtists(libraryId).getOrDefault(emptyList())
        if (items.isNotEmpty()) artistCache = CatalogCache(libraryId, items)
        return items
    }

    /** Builds the browsable A–Z (plus "#") index nodes for a name-sorted catalogue. */
    private fun letterNodes(names: List<String>, prefix: String, mediaType: Int): List<MediaItem> =
        names.map { letterOf(it) }
            .distinct()
            // A–Z in natural order; the "#" bucket (numbers/symbols) sorts last.
            .sortedWith(compareBy({ it == NON_ALPHA_LETTER }, { it }))
            .map { letter -> browsable(prefix + letter, letter, mediaType) }

    /** First letter of [name], uppercased; anything non-A–Z collapses into the "#" bucket. */
    private fun letterOf(name: String): String {
        val c = name.trimStart().firstOrNull()?.uppercaseChar()
        return if (c != null && c in 'A'..'Z') c.toString() else NON_ALPHA_LETTER
    }

    private class CatalogCache<T>(
        private val libraryId: String?,
        val items: List<T>,
        private val loadedAtMs: Long = System.currentTimeMillis(),
    ) {
        fun isFresh(libraryId: String?): Boolean =
            this.libraryId == libraryId && System.currentTimeMillis() - loadedAtMs < CACHE_TTL_MS
    }

    // Albums and playlists are browsable (tap to see tracks) AND playable (Android Auto shows a play
    // affordance that plays the whole thing — see MediaItemTree.resolveForPlayback).
    private fun Album.toMediaItem() = browsable(
        id = ALBUM_PREFIX + id,
        title = name,
        mediaType = MediaMetadata.MEDIA_TYPE_ALBUM,
        subtitle = artist,
        artworkUri = artworkUrl?.toUri(),
        isPlayable = true,
    )

    private fun Artist.toMediaItem() = browsable(
        id = ARTIST_PREFIX + id,
        title = name,
        mediaType = MediaMetadata.MEDIA_TYPE_ARTIST,
        artworkUri = artworkUrl?.toUri(),
    )

    /**
     * A playlist with no image of its own shows its first album's cover ([fallbackCover], from the
     * app's playlist mosaics): Android Auto can't draw the in-app 2×2 mosaic from URLs.
     */
    private fun Playlist.toMediaItem(fallbackCover: String? = null) = browsable(
        id = PLAYLIST_PREFIX + id,
        title = name,
        mediaType = MediaMetadata.MEDIA_TYPE_PLAYLIST,
        artworkUri = (artworkUrl ?: fallbackCover)?.toUri(),
        isPlayable = true,
    )

    /** A mosaic cover already loaded for [playlist], without waiting for one (search results). */
    private fun cachedCover(playlist: Playlist): String? =
        if (playlist.artworkUrl != null) null
        else playlistCollages.covers.value[playlist.id]?.urls?.firstOrNull().also { playlistCollages.request(playlist) }

    private fun browsable(
        id: String,
        title: String,
        mediaType: Int,
        subtitle: String? = null,
        artworkUri: Uri? = null,
        isPlayable: Boolean = false,
    ): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setArtworkUri(artworkUri)
            .setIsBrowsable(true)
            .setIsPlayable(isPlayable)
            .setMediaType(mediaType)
            .build()
        return MediaItem.Builder().setMediaId(id).setMediaMetadata(metadata).build()
    }

    private fun String.toUri(): Uri = Uri.parse(this)

    companion object {
        const val ROOT_ID = "root"

        /** How long the Playlists tab waits for cover mosaics before showing what it has. */
        private const val COLLAGE_WAIT_MS = 3_000L
        const val ALBUMS_ID = "albums"
        const val ARTISTS_ID = "artists"
        const val PLAYLISTS_ID = "playlists"
        const val RECENTLY_PLAYED_ID = "home/recently_played"
        const val MOST_PLAYED_ID = "home/most_played"
        const val RECENTLY_ADDED_ID = "home/recently_added"
        const val FAVORITES_ID = "home/favorites"
        const val TRACK_PREFIX = "track/"
        const val ALBUM_PREFIX = "album/"
        const val ARTIST_PREFIX = "artist/"
        const val PLAYLIST_PREFIX = "playlist/"
        const val ALBUM_LETTER_PREFIX = "album_letter/"
        const val ARTIST_LETTER_PREFIX = "artist_letter/"

        /** Root of the "recent" tree Android Auto asks for on connect; child is [RESUME_ITEM_ID]. */
        const val RESUME_ROOT_ID = "resume/root"

        /** Stands in for the whole persisted queue; expanded when played (see [resumeItem]). */
        const val RESUME_ITEM_ID = "resume/current"

        private const val NON_ALPHA_LETTER = "#"
        private const val CACHE_TTL_MS = 60_000L
    }
}
