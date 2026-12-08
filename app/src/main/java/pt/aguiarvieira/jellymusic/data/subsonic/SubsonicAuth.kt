package pt.aguiarvieira.jellymusic.data.subsonic

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import pt.aguiarvieira.jellymusic.domain.model.Server
import pt.aguiarvieira.jellymusic.domain.model.ServerType
import pt.aguiarvieira.jellymusic.domain.model.UserSession
import java.io.IOException
import java.net.URI
import javax.inject.Inject
import javax.inject.Singleton

/** Finds Subsonic servers at an address and signs in to them. */
@Singleton
class SubsonicAuth @Inject constructor(
    private val http: SubsonicHttp,
) {
    /**
     * Probes [input] for a Subsonic API. An unauthenticated `ping` still answers with a
     * `subsonic-response` (error 10, missing parameters), which is all detection needs.
     */
    suspend fun probe(input: String): Result<Server> {
        var lastError: Throwable? = null
        for (base in candidates(input)) {
            try {
                return Result.success(probeOne(base))
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                lastError = e
            }
        }
        return Result.failure(lastError ?: IOException("No Subsonic server at $input"))
    }

    private suspend fun probeOne(base: String): Server {
        val url = "${restBase(base)}/ping.view?f=json&v=1.16.1&c=$SUBSONIC_CLIENT_NAME"
        val response = try {
            http.get(url)
        } catch (_: SubsonicException) {
            // A failed status is still a Subsonic server answering — exactly what we're probing for.
            return server(base, flavor = null)
        }
        return server(base, flavor = response["type"]?.jsonPrimitive?.contentOrNull)
    }

    private fun server(base: String, flavor: String?): Server {
        val host = runCatching { URI(base).host }.getOrNull() ?: base
        val label = flavor?.replaceFirstChar { it.uppercase() } ?: "Subsonic"
        return Server(id = null, name = "$label · $host", address = base, type = ServerType.SUBSONIC, flavor = flavor)
    }

    /**
     * Signs in with token auth (`md5(password + salt)`), falling back to a hex-encoded password for
     * servers that can't do tokens (error 41, e.g. LDAP-backed accounts). The password itself is
     * never stored.
     */
    suspend fun login(server: Server, username: String, password: String): UserSession {
        val token = SubsonicCredentials.forPassword(server.address, username, password)
        val creds = try {
            ping(token)
            token
        } catch (e: SubsonicException) {
            if (e.code != SubsonicException.TOKEN_AUTH_UNSUPPORTED) throw e.friendly()
            SubsonicCredentials.forLegacyPassword(server.address, username, password).also {
                try {
                    ping(it)
                } catch (legacy: SubsonicException) {
                    throw legacy.friendly()
                }
            }
        }
        // Prefer the flavor the authenticated ping reports (some servers hide it from anonymous calls).
        val flavor = runCatching { ping(creds)["type"]?.jsonPrimitive?.contentOrNull }.getOrNull() ?: server.flavor
        return UserSession(
            serverUrl = server.address,
            serverName = server.name,
            // Subsonic has no user ids; the username identifies the account.
            userId = username,
            userName = username,
            accessToken = creds.secret,
            type = ServerType.SUBSONIC,
            authSalt = creds.salt,
            flavor = flavor,
        )
    }

    private suspend fun ping(creds: SubsonicCredentials) = http.get(creds.url("ping"))

    private fun SubsonicException.friendly(): Exception =
        if (code == SubsonicException.WRONG_CREDENTIALS) {
            IllegalArgumentException("Incorrect username or password")
        } else {
            this
        }

    companion object {
        /** The base URLs to try for what the user typed: https first when there's no scheme. */
        fun candidates(input: String): List<String> {
            val trimmed = input.trim().trimEnd('/').removeSuffix("/rest")
            return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                listOf(trimmed)
            } else {
                listOf("https://$trimmed", "http://$trimmed")
            }
        }
    }
}
