package pt.aguiarvieira.jellymusic.data.jellyfin

import org.jellyfin.sdk.api.operations.PlayStateApi
import org.jellyfin.sdk.model.api.PlaybackOrder
import org.jellyfin.sdk.model.api.PlaybackProgressInfo
import org.jellyfin.sdk.model.api.PlaybackStartInfo
import org.jellyfin.sdk.model.api.PlaybackStopInfo
import org.jellyfin.sdk.model.api.RepeatMode
import pt.aguiarvieira.jellymusic.domain.model.PlayMethod
import pt.aguiarvieira.jellymusic.domain.repository.PlayReportSink
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import org.jellyfin.sdk.model.api.PlayMethod as JellyfinPlayMethod

private const val TICKS_PER_MS = 10_000L

/**
 * Jellyfin's PlayState API: start/progress/stop keep play counts, resume points and "now playing"
 * current. Jellyfin counts the play itself from those reports, so [listened] has nothing to do.
 */
@Singleton
class JellyfinPlayReportSink @Inject constructor(
    private val clientProvider: JellyfinClientProvider,
) : PlayReportSink {

    override val isActive: Boolean get() = clientProvider.api != null

    override suspend fun start(trackId: String, positionMs: Long, playMethod: PlayMethod) {
        val api = clientProvider.api ?: return
        PlayStateApi(api).reportPlaybackStart(
            PlaybackStartInfo(
                itemId = UUID.fromString(trackId),
                positionTicks = positionMs.toTicks(),
                isPaused = false,
                isMuted = false,
                canSeek = true,
                playMethod = playMethod.toJellyfin(),
                repeatMode = RepeatMode.REPEAT_NONE,
                playbackOrder = PlaybackOrder.DEFAULT,
            ),
        )
    }

    override suspend fun progress(trackId: String, positionMs: Long, isPaused: Boolean, playMethod: PlayMethod) {
        val api = clientProvider.api ?: return
        PlayStateApi(api).reportPlaybackProgress(
            PlaybackProgressInfo(
                itemId = UUID.fromString(trackId),
                positionTicks = positionMs.toTicks(),
                isPaused = isPaused,
                isMuted = false,
                canSeek = true,
                playMethod = playMethod.toJellyfin(),
                repeatMode = RepeatMode.REPEAT_NONE,
                playbackOrder = PlaybackOrder.DEFAULT,
            ),
        )
    }

    override suspend fun stop(trackId: String, positionMs: Long) {
        val api = clientProvider.api ?: return
        PlayStateApi(api).reportPlaybackStopped(
            PlaybackStopInfo(itemId = UUID.fromString(trackId), positionTicks = positionMs.toTicks(), failed = false),
        )
    }

    override suspend fun listened(trackId: String, startedAtMs: Long) = Unit

    private fun PlayMethod.toJellyfin(): JellyfinPlayMethod = when (this) {
        PlayMethod.DIRECT_PLAY -> JellyfinPlayMethod.DIRECT_PLAY
        PlayMethod.TRANSCODE -> JellyfinPlayMethod.TRANSCODE
    }

    private fun Long.toTicks(): Long = coerceAtLeast(0L) * TICKS_PER_MS
}
