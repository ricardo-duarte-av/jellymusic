package pt.aguiarvieira.jellymusic.ui.feature.info

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.aguiarvieira.jellymusic.domain.model.ItemDetails
import pt.aguiarvieira.jellymusic.domain.model.Track
import pt.aguiarvieira.jellymusic.domain.model.TrackAudioInfo
import pt.aguiarvieira.jellymusic.domain.model.TrackFile
import pt.aguiarvieira.jellymusic.domain.model.commonFolder
import pt.aguiarvieira.jellymusic.domain.model.withFiles

class InfoSectionsTest {

    private fun file(codec: String, size: Long?, path: String?) = TrackFile(
        Track(
            id = path.orEmpty(), name = "", artist = null, album = null, albumId = null, artistId = null,
            discNumber = null, trackNumber = null, durationMs = 60_000, artworkUrl = null,
            audioInfo = TrackAudioInfo(codec, null, null, null, null),
        ),
        size,
        path,
    )

    @Test
    fun `empty details show nothing`() {
        assertTrue(infoSections(ItemDetails()).isEmpty())
    }

    @Test
    fun `album artist is hidden when it repeats the artist`() {
        val rows = infoSections(ItemDetails(artist = "A", albumArtist = "A")).single().rows
        assertEquals(listOf("Artist" to "A"), rows)
    }

    @Test
    fun `mixed formats are listed with counts, most common first`() {
        val details = ItemDetails().withFiles(
            listOf(file("mp3", 1, "x/1"), file("flac", 2, "x/2"), file("flac", 3, "x/3")),
        )
        assertEquals(6L, details.sizeBytes)
        assertEquals(180_000L, details.durationMs)
        val files = infoSections(details).first { it.title == "Files" }.rows.toMap()
        assertEquals("FLAC (2)\nMP3 (1)", files["Format"])
    }

    @Test
    fun `size needs every file's`() {
        assertNull(ItemDetails().withFiles(listOf(file("mp3", 1, "a"), file("mp3", null, "b"))).sizeBytes)
    }

    @Test
    fun `common folder only when all files share it`() {
        assertEquals("a/b", commonFolder(listOf(file("mp3", 1, "a/b/1"), file("mp3", 1, "a/b/2"))))
        assertNull(commonFolder(listOf(file("mp3", 1, "a/b/1"), file("mp3", 1, "a/c/2"))))
        assertNull(commonFolder(listOf(file("mp3", 1, null))))
    }

    @Test
    fun `lengths gain hours when needed`() {
        assertEquals("3:27", formatLength(207_000))
        assertEquals("1:02:03", formatLength(3_723_000))
    }
}
