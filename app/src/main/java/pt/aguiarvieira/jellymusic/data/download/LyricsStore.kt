package pt.aguiarvieira.jellymusic.data.download

import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import pt.aguiarvieira.jellymusic.domain.model.LyricLine
import pt.aguiarvieira.jellymusic.domain.model.Lyrics
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lyrics saved with downloaded tracks, so they show offline. One file per track under
 * filesDir/lyrics: `<trackId>.json` holds the lyrics, and an empty `<trackId>.none` records that the
 * server had none, so the repair pass doesn't ask again at every start.
 *
 * Written with org.json rather than kotlinx.serialization: nothing here is reflective, so release
 * builds need no keep rule.
 */
@Singleton
class LyricsStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val dir: File
        get() = File(context.filesDir, "lyrics").apply { mkdirs() }

    private fun lyricsFile(trackId: String) = File(dir, "$trackId.json")
    private fun noneFile(trackId: String) = File(dir, "$trackId.none")

    /** True once the server has been asked for this track, whatever it answered. */
    suspend fun has(trackId: String): Boolean = withContext(Dispatchers.IO) {
        lyricsFile(trackId).exists() || noneFile(trackId).exists()
    }

    /** The saved lyrics, or null when none are saved (or the track has none). */
    suspend fun load(trackId: String): Lyrics? = withContext(Dispatchers.IO) {
        val file = lyricsFile(trackId)
        if (!file.exists()) return@withContext null
        runCatching { decode(file.readText()) }
            .onFailure { Log.w(TAG, "Unreadable saved lyrics for $trackId; dropping them", it) }
            .getOrElse {
                // A damaged file would otherwise hide the server's lyrics forever; let repair refetch.
                file.delete()
                null
            }
    }

    /** Saves [lyrics] for [trackId]; null records that the track has none. */
    suspend fun save(trackId: String, lyrics: Lyrics?) = withContext(Dispatchers.IO) {
        if (lyrics == null) {
            lyricsFile(trackId).delete()
            noneFile(trackId).createNewFile()
            return@withContext
        }
        // Write aside and rename, so a crash mid-write can't leave half a file that reads as whole.
        val tmp = File(dir, "$trackId.tmp")
        tmp.writeText(encode(lyrics))
        noneFile(trackId).delete()
        if (!tmp.renameTo(lyricsFile(trackId))) tmp.delete()
    }

    suspend fun delete(trackIds: Collection<String>) = withContext(Dispatchers.IO) {
        trackIds.forEach { id ->
            lyricsFile(id).delete()
            noneFile(id).delete()
        }
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        dir.listFiles()?.forEach { it.delete() }
    }

    private fun encode(lyrics: Lyrics): String = JSONObject()
        .put(KEY_SYNCED, lyrics.synced)
        .put(
            KEY_LINES,
            JSONArray().apply {
                lyrics.lines.forEach { line ->
                    put(JSONObject().put(KEY_TEXT, line.text).apply { line.startMs?.let { put(KEY_START, it) } })
                }
            },
        )
        .toString()

    private fun decode(text: String): Lyrics {
        val json = JSONObject(text)
        val array = json.getJSONArray(KEY_LINES)
        val lines = List(array.length()) { i ->
            val line = array.getJSONObject(i)
            LyricLine(
                text = line.getString(KEY_TEXT),
                startMs = if (line.has(KEY_START)) line.getLong(KEY_START) else null,
            )
        }
        return Lyrics(lines = lines, synced = json.getBoolean(KEY_SYNCED))
    }

    private companion object {
        const val TAG = "LyricsStore"
        const val KEY_SYNCED = "synced"
        const val KEY_LINES = "lines"
        const val KEY_TEXT = "text"
        const val KEY_START = "startMs"
    }
}
