package pt.aguiarvieira.jellymusic.data.subsonic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import pt.aguiarvieira.jellymusic.domain.model.AlbumSort
import pt.aguiarvieira.jellymusic.domain.model.AudioCodec
import pt.aguiarvieira.jellymusic.domain.model.StreamSettings
import java.io.IOException

class SubsonicApiTest {

    private val http = SubsonicHttp()
    private val mapper = SubsonicMapper { id -> id?.let { "art:$it" } }

    private fun fixture(name: String): String =
        requireNotNull(javaClass.classLoader?.getResource("subsonic/$name")) { "missing fixture $name" }.readText()

    @Test
    fun `playlists know their visibility and whether they are the user's own`() {
        val mine = SubsonicMapper(currentUser = { "Alice" }) { it }
        val own = mine.playlist(PlaylistDto(id = "1", name = "Mine", public = true, owner = "alice"))
        assertEquals(true, own.isPublic)
        assertEquals(true, own.canEdit)
        val theirs = mine.playlist(PlaylistDto(id = "2", name = "Theirs", public = true, owner = "bob"))
        assertEquals(false, theirs.canEdit)
        assertEquals("bob", theirs.owner)
        // Servers that don't report an owner: assume editable and let the server refuse.
        assertEquals(true, mine.playlist(PlaylistDto(id = "3", name = "Old")).canEdit)
    }

    @Test
    fun `token is md5 of password plus salt`() {
        // The example from the Subsonic API docs.
        assertEquals("26719a1196d2a940705a59634eb18eab", SubsonicCredentials.md5Hex("sesame" + "c19b2d"))
    }

    @Test
    fun `urls carry the view suffix and auth params`() {
        val creds = SubsonicCredentials("https://music.example.com/", "alice", "tok", "salt")
        val url = creds.url("getAlbum", listOf("id" to "al 1", "skip" to null))
        assertEquals(
            "https://music.example.com/rest/getAlbum.view?u=alice&t=tok&s=salt&v=1.16.1&c=JellyMusic&f=json&id=al+1",
            url,
        )
    }

    @Test
    fun `legacy password auth uses enc hex`() {
        val creds = SubsonicCredentials.forLegacyPassword("https://x/rest", "bob", "pw")
        assertTrue(creds.url("ping").startsWith("https://x/rest/ping.view?u=bob&p=enc:7077&"))
    }

    @Test
    fun `stream params request the original unless transcoding`() {
        assertEquals(
            listOf("id" to "tr-1", "format" to "raw"),
            SubsonicUrlBuilder.streamParams("tr-1", StreamSettings(transcode = false)),
        )
        assertEquals(
            listOf("id" to "tr-1", "format" to "opus", "maxBitRate" to 128),
            SubsonicUrlBuilder.streamParams("tr-1", StreamSettings(true, AudioCodec.OPUS, 128)),
        )
    }

    @Test
    fun `failed status becomes a SubsonicException with its code`() {
        try {
            http.parse(fixture("error40.json"))
            fail("expected an exception")
        } catch (e: SubsonicException) {
            assertEquals(40, e.code)
            assertTrue(e.isAuthFailure)
        }
    }

    @Test(expected = IOException::class)
    fun `non subsonic body is an IOException`() {
        http.parse("<html>nope</html>", 404)
    }

    @Test
    fun `album maps tracks with replaygain`() {
        val album = http.decode(http.parse(fixture("getAlbum.json")), "album", AlbumDto.serializer())!!
        val tracks = album.song.map(mapper::track)
        assertEquals(3, tracks.size)
        val second = tracks[1]
        assertEquals("tr-3351", second.id)
        assertEquals("Opening Titles", second.name)
        assertEquals("al-184", second.albumId)
        assertEquals("ar-250", second.artistId)
        assertEquals(2, second.trackNumber)
        assertEquals(1, second.discNumber)
        assertEquals(114_000L, second.durationMs)
        assertEquals(-4.19f, second.normalizationGainDb!!, 0.001f)
        assertEquals("art:tr-3351", second.artworkUrl)
        assertEquals("flac", second.audioInfo?.codec)
        assertFalse(second.isFavorite)
        assertEquals(-4.14f, album.song.firstNotNullOf { it.replayGain?.albumGain }, 0.001f)

        val domainAlbum = mapper.album(album)
        assertEquals("Myst III: Exile (The Soundtrack)", domainAlbum.name)
        assertEquals(2001, domainAlbum.year)
    }

    @Test
    fun `artists index flattens`() {
        val artists = http.decode(http.parse(fixture("getArtists.json")), "artists", IndexesDto.serializer())!!
            .index.flatMap { it.artist }
        assertTrue(artists.isNotEmpty())
        assertTrue(artists.all { it.id.startsWith("ar-") })
    }

    @Test
    fun `numeric music folder ids decode as strings`() {
        val folders = http.decode(http.parse(fixture("getMusicFolders.json")), "musicFolders", MusicFoldersDto.serializer())!!
        assertEquals(listOf("0", "1", "2"), folders.musicFolder.map { it.id })
    }

    @Test
    fun `null structured lyrics mean no lyrics`() {
        val list = http.decode(http.parse(fixture("getLyricsBySongId_null.json")), "lyricsList", LyricsListDto.serializer())
        assertNull(list?.structuredLyrics?.toLyrics())
    }

    @Test
    fun `synced lyrics are preferred and offset applied`() {
        val lyrics = listOf(
            StructuredLyricsDto(synced = false, line = listOf(LyricLineDto(value = "plain"))),
            StructuredLyricsDto(
                synced = true,
                offset = 100,
                line = listOf(LyricLineDto(start = 0, value = "a"), LyricLineDto(start = 1000, value = "b")),
            ),
        ).toLyrics()!!
        assertTrue(lyrics.synced)
        assertEquals(listOf(100L, 1100L), lyrics.lines.map { it.startMs })
    }

    @Test
    fun `album sorts map to getAlbumList2 types`() {
        assertEquals(listOf("type" to "starred"), albumListParams(AlbumSort.NAME, false, favoritesOnly = true))
        assertEquals(listOf("type" to "newest"), albumListParams(AlbumSort.DATE_ADDED, false, false))
        assertEquals(
            listOf("type" to "byYear", "fromYear" to 9999, "toYear" to 0),
            albumListParams(AlbumSort.DATE_RELEASED, descending = true, favoritesOnly = false),
        )
    }

    @Test
    fun `address candidates add a scheme and drop rest`() {
        assertEquals(listOf("https://h", "http://h"), SubsonicAuth.candidates("h/rest/"))
        assertEquals(listOf("http://h:4533"), SubsonicAuth.candidates("http://h:4533"))
    }

    @Test
    fun `bio html is stripped`() {
        assertEquals("Band.\nMore", "Band.<br/>More <a href=\"x\">Read more on Last.fm</a>".stripHtml())
    }
}
