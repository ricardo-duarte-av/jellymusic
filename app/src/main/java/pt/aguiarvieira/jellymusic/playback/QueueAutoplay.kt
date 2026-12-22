package pt.aguiarvieira.jellymusic.playback

import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import pt.aguiarvieira.jellymusic.data.settings.SettingsStore
import pt.aguiarvieira.jellymusic.domain.model.Track
import pt.aguiarvieira.jellymusic.domain.repository.MusicRepository

/**
 * Endless autoplay: when the queue is about to run out (with repeat off), appends songs similar to
 * the last one in play order, so playback carries on instead of stopping. Works for every queue —
 * album, playlist, mix, song radio — and in the background, since it lives in the service.
 *
 * Fetching starts while the second-to-last song plays, so the next songs are queued well before the
 * last one ends and playback continues gaplessly. If the queue did end first (offline, a slow
 * server), playback resumes on the first appended song.
 */
@UnstableApi
internal class QueueAutoplay(
    private val player: () -> Player,
    private val repository: MusicRepository,
    private val settingsStore: SettingsStore,
    private val mediaItemTree: MediaItemTree,
    private val streamCache: StreamCache,
    private val scope: CoroutineScope,
    /** The queue entry at an index as a [Track], for seeding the mix. */
    private val trackAt: (Int) -> Track?,
) : Player.Listener {

    private var job: Job? = null

    /** Seed of the last extension attempted, so a seed that yields nothing isn't retried on every event. */
    private var lastSeedId: String? = null

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = maybeExtend()

    override fun onRepeatModeChanged(repeatMode: Int) = maybeExtend()

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_ENDED) maybeExtend()
    }

    private fun maybeExtend() {
        val p = player()
        if (job?.isActive == true || !isNearEnd(p)) return
        val lastIndex = p.currentTimeline.getLastWindowIndex(p.shuffleModeEnabled)
        if (lastIndex == C.INDEX_UNSET) return
        val seed = trackAt(lastIndex) ?: return
        if (seed.id == lastSeedId) return
        job = scope.launch {
            if (!settingsStore.autoplay.first()) return@launch
            repository.getTrackMix(seed)
                .onSuccess { mix ->
                    lastSeedId = seed.id
                    append(seed, mix)
                }
                // Offline or a hiccup: not remembered, so the next song change tries again.
                .onFailure { Log.w(TAG, "autoplay mix for ${seed.id} failed", it) }
        }
    }

    /** Whether the queue is about to run out (never, on repeat). */
    private fun isNearEnd(p: Player): Boolean =
        p.repeatMode == Player.REPEAT_MODE_OFF && p.mediaItemCount > 0 && remainingAfterCurrent(p) <= REFILL_THRESHOLD

    private fun append(seed: Track, mix: List<Track>) {
        val p = player()
        // The queue may have been replaced or reordered while fetching: only extend the same ending.
        val lastIndex = p.currentTimeline.getLastWindowIndex(p.shuffleModeEnabled)
        if (lastIndex == C.INDEX_UNSET || p.getMediaItemAt(lastIndex).mediaId != TRACK_PREFIX + seed.id) return
        if (p.repeatMode != Player.REPEAT_MODE_OFF) return
        val queued = (0 until p.mediaItemCount).mapTo(HashSet()) { p.getMediaItemAt(it).mediaId }
        val settings = streamCache.currentStreamSettings()
        val items = mix.filter { TRACK_PREFIX + it.id !in queued }.map { mediaItemTree.trackMediaItem(it, settings) }
        if (items.isEmpty()) return
        val ended = p.playbackState == Player.STATE_ENDED
        val firstNew = p.mediaItemCount
        p.addMediaItems(items)
        Log.d(TAG, "autoplay: appended ${items.size} songs similar to ${seed.id}")
        if (ended) {
            // AppendingShuffleOrder keeps the new songs after the old ones, so in shuffle mode too
            // the first new one in play order follows the song that just ended.
            val next = p.currentTimeline.getNextWindowIndex(lastIndex, Player.REPEAT_MODE_OFF, p.shuffleModeEnabled)
            p.seekTo(if (next != C.INDEX_UNSET) next else firstNew, 0L)
            p.prepare()
            p.play()
        }
    }

    /** Songs still to play after the current one, in play order (shuffle-aware, repeat ignored). */
    private fun remainingAfterCurrent(p: Player): Int {
        val timeline = p.currentTimeline
        if (timeline.isEmpty) return 0
        var index = p.currentMediaItemIndex
        var count = 0
        while (count <= REFILL_THRESHOLD) {
            index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, p.shuffleModeEnabled)
            if (index == C.INDEX_UNSET) break
            count++
        }
        return count
    }

    private companion object {
        const val TAG = "QueueAutoplay"
        const val TRACK_PREFIX = "track/"

        /** Extend once this many songs or fewer remain after the current one. */
        const val REFILL_THRESHOLD = 1
    }
}
