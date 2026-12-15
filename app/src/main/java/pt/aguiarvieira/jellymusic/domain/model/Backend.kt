package pt.aguiarvieira.jellymusic.domain.model

/** The kind of a library item, for APIs that address each kind separately (Subsonic `star`). */
enum class ItemKind { TRACK, ALBUM, ARTIST, PLAYLIST }

/** How the playing stream is delivered, for server-side playback reporting. */
enum class PlayMethod { DIRECT_PLAY, TRANSCODE }

/**
 * What the active server can do. The UI shows only what's supported, so both backends share one set
 * of screens without the UI knowing which server it's talking to.
 */
data class BackendCapabilities(
    val serverType: ServerType? = null,
    val albumSorts: List<AlbumSort> = AlbumSort.entries,
    /** Sorts whose order can be reversed (the asc/desc toggle). */
    val reversibleSorts: Set<AlbumSort> = AlbumSort.entries.toSet(),
    val playlistFavorites: Boolean = true,
    /** Create, rename and delete playlists, and add or remove their songs. */
    val playlistEditing: Boolean = false,
    /** Playlists can be made public (visible to other users of the server) or private. */
    val playlistVisibility: Boolean = false,
    val ratings: Boolean = false,
    val queueSync: Boolean = false,
    val folders: Boolean = false,
    val quickConnect: Boolean = true,
    val transcodeCodecs: List<AudioCodec> = AudioCodec.entries,
    /** Per-server wording for a sort (e.g. Subsonic's "highest" is the user's own rating). */
    val sortLabels: Map<AlbumSort, String> = emptyMap(),
) {
    fun isReversible(sort: AlbumSort): Boolean = sort in reversibleSorts

    fun label(sort: AlbumSort): String = sortLabels[sort] ?: sort.label

    companion object {
        val JELLYFIN = BackendCapabilities(serverType = ServerType.JELLYFIN)
    }
}

/** Extra artist details: biography and related artists. */
data class ArtistInfo(
    val biography: String?,
    val similarArtists: List<Artist> = emptyList(),
)

/** A file-system folder on the server (Subsonic folder browsing). */
data class Folder(
    val id: String,
    val name: String,
    val artworkUrl: String? = null,
)

/** One folder's direct children. */
data class FolderContents(
    val id: String,
    val name: String,
    val folders: List<Folder>,
    val tracks: List<Track>,
)

/** A play queue saved on the server by some client (Subsonic `getPlayQueue`). */
data class RemoteQueue(
    val tracks: List<Track>,
    val currentIndex: Int,
    val positionMs: Long,
    val changedAtMs: Long,
    val changedBy: String?,
)
