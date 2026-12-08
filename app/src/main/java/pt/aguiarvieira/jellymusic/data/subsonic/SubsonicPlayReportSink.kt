package pt.aguiarvieira.jellymusic.data.subsonic

import pt.aguiarvieira.jellymusic.domain.model.PlayMethod
import pt.aguiarvieira.jellymusic.domain.repository.PlayReportSink
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Subsonic `scrobble`: `submission=false` marks "now playing"; `submission=true` counts the play
 * (play count, last played, and the server's own Last.fm/ListenBrainz forwarding). Progress and stop
 * have no Subsonic equivalent.
 */
@Singleton
class SubsonicPlayReportSink @Inject constructor(
    private val client: SubsonicClient,
) : PlayReportSink {

    override val isActive: Boolean get() = client.session != null

    override suspend fun start(trackId: String, positionMs: Long, playMethod: PlayMethod) {
        client.call("scrobble", listOf("id" to trackId, "submission" to false))
    }

    override suspend fun progress(trackId: String, positionMs: Long, isPaused: Boolean, playMethod: PlayMethod) = Unit

    override suspend fun stop(trackId: String, positionMs: Long) = Unit

    override suspend fun listened(trackId: String, startedAtMs: Long) {
        client.call("scrobble", listOf("id" to trackId, "submission" to true, "time" to startedAtMs))
    }
}
