package pt.aguiarvieira.jellymusic.domain.repository

import pt.aguiarvieira.jellymusic.domain.model.PlayMethod

/**
 * One server's playback-reporting endpoints. Calls are made by
 * [pt.aguiarvieira.jellymusic.playback.PlaybackReporter], which owns batching and retry policy.
 * Each server implements what it has; the rest are no-ops.
 */
interface PlayReportSink {
    /** Whether there's an active session this sink can report to. */
    val isActive: Boolean

    suspend fun start(trackId: String, positionMs: Long, playMethod: PlayMethod)

    suspend fun progress(trackId: String, positionMs: Long, isPaused: Boolean, playMethod: PlayMethod)

    suspend fun stop(trackId: String, positionMs: Long)

    /** The track was genuinely listened to (same threshold as ListenBrainz), started at [startedAtMs]. */
    suspend fun listened(trackId: String, startedAtMs: Long)
}
