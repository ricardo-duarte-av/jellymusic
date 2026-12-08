package pt.aguiarvieira.jellymusic.domain.repository

import pt.aguiarvieira.jellymusic.domain.model.StreamSettings

/** Builds authenticated audio URLs for the active server. Null when signed out. */
interface MediaUrlProvider {
    /** Progressive stream for playback (fetched whole into the streaming cache). */
    fun streamUrl(trackId: String, settings: StreamSettings): String?

    /** URL for an offline download (may differ from [streamUrl] so it isn't counted as a play). */
    fun downloadUrl(trackId: String, settings: StreamSettings): String? = streamUrl(trackId, settings)
}
