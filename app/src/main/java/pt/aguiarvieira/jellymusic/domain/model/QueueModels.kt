package pt.aguiarvieira.jellymusic.domain.model

import kotlinx.serialization.Serializable

/** A single queue entry, persisted so the play queue survives process death. */
@Serializable
data class QueueTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val albumId: String? = null,
    val artistId: String? = null,
    val artworkUrl: String? = null,
    val durationMs: Long? = null,
    val normalizationGainDb: Float? = null,
)

/** What kind of library item a play queue was started from. */
@Serializable
enum class QueueSourceType { ALBUM, PLAYLIST, ARTIST, FOLDER, RADIO }

/**
 * Where the play queue came from: the album, playlist, artist (mix) or folder the user started it
 * on. Null for queues with no single origin (a search result, a remote queue, a downloads list).
 * Drives the "now playing" badges in the browse lists, the Play/Pause state of a detail screen's
 * Play button, and the "Playing from" line in the full player.
 */
@Serializable
data class QueueSource(
    val type: QueueSourceType,
    val id: String,
    val name: String,
) {
    fun matches(type: QueueSourceType, id: String): Boolean = this.type == type && this.id == id
}

/** A snapshot of the play queue: the ordered items, the current index and position. */
@Serializable
data class PersistedQueue(
    val items: List<QueueTrack>,
    val index: Int,
    val positionMs: Long,
    /** When this snapshot was taken (device clock); 0 for snapshots from older versions. */
    val savedAtMs: Long = 0L,
    /** Where the queue was started from; null for older snapshots and queues with no single origin. */
    val source: QueueSource? = null,
)

/** Rebuild a playable [Track] from a persisted queue entry (missing fields aren't needed to play). */
fun QueueTrack.toTrack(): Track = Track(
    id = id,
    name = title,
    artist = artist.ifEmpty { null },
    album = album,
    albumId = albumId,
    artistId = artistId,
    discNumber = null,
    trackNumber = null,
    durationMs = durationMs,
    artworkUrl = artworkUrl,
    normalizationGainDb = normalizationGainDb,
)
