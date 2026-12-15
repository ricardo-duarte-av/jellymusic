package pt.aguiarvieira.jellymusic.core.image

import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import pt.aguiarvieira.jellymusic.core.image.ImageIntegrity.Verdict
import java.io.IOException

class ImageIntegrityTest {

    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    /** A JPEG-shaped blob: SOI, some entropy data, EOI. */
    private val jpeg = bytes(0xFF, 0xD8, 0xFF, 0xE0) + ByteArray(40_000) { (it % 200).toByte() } + bytes(0xFF, 0xD9)

    private val png = bytes(0x89, 'P'.code, 'N'.code, 'G'.code, 0x0D, 0x0A, 0x1A, 0x0A) + ByteArray(500) +
        "IEND".toByteArray() + ByteArray(4)

    private fun webp(declaredBody: Int, actual: Int): ByteArray {
        val size = declaredBody
        return "RIFF".toByteArray() +
            bytes(size and 0xFF, (size shr 8) and 0xFF, (size shr 16) and 0xFF, (size shr 24) and 0xFF) +
            "WEBP".toByteArray() + ByteArray(actual - 12)
    }

    @Test
    fun `whole images pass and cut-off ones are caught`() {
        assertEquals(Verdict.COMPLETE, ImageIntegrity.check(jpeg))
        assertEquals(Verdict.TRUNCATED, ImageIntegrity.check(jpeg.copyOf(25_000)))
        assertEquals(Verdict.COMPLETE, ImageIntegrity.check(png))
        assertEquals(Verdict.TRUNCATED, ImageIntegrity.check(png.copyOf(300)))
        assertEquals(Verdict.COMPLETE, ImageIntegrity.check(webp(declaredBody = 992, actual = 1000)))
        assertEquals(Verdict.TRUNCATED, ImageIntegrity.check(webp(declaredBody = 992, actual = 600)))
    }

    @Test
    fun `a little padding after the JPEG end marker is fine, unknown formats pass`() {
        assertEquals(Verdict.COMPLETE, ImageIntegrity.check(jpeg + ByteArray(200)))
        assertEquals(Verdict.UNKNOWN, ImageIntegrity.check("GIF89a....".toByteArray()))
        assertEquals(Verdict.TRUNCATED, ImageIntegrity.check(ByteArray(0)))
    }

    @Test
    fun `file check matches the in-memory check`() {
        val file = kotlin.io.path.createTempFile().toFile()
        try {
            file.writeBytes(jpeg)
            assertEquals(Verdict.COMPLETE, ImageIntegrity.check(file))
            file.writeBytes(jpeg.copyOf(1_000))
            assertEquals(Verdict.TRUNCATED, ImageIntegrity.check(file))
        } finally {
            file.delete()
        }
    }

    /** Runs the interceptor in a real OkHttp client whose "server" serves [responses] in turn. */
    private fun fetch(vararg responses: Pair<ByteArray, Long?>): Pair<ByteArray, Int> {
        var calls = 0
        val server = Interceptor { chain ->
            val (body, length) = responses[minOf(calls++, responses.lastIndex)]
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_2)
                .code(200)
                .message("OK")
                .apply { length?.let { header("Content-Length", it.toString()) } }
                .body(body.toResponseBody("image/jpeg".toMediaType()))
                .build()
        }
        val client = OkHttpClient.Builder()
            .addInterceptor(ImageIntegrityInterceptor(warn = {}))
            .addInterceptor(server)
            .build()
        val result = client.newCall(Request.Builder().url("https://example.test/cover.jpg").build()).execute()
            .use { it.body!!.bytes() }
        return result to calls
    }

    @Test
    fun `a short download is fetched again`() {
        val (body, calls) = fetch(jpeg.copyOf(20_000) to jpeg.size.toLong(), jpeg to jpeg.size.toLong())
        assertArrayEquals(jpeg, body)
        assertEquals(2, calls)
    }

    @Test
    fun `two short downloads fail instead of caching half a cover`() {
        assertThrows(IOException::class.java) {
            fetch(jpeg.copyOf(20_000) to jpeg.size.toLong(), jpeg.copyOf(30_000) to jpeg.size.toLong())
        }
    }

    @Test
    fun `a whole cover goes through in one request`() {
        val (body, calls) = fetch(jpeg to jpeg.size.toLong())
        assertArrayEquals(jpeg, body)
        assertEquals(1, calls)
    }

    @Test
    fun `a file the server consistently sends without an end marker is passed through`() {
        val odd = jpeg.copyOf(20_000)
        val (body, calls) = fetch(odd to odd.size.toLong(), odd to odd.size.toLong())
        assertArrayEquals(odd, body)
        assertEquals(2, calls)
    }
}
