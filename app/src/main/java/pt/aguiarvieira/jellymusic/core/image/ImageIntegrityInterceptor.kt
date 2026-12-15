package pt.aguiarvieira.jellymusic.core.image

import okhttp3.Interceptor
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import android.util.Log
import java.io.IOException

/**
 * Refuses artwork responses that arrived incomplete, so Coil never decodes or caches a half cover.
 *
 * Reads each image fully, then checks it against its `Content-Length` (when the body isn't
 * re-encoded) and against its format's end marker ([ImageIntegrity]). A short one is fetched again;
 * if that is short too, the load fails with an [IOException]: Coil shows the placeholder, caches
 * nothing, and tries again the next time the cover is shown.
 *
 * One exception: when both attempts return the same full `Content-Length` but no end marker, the
 * server really is serving that file (an encoder that writes trailing data, or a cover already
 * broken on the server). Refusing it would only swap one blank for another, so it passes, logged.
 */
class ImageIntegrityInterceptor(
    /**
     * Where rejections are reported. Android's log directly, not the debug-only Logx: these are rare,
     * and they're the evidence for why a cover failed, so release builds keep them too.
     */
    private val warn: (String) -> Unit = { Log.w(TAG, it) },
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        var previous: Attempt? = null
        repeat(ATTEMPTS) { attempt ->
            val response = chain.proceed(chain.request())
            if (!response.isSuccessful) return response
            val body = response.body ?: return response
            val contentType = body.contentType()
            // Reading the whole body is what surfaces a dropped connection as an IOException.
            val bytes = body.use { it.bytes() }
            val expected = response.header("Content-Length")?.toLongOrNull()
                ?.takeIf { response.header("Content-Encoding") == null }
            val lengthOk = expected == null || bytes.size.toLong() == expected
            val verdict = ImageIntegrity.check(bytes)
            val current = Attempt(bytes.size, lengthOk && expected != null)

            val accept = lengthOk && verdict != ImageIntegrity.Verdict.TRUNCATED
            val serverConsistent = verdict == ImageIntegrity.Verdict.TRUNCATED && current.fullLength &&
                previous?.let { it.fullLength && it.size == current.size } == true
            if (accept || serverConsistent) {
                if (serverConsistent) {
                    warn("Artwork has no end marker but the server sends it whole: ${describe(chain)}")
                }
                return response.newBuilder().body(bytes.toResponseBody(contentType)).build()
            }
            warn(
                "Incomplete artwork (attempt ${attempt + 1}/$ATTEMPTS): got ${bytes.size} bytes" +
                    (expected?.let { " of $it" } ?: "") + ", ${verdict.name.lowercase()} — ${describe(chain)}",
            )
            previous = current
        }
        throw IOException("Artwork download incomplete after $ATTEMPTS attempts")
    }

    /** Host and path only: the query string carries auth tokens. */
    private fun describe(chain: Interceptor.Chain): String =
        chain.request().url.let { "${it.host}${it.encodedPath}" }

    private data class Attempt(val size: Int, val fullLength: Boolean)

    private companion object {
        const val TAG = "ImageIntegrity"
        const val ATTEMPTS = 2
    }
}
