package pt.aguiarvieira.jellymusic.domain.playlist

import org.junit.Assert.assertEquals
import org.junit.Test
import pt.aguiarvieira.jellymusic.domain.model.Track

class PlaylistCollageTest {

    private fun track(id: String, albumId: String?, art: String? = "art:$id", album: String? = null) = Track(
        id = id, name = id, artist = null, album = album, albumId = albumId, artistId = null,
        discNumber = null, trackNumber = null, durationMs = null, artworkUrl = art,
    )

    @Test
    fun `five whole albums give the first track of four different albums`() {
        // Every song has its own cover id (as on Gonic), so only the album tells them apart.
        val tracks = (1..5).flatMap { album -> (1..10).map { n -> track("a$album-t$n", "al-$album") } }
        assertEquals(listOf("art:a1-t1", "art:a2-t1", "art:a3-t1", "art:a4-t1"), collageCovers(tracks))
    }

    @Test
    fun `songs without artwork are skipped and fewer albums give fewer covers`() {
        val tracks = listOf(
            track("x", "al-1", art = null),
            track("y", "al-1"),
            track("z", "al-2"),
            track("w", "al-2"),
        )
        assertEquals(listOf("art:y", "art:z"), collageCovers(tracks))
    }

    @Test
    fun `falls back to the album name when there is no album id`() {
        val tracks = listOf(
            track("a", null, album = "Same"),
            track("b", null, album = "Same"),
            track("c", null, album = "Other"),
        )
        assertEquals(listOf("art:a", "art:c"), collageCovers(tracks))
    }
}
