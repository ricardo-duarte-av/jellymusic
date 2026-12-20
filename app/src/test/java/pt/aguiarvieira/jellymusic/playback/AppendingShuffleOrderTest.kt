package pt.aguiarvieira.jellymusic.playback

import androidx.media3.common.C
import androidx.media3.exoplayer.source.ShuffleOrder
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

class AppendingShuffleOrderTest {

    private fun ShuffleOrder.playOrder(): List<Int> {
        val out = mutableListOf<Int>()
        var i = firstIndex
        while (i != C.INDEX_UNSET) {
            out += i
            i = getNextIndex(i)
        }
        return out
    }

    private fun ShuffleOrder.reversePlayOrder(): List<Int> {
        val out = mutableListOf<Int>()
        var i = lastIndex
        while (i != C.INDEX_UNSET) {
            out += i
            i = getPreviousIndex(i)
        }
        return out
    }

    @Test
    fun `new queue is a permutation`() {
        val order = AppendingShuffleOrder(random = Random(1)).cloneAndInsert(0, 10)
        assertEquals((0 until 10).toList(), order.playOrder().sorted())
        assertEquals(order.playOrder().reversed(), order.reversePlayOrder())
    }

    @Test
    fun `appended songs play after all existing ones`() {
        val base = AppendingShuffleOrder(random = Random(2)).cloneAndInsert(0, 10)
        val before = base.playOrder()
        val after = base.cloneAndInsert(10, 5).playOrder()
        assertEquals(before, after.take(10))
        assertEquals((10 until 15).toList(), after.drop(10).sorted())
    }

    @Test
    fun `insert in the middle shifts indices and keeps a permutation`() {
        val base = AppendingShuffleOrder(random = Random(3)).cloneAndInsert(0, 6)
        val after = base.cloneAndInsert(2, 3)
        assertEquals((0 until 9).toList(), after.playOrder().sorted())
        // Existing songs keep their relative order, renumbered past the insertion.
        val expected = base.playOrder().map { if (it >= 2) it + 3 else it }
        assertEquals(expected, after.playOrder().filter { it !in 2 until 5 })
    }

    @Test
    fun `remove renumbers and keeps relative order`() {
        val base = AppendingShuffleOrder(random = Random(4)).cloneAndInsert(0, 8)
        val after = base.cloneAndRemove(3, 5)
        val expected = base.playOrder().filter { it !in 3 until 5 }.map { if (it >= 5) it - 2 else it }
        assertEquals(expected, after.playOrder())
        assertEquals(0, after.cloneAndClear().length)
    }
}
