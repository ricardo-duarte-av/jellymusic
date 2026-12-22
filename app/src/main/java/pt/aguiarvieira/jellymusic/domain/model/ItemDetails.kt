package pt.aguiarvieira.jellymusic.domain.model

import java.time.Instant

/** Something whose info sheet can be opened, with what the sheet's header shows before it loads. */
data class InfoTarget(
    val id: String,
    val kind: ItemKind,
    val title: String,
    val artworkUrl: String?,
    /** What's already known about a track, shown while loading and when the server can't be reached. */
    val known: ItemDetails? = null,
) {
    companion object {
        fun of(track: Track) =
            InfoTarget(track.id, ItemKind.TRACK, track.name, track.artworkUrl, ItemDetails.of(track))

        fun of(album: Album) = InfoTarget(album.id, ItemKind.ALBUM, album.name, album.artworkUrl)

        fun of(playlist: Playlist) =
            InfoTarget(playlist.id, ItemKind.PLAYLIST, playlist.name, playlist.artworkUrl)
    }
}

/**
 * Everything a server tells about a track, album or playlist, for its info sheet. Servers differ in
 * what they send, so every field is optional and the sheet shows only those that are set.
 */
data class ItemDetails(
    val artist: String? = null,
    val albumArtist: String? = null,
    val album: String? = null,
    val composer: String? = null,
    val year: Int? = null,
    val genres: List<String> = emptyList(),
    val labels: List<String> = emptyList(),
    val discNumber: Int? = null,
    val trackNumber: Int? = null,
    /** Albums and playlists: how many tracks (and, for albums, discs) they hold. */
    val trackCount: Int? = null,
    val discCount: Int? = null,
    val durationMs: Long? = null,
    /** The file's audio stream (tracks only). */
    val audioInfo: TrackAudioInfo? = null,
    /** Each distinct format among an album's or playlist's files → how many files have it. */
    val formats: Map<String, Int> = emptyMap(),
    val sizeBytes: Long? = null,
    /** The file, or the folder holding all of an album's files, as the server reports it. */
    val path: String? = null,
    val trackGainDb: Float? = null,
    val albumGainDb: Float? = null,
    val playCount: Long? = null,
    val lastPlayed: Instant? = null,
    val added: Instant? = null,
    val changed: Instant? = null,
    val owner: String? = null,
    val isPublic: Boolean? = null,
    val comment: String? = null,
) {
    companion object {
        /** What the app already knows from a listed [track]. */
        fun of(track: Track) = ItemDetails(
            artist = track.artist,
            albumArtist = track.albumArtist,
            album = track.album,
            discNumber = track.discNumber,
            trackNumber = track.trackNumber,
            durationMs = track.durationMs,
            audioInfo = track.audioInfo,
            trackGainDb = track.normalizationGainDb,
        )
    }
}

/** One track of an album or playlist, with the file facts [Track] doesn't carry. */
data class TrackFile(val track: Track, val sizeBytes: Long?, val path: String?)

/**
 * Adds what only the tracks can tell: count, length, formats and total size. Summed here rather than
 * taken from the server, whose own totals can be wrong (Gonic's playlist duration) or missing.
 */
fun ItemDetails.withFiles(files: List<TrackFile>): ItemDetails = copy(
    trackCount = files.size,
    durationMs = files.mapNotNull { it.track.durationMs }.takeIf { it.isNotEmpty() }?.sum(),
    formats = files.mapNotNull { it.track.audioInfo?.formatLabel() }
        .groupingBy { it }.eachCount()
        .toList().sortedByDescending { it.second }.toMap(),
    // A partial sum would understate the size, so it needs every file's.
    sizeBytes = files.mapNotNull { it.sizeBytes }.takeIf { it.isNotEmpty() && it.size == files.size }?.sum(),
)

/** The folder all [files] sit in, or null when they're spread over several (or paths are unknown). */
fun commonFolder(files: List<TrackFile>): String? =
    files.map { it.path?.substringBeforeLast('/', missingDelimiterValue = "") }
        .distinct().singleOrNull()?.takeIf { it.isNotEmpty() }

/** "FLAC · 24-bit · 96 kHz", leaving out what's unknown. Null without a codec. */
private fun TrackAudioInfo.formatLabel(): String? = codec?.let { codec ->
    listOfNotNull(codec.uppercase(), bitDepth?.let { "$it-bit" }, sampleRateHz?.let(::sampleRateLabel))
        .joinToString(" · ")
}

/** "44.1 kHz", "96 kHz". */
fun sampleRateLabel(hz: Int): String =
    if (hz % 1000 == 0) "${hz / 1000} kHz" else "%.1f kHz".format(hz / 1000.0)
