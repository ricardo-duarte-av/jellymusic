package pt.aguiarvieira.jellymusic.data.listenbrainz

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import pt.aguiarvieira.jellymusic.BuildConfig
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

private const val BASE_URL = "https://api.listenbrainz.org/1/"
private const val TIMEOUT_MS = 15_000
private const val CLIENT_NAME = "JellyMusic"

/** Track details sent to ListenBrainz. */
data class ListenMetadata(
    val trackName: String,
    val artistName: String,
    val releaseName: String?,
    val durationMs: Long?,
)

/** A listen to submit: [listenedAt] is when it started playing, in Unix seconds. */
data class Listen(val listenedAt: Long, val metadata: ListenMetadata)

/** Outcome of a ListenBrainz call that can fail in ways the caller handles differently. */
sealed interface SubmitResult {
    data object Ok : SubmitResult

    /** The token was rejected (401): stop sending until the user reconnects. */
    data object Unauthorized : SubmitResult

    /** The server refused the data itself (400): retrying the same listens won't help. */
    data object Rejected : SubmitResult

    /** Network failure, rate limit or server error: try again later. */
    data object Retry : SubmitResult
}

/**
 * Minimal ListenBrainz API client (https://listenbrainz.readthedocs.io/en/latest/users/api/).
 * Authenticates with the user's token from their ListenBrainz profile page. Uses plain
 * [HttpURLConnection] and hand-built JSON: two endpoints don't warrant another HTTP stack, and
 * nothing here is (de)serialized reflectively, so R8 needs no keep rules.
 */
@Singleton
class ListenBrainzApi @Inject constructor() {

    /** The username the token belongs to, null if it's invalid. Throws [IOException] if unreachable. */
    suspend fun validateToken(token: String): String? {
        val (code, body) = request("validate-token", token, body = null)
        if (code != HttpURLConnection.HTTP_OK) {
            if (code == HttpURLConnection.HTTP_UNAUTHORIZED || code == HttpURLConnection.HTTP_BAD_REQUEST) return null
            throw IOException("validate-token returned HTTP $code")
        }
        val json = runCatching { Json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        if (json["valid"]?.jsonPrimitive?.booleanOrNull != true) return null
        return json["user_name"]?.jsonPrimitive?.contentOrNull
    }

    suspend fun playingNow(token: String, metadata: ListenMetadata): SubmitResult =
        submit(token, "playing_now", listOf(buildJsonObject { put("track_metadata", metadata.toJson()) }))

    /** Submits finished listens; more than one goes as an `import`, as the API requires. */
    suspend fun submitListens(token: String, listens: List<Listen>): SubmitResult {
        if (listens.isEmpty()) return SubmitResult.Ok
        val payload = listens.map {
            buildJsonObject {
                put("listened_at", it.listenedAt)
                put("track_metadata", it.metadata.toJson())
            }
        }
        return submit(token, if (listens.size == 1) "single" else "import", payload)
    }

    private suspend fun submit(token: String, type: String, payload: List<JsonObject>): SubmitResult {
        val body = buildJsonObject {
            put("listen_type", type)
            put("payload", buildJsonArray { payload.forEach { add(it) } })
        }.toString()
        val code = try {
            request("submit-listens", token, body).first
        } catch (_: IOException) {
            return SubmitResult.Retry
        }
        return when (code) {
            HttpURLConnection.HTTP_OK -> SubmitResult.Ok
            HttpURLConnection.HTTP_UNAUTHORIZED -> SubmitResult.Unauthorized
            HttpURLConnection.HTTP_BAD_REQUEST -> SubmitResult.Rejected
            else -> SubmitResult.Retry
        }
    }

    private fun ListenMetadata.toJson() = buildJsonObject {
        put("artist_name", artistName)
        put("track_name", trackName)
        releaseName?.let { put("release_name", it) }
        put(
            "additional_info",
            buildJsonObject {
                durationMs?.takeIf { it > 0 }?.let { put("duration_ms", it) }
                put("media_player", CLIENT_NAME)
                put("submission_client", CLIENT_NAME)
                put("submission_client_version", BuildConfig.VERSION_NAME)
            },
        )
    }

    /** POSTs [body] (or GETs when null) and returns the status code and response body. */
    private suspend fun request(path: String, token: String, body: String?): Pair<Int, String> =
        withContext(Dispatchers.IO) {
            val connection = URL(BASE_URL + path).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                connection.setRequestProperty("Authorization", "Token $token")
                connection.setRequestProperty("User-Agent", "$CLIENT_NAME/${BuildConfig.VERSION_NAME}")
                if (body != null) {
                    connection.requestMethod = "POST"
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.outputStream.use { it.write(body.toByteArray()) }
                }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                code to (stream?.bufferedReader()?.use { it.readText() } ?: "")
            } finally {
                connection.disconnect()
            }
        }
}
