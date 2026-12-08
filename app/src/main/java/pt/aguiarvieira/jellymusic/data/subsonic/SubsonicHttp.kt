package pt.aguiarvieira.jellymusic.data.subsonic

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

private const val TIMEOUT_MS = 20_000
private const val API_VERSION = "1.16.1"
const val SUBSONIC_CLIENT_NAME = "JellyMusic"

/** A `status="failed"` Subsonic response. Codes: https://opensubsonic.netlify.app/docs/responses/error/ */
class SubsonicException(val code: Int, message: String?) : Exception("Subsonic error $code: $message") {
    /** The credentials themselves were rejected — the session is dead. */
    val isAuthFailure: Boolean get() = code in AUTH_FAILURE_CODES

    companion object {
        const val WRONG_CREDENTIALS = 40
        const val TOKEN_AUTH_UNSUPPORTED = 41
        const val NOT_FOUND = 70
        private val AUTH_FAILURE_CODES = setOf(WRONG_CREDENTIALS, TOKEN_AUTH_UNSUPPORTED, 42, 43, 44)
    }
}

/**
 * How to authenticate to a Subsonic server. With a [salt] (normal case) [secret] is the token
 * `md5(password + salt)`; without one the server refused token auth and [secret] is the hex-encoded
 * password, sent as `p=enc:…`.
 */
data class SubsonicCredentials(
    val baseUrl: String,
    val username: String,
    val secret: String,
    val salt: String?,
) {
    /** The auth + protocol query string shared by every request. */
    fun authQuery(): String = buildString {
        append("u=").append(username.urlEncode())
        if (salt != null) {
            append("&t=").append(secret).append("&s=").append(salt)
        } else {
            append("&p=enc:").append(secret)
        }
        append("&v=").append(API_VERSION)
        append("&c=").append(SUBSONIC_CLIENT_NAME)
    }

    /** `<base>/rest/<endpoint>.view?…` — Gonic answers 70 "view not found" without the suffix. */
    fun url(endpoint: String, params: List<Pair<String, Any?>> = emptyList(), json: Boolean = true): String =
        buildString {
            append(restBase(baseUrl)).append('/').append(endpoint).append(".view?").append(authQuery())
            if (json) append("&f=json")
            params.forEach { (key, value) ->
                if (value != null) append('&').append(key).append('=').append(value.toString().urlEncode())
            }
        }

    companion object {
        /** Token-auth credentials for [password], with a fresh random salt. */
        fun forPassword(baseUrl: String, username: String, password: String): SubsonicCredentials {
            val salt = randomSalt()
            return SubsonicCredentials(baseUrl, username, md5Hex(password + salt), salt)
        }

        /** Plain (hex-encoded) password credentials, for servers that refuse token auth. */
        fun forLegacyPassword(baseUrl: String, username: String, password: String) =
            SubsonicCredentials(baseUrl, username, password.toByteArray().toHex(), null)

        fun md5Hex(value: String): String =
            MessageDigest.getInstance("MD5").digest(value.toByteArray(Charsets.UTF_8)).toHex()

        private fun randomSalt(): String = ByteArray(8).also { SecureRandom().nextBytes(it) }.toHex()

        private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
    }
}

/** The server's REST root for a base address (tolerates the user typing `…/rest`). */
fun restBase(baseUrl: String): String = baseUrl.trimEnd('/').removeSuffix("/rest") + "/rest"

private fun String.urlEncode(): String = URLEncoder.encode(this, "UTF-8")

/** Plain HTTP + JSON for the Subsonic API. Stateless; [SubsonicClient] adds the active session. */
@Singleton
class SubsonicHttp @Inject constructor() {

    val json = Json {
        ignoreUnknownKeys = true
        // Some servers send null for list fields (Gonic: "structuredLyrics": null) → use the default.
        coerceInputValues = true
        // Folder ids are numbers on some servers, strings on others.
        isLenient = true
        explicitNulls = false
    }

    /**
     * GETs [url] and returns the inner `subsonic-response` object. Throws [SubsonicException] for a
     * failed status, [IOException] for transport errors or a non-Subsonic answer.
     */
    suspend fun get(url: String): JsonObject = withContext(Dispatchers.IO) {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = connection.responseCode
            val body = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() }
                ?: throw IOException("HTTP $code with no body")
            parse(body, code)
        } finally {
            connection.disconnect()
        }
    }

    /** Unwraps a response body; exposed for tests. */
    fun parse(body: String, httpCode: Int = 200): JsonObject {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
        val response = root?.get("subsonic-response")?.jsonObject
            ?: throw IOException("Not a Subsonic response (HTTP $httpCode)")
        if (response["status"]?.jsonPrimitive?.contentOrNull != "ok") {
            val error = response["error"]?.let { json.decodeFromJsonElement(SubsonicErrorDto.serializer(), it) }
            throw SubsonicException(error?.code ?: 0, error?.message)
        }
        return response
    }

    /** Decodes [key] of a response with [deserializer], or null when the server omitted it. */
    fun <T> decode(response: JsonObject, key: String, deserializer: DeserializationStrategy<T>): T? =
        response[key]?.takeIf { it !is JsonNull }?.let { json.decodeFromJsonElement(deserializer, it) }
}
