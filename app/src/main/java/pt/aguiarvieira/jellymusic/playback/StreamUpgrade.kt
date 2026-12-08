package pt.aguiarvieira.jellymusic.playback

import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "StreamUpgrade"

/** Not worth an audible switch with less than this much of the track left. */
private const val MIN_REMAINING_MS = 30_000L

private const val FADE_MS = 160L
private const val FADE_STEPS = 8

/** How long to wait for the re-opened track before fading back in regardless. */
private const val READY_TIMEOUT_MS = 3_000L
private const val READY_POLL_MS = 20L

/**
 * Switches the playing track to the better copy [StreamCache] fetched after the network improved
 * (mobile data → Wi-Fi). The player can't change format mid-stream, so the track is re-opened at the
 * same position from the new copy; a short fade out and back in turns the re-open into a soft dip
 * instead of a cut. While paused it switches silently.
 */
class StreamUpgradeHandler(
    private val player: () -> Player,
    private val streamCache: StreamCache,
    scope: CoroutineScope,
) {
    init {
        scope.launch { streamCache.upgradeReady.collect { swap(it) } }
    }

    private fun isPlayingStream(p: Player, trackId: String): Boolean {
        val item = p.currentMediaItem ?: return false
        return item.mediaId.removePrefix("track/") == trackId && StreamCache.isStreamUri(item.localConfiguration?.uri)
    }

    private suspend fun swap(trackId: String) {
        val p = player()
        val remaining = if (p.duration == C.TIME_UNSET) Long.MAX_VALUE else p.duration - p.currentPosition
        if (!isPlayingStream(p, trackId) || remaining < MIN_REMAINING_MS) {
            streamCache.dropUpgrade(trackId)
            return
        }
        val audible = p.isPlaying
        val volume = p.volume
        if (audible) fade(p, from = volume, to = 0f)
        // The fade suspended: the track may have changed or the player been rebuilt meanwhile.
        val now = player()
        if (!isPlayingStream(now, trackId)) {
            p.volume = volume
            now.volume = volume
            streamCache.dropUpgrade(trackId)
            return
        }
        val quality = streamCache.adoptUpgrade(trackId)
        if (quality == null) {
            now.volume = volume
            return
        }
        val item = checkNotNull(now.currentMediaItem)
        val index = now.currentMediaItemIndex
        val position = now.currentPosition
        val metadata = item.mediaMetadata.buildUpon()
            .setExtras(StreamSettingsExtras.withSettings(item.mediaMetadata.extras, quality))
            .build()
        Log.d(TAG, "Switching $trackId to ${StreamCache.keyFor(trackId, quality)} at $position ms")
        // A different URI makes the player re-open the item, now from the better copy.
        now.replaceMediaItem(index, item.buildUpon().setUri(StreamCache.reloadUri(trackId)).setMediaMetadata(metadata).build())
        now.seekTo(index, position)
        if (audible) {
            withTimeoutOrNull(READY_TIMEOUT_MS) {
                while (now.playbackState != Player.STATE_READY) delay(READY_POLL_MS)
            }
            fade(now, from = 0f, to = volume)
        } else {
            now.volume = volume
        }
    }

    private suspend fun fade(p: Player, from: Float, to: Float) {
        for (step in 1..FADE_STEPS) {
            p.volume = from + (to - from) * step / FADE_STEPS
            delay(FADE_MS / FADE_STEPS)
        }
    }
}
