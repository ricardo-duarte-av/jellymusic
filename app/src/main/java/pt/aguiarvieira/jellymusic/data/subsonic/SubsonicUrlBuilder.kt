package pt.aguiarvieira.jellymusic.data.subsonic

import pt.aguiarvieira.jellymusic.domain.model.StreamSettings
import pt.aguiarvieira.jellymusic.domain.repository.MediaUrlProvider
import javax.inject.Inject
import javax.inject.Singleton

/** Server-side cap for artwork, matching the Jellyfin builder: thumbnails, not originals. */
private const val ARTWORK_SIZE_PX = 512

/**
 * Builds Subsonic media URLs for the active session. Credentials ride in the query string (as
 * Jellyfin's `ApiKey=` does): ExoPlayer, the media notification and Android Auto fetch these URLs
 * themselves, with no way to add headers.
 */
@Singleton
class SubsonicUrlBuilder @Inject constructor(
    private val client: SubsonicClient,
) : MediaUrlProvider {

    fun coverArtUrl(coverArtId: String?): String? {
        if (coverArtId.isNullOrBlank()) return null
        val creds = client.credentials ?: return null
        return creds.url("getCoverArt", listOf("id" to coverArtId, "size" to ARTWORK_SIZE_PX), json = false)
    }

    override fun streamUrl(trackId: String, settings: StreamSettings): String? {
        val creds = client.credentials ?: return null
        return creds.url("stream", streamParams(trackId, settings), json = false)
    }

    /** Originals come from `download` (which servers don't count as a play); transcodes from `stream`. */
    override fun downloadUrl(trackId: String, settings: StreamSettings): String? {
        if (settings.transcode) return streamUrl(trackId, settings)
        val creds = client.credentials ?: return null
        return creds.url("download", listOf("id" to trackId), json = false)
    }

    companion object {
        /** `format=raw` asks for the original even if the server has a default transcode for us. */
        fun streamParams(trackId: String, settings: StreamSettings): List<Pair<String, Any?>> =
            if (settings.transcode) {
                listOf(
                    "id" to trackId,
                    "format" to settings.codec.container,
                    "maxBitRate" to settings.maxBitrateKbps,
                )
            } else {
                listOf("id" to trackId, "format" to "raw")
            }
    }
}
