package pt.aguiarvieira.jellymusic.data.download

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pt.aguiarvieira.jellymusic.core.image.ImageIntegrity
import android.util.Log
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persists album artwork to disk so downloaded content shows covers offline. Keyed by item id
 * (usually the album id, shared across its tracks), stored under filesDir/artwork/<id>.img.
 */
@Singleton
class ArtworkCache @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val dir: File
        get() = File(context.filesDir, "artwork").apply { mkdirs() }

    private fun fileFor(itemId: String) = File(dir, "$itemId.img")

    /**
     * Downloads [remoteUrl] to disk keyed by [itemId], once. Returns the absolute local path (or the
     * existing one), or null if there's nothing to cache / the fetch failed.
     */
    suspend fun cache(itemId: String, remoteUrl: String?): String? = withContext(Dispatchers.IO) {
        if (remoteUrl.isNullOrBlank()) return@withContext null
        val out = fileFor(itemId)
        // An existing file is only a hit when it's a whole image. A zero-length one is the debris of
        // an interrupted write, and a cut-off one shows as a half-drawn cover; either would stay
        // forever (this path is baked into artworkPath in Room and rendered as file://…, so nothing
        // else would ever re-fetch it). Drop it and download again.
        if (out.exists()) {
            if (isWhole(out)) return@withContext out.absolutePath
            Log.w(TAG, "Replacing incomplete saved artwork for $itemId")
            out.delete()
        }
        repeat(ATTEMPTS) { attempt ->
            download(itemId, remoteUrl, out)?.let { return@withContext it }
            Log.w(TAG, "Artwork for $itemId failed or arrived incomplete (attempt ${attempt + 1}/$ATTEMPTS)")
        }
        null
    }

    /**
     * Re-downloads a saved cover that turns out to be cut off (from before covers were checked),
     * keeping its path so the Room rows pointing at it stay valid. No-op for whole or missing files.
     */
    suspend fun repairIfBroken(path: String, remoteUrl: String?) = withContext(Dispatchers.IO) {
        val file = File(path)
        if (!file.exists() || file.parentFile != dir || isWhole(file)) return@withContext
        cache(file.nameWithoutExtension, remoteUrl)
    }

    private fun isWhole(file: File): Boolean =
        file.length() > 0 && ImageIntegrity.check(file) != ImageIntegrity.Verdict.TRUNCATED

    /** One download attempt into [out] via a scratch file; the path when it arrived whole, else null. */
    private fun download(itemId: String, remoteUrl: String, out: File): String? {
        val tmp = File(dir, "$itemId.tmp")
        return runCatching {
            val connection = (URL(remoteUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                instanceFollowRedirects = true
            }
            try {
                connection.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
                // A dropped connection can end the stream early without an error: check the length
                // the server announced, then that the image itself runs to its end marker.
                val expected = connection.contentLengthLong.takeIf { connection.contentEncoding == null }
                check(expected == null || expected < 0 || tmp.length() == expected) {
                    "Got ${tmp.length()} of $expected bytes"
                }
                check(isWhole(tmp)) { "Image data stops early (${tmp.length()} bytes)" }
                if (out.exists()) out.delete()
                // Report success only when the cover is in place under its final name — returning a
                // path for a rename that didn't happen is what poisons the cache in the first place.
                check(tmp.renameTo(out)) { "Could not move artwork for $itemId into place" }
            } finally {
                connection.disconnect()
            }
            out.absolutePath
        }.onFailure {
            Log.w(TAG, "Artwork download for $itemId: ${it.message}")
        }.also {
            // Nothing reads the scratch file after this point; leaving it behind on failure just
            // accumulates orphan .tmp files in filesDir/artwork.
            tmp.delete()
        }.getOrNull()
    }

    fun clearAll() {
        dir.listFiles()?.forEach { it.delete() }
    }

    fun delete(itemId: String?) {
        if (!itemId.isNullOrBlank()) fileFor(itemId).delete()
    }

    private companion object {
        const val TAG = "ArtworkCache"
        const val ATTEMPTS = 2
        const val TIMEOUT_MS = 15_000
    }
}
