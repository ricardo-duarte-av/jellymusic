package pt.aguiarvieira.jellymusic.data.subsonic

import org.junit.Assert.assertEquals
import org.junit.Test

class SearchRankingTest {

    @Test
    fun `exact, prefix and word-start matches beat plain substrings, keeping server order within a tier`() {
        val server = listOf("Lacrymosa", "NES Chips May Cry", "Crystal Caves", "The Crypt", "Cry", "Crystallize", "Don't Cry")
        val ranked = server.rankedBy("cry", limit = 40) { it }
        assertEquals(
            listOf("Cry", "Crystal Caves", "Crystallize", "NES Chips May Cry", "The Crypt", "Don't Cry", "Lacrymosa"),
            ranked,
        )
    }

    @Test
    fun `limit applies after ranking`() {
        val server = List(50) { "Crystal $it" } + "Cry"
        assertEquals("Cry", server.rankedBy(" CRY ", limit = 40) { it }.first())
    }

    @Test
    fun `items matched on another field sort last`() {
        assertEquals(listOf("Cry", null), listOf(null, "Cry").rankedBy("cry", 10) { it })
    }
}
