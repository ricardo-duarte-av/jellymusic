package pt.aguiarvieira.jellymusic.playback

import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.source.ShuffleOrder
import kotlin.random.Random

/**
 * A shuffle order that keeps songs appended to the end of the queue at the end of the play order
 * too (shuffled among themselves), instead of scattering them through it like
 * [androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder] does.
 *
 * With the default order, songs [QueueAutoplay] adds near the end of a shuffled queue could land
 * before the current song and never play. A new queue (insertion into an empty order) and any
 * insertion that isn't an append are shuffled exactly as before.
 */
@UnstableApi
class AppendingShuffleOrder private constructor(
    private val shuffled: IntArray,
    private val random: Random,
) : ShuffleOrder {

    constructor(length: Int = 0, random: Random = Random.Default) :
        this(IntArray(length) { it }.apply { shuffle(random) }, random)

    /** Position in [shuffled] of each queue index. */
    private val positions = IntArray(shuffled.size).also { pos -> shuffled.forEachIndexed { i, idx -> pos[idx] = i } }

    override fun getLength(): Int = shuffled.size

    override fun getNextIndex(index: Int): Int =
        positions[index].let { if (it + 1 < shuffled.size) shuffled[it + 1] else C.INDEX_UNSET }

    override fun getPreviousIndex(index: Int): Int =
        positions[index].let { if (it > 0) shuffled[it - 1] else C.INDEX_UNSET }

    override fun getLastIndex(): Int = if (shuffled.isEmpty()) C.INDEX_UNSET else shuffled.last()

    override fun getFirstIndex(): Int = if (shuffled.isEmpty()) C.INDEX_UNSET else shuffled.first()

    override fun cloneAndInsert(insertionIndex: Int, insertionCount: Int): ShuffleOrder {
        val shifted = shuffled.map { if (it >= insertionIndex) it + insertionCount else it }
        val added = (insertionIndex until insertionIndex + insertionCount).shuffled(random)
        if (insertionIndex == shuffled.size) {
            // An append (or a brand-new queue): the new songs play after everything already queued.
            return AppendingShuffleOrder((shifted + added).toIntArray(), random)
        }
        // Anywhere else: each new song goes to a random place, as DefaultShuffleOrder does.
        val result = shifted.toMutableList()
        for (idx in added) result.add(random.nextInt(result.size + 1), idx)
        return AppendingShuffleOrder(result.toIntArray(), random)
    }

    override fun cloneAndRemove(indexFrom: Int, indexToExclusive: Int): ShuffleOrder {
        val count = indexToExclusive - indexFrom
        val kept = shuffled
            .filter { it < indexFrom || it >= indexToExclusive }
            .map { if (it >= indexToExclusive) it - count else it }
        return AppendingShuffleOrder(kept.toIntArray(), random)
    }

    override fun cloneAndClear(): ShuffleOrder = AppendingShuffleOrder(IntArray(0), random)
}
