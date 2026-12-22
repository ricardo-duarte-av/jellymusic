package pt.aguiarvieira.jellymusic.ui.feature.info

import pt.aguiarvieira.jellymusic.domain.model.ItemDetails
import pt.aguiarvieira.jellymusic.domain.model.TrackAudioInfo
import pt.aguiarvieira.jellymusic.domain.model.sampleRateLabel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** A titled group of label → value rows in the info sheet. */
internal data class InfoSection(val title: String, val rows: List<Pair<String, String>>)

/** Lays [details] out for the info sheet: only the rows the server had a value for, no empty sections. */
internal fun infoSections(details: ItemDetails): List<InfoSection> = with(details) {
    listOf(
        InfoSection(
            "Details",
            rows(
                "Artist" to artist,
                "Album artist" to albumArtist?.takeIf { it != artist },
                "Album" to album,
                "Composer" to composer,
                "Year" to year?.toString(),
                (if (genres.size > 1) "Genres" else "Genre") to genres.joinToString(", "),
                (if (labels.size > 1) "Labels" else "Label") to labels.joinToString(", "),
                "Disc" to discNumber?.toString(),
                "Track" to trackNumber?.toString(),
                "Discs" to discCount?.takeIf { it > 1 }?.toString(),
                "Tracks" to trackCount?.toString(),
                "Length" to durationMs?.let(::formatLength),
                "Owner" to owner,
                "Visibility" to isPublic?.let { if (it) "Public" else "Private" },
                "Comment" to comment,
            ),
        ),
        InfoSection(
            if (formats.isEmpty()) "File" else "Files",
            audioRows(audioInfo) + rows(
                "Format" to formatsLabel(formats),
                "Size" to sizeBytes?.takeIf { it > 0 }?.let(::formatSize),
                "Track gain" to trackGainDb?.let(::formatGain),
                "Album gain" to albumGainDb?.let(::formatGain),
                "Location" to path,
            ),
        ),
        InfoSection(
            "Activity",
            rows(
                "Plays" to playCount?.toString(),
                "Last played" to lastPlayed?.let(::formatDate),
                "Added" to added?.let(::formatDate),
                "Changed" to changed?.takeIf { it != added }?.let(::formatDate),
            ),
        ),
    ).filter { it.rows.isNotEmpty() }
}

private fun audioRows(info: TrackAudioInfo?) = rows(
    "Codec" to info?.codec?.uppercase(),
    "Sample rate" to info?.sampleRateHz?.let(::sampleRateLabel),
    "Bit depth" to info?.bitDepth?.let { "$it-bit" },
    "Bitrate" to info?.bitrateKbps?.let { "$it kbps" },
    "Channels" to info?.channels?.let {
        when (it) {
            1 -> "Mono"
            2 -> "Stereo"
            else -> it.toString()
        }
    },
)

private fun rows(vararg rows: Pair<String, String?>): List<Pair<String, String>> =
    rows.mapNotNull { (label, value) -> value?.takeIf { it.isNotBlank() }?.let { label to it } }

/** One format per line, with counts only when the files are mixed. */
private fun formatsLabel(formats: Map<String, Int>): String =
    formats.entries.joinToString("\n") { (format, count) -> if (formats.size == 1) format else "$format ($count)" }

private const val SECONDS_PER_MINUTE = 60
private const val SECONDS_PER_HOUR = 3600

/** "3:27", or "1:02:03" from an hour up. */
internal fun formatLength(ms: Long): String {
    val total = ms / 1000
    val hours = total / SECONDS_PER_HOUR
    val minutes = total % SECONDS_PER_HOUR / SECONDS_PER_MINUTE
    val seconds = total % SECONDS_PER_MINUTE
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
}

/** Decimal units, like Android's own storage screens. */
internal fun formatSize(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> "%.2f GB".format(bytes / 1e9)
    bytes >= 1_000_000 -> "%.1f MB".format(bytes / 1e6)
    else -> "%.0f kB".format(bytes / 1e3)
}

private fun formatGain(db: Float): String = "%+.1f dB".format(db)

private fun formatDate(instant: Instant): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .withZone(ZoneId.systemDefault())
        .format(instant)
