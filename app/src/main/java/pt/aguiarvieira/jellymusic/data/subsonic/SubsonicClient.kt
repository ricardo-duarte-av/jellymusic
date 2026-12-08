package pt.aguiarvieira.jellymusic.data.subsonic

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonObject
import pt.aguiarvieira.jellymusic.core.util.Logx
import pt.aguiarvieira.jellymusic.data.session.SessionManager
import pt.aguiarvieira.jellymusic.domain.model.ServerType
import pt.aguiarvieira.jellymusic.domain.model.UserSession
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The active Subsonic session's API: signs every request with the session's credentials, drops the
 * session when the server rejects them, and tracks which OpenSubsonic extensions the server offers.
 */
@Singleton
class SubsonicClient @Inject constructor(
    private val sessionManager: SessionManager,
    val http: SubsonicHttp,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _extensions = MutableStateFlow<Set<String>>(emptySet())

    /** OpenSubsonic extension names the server advertises (empty for plain Subsonic). */
    val extensions: StateFlow<Set<String>> = _extensions.asStateFlow()

    init {
        scope.launch {
            sessionManager.session.collectLatest { session ->
                _extensions.value = emptySet()
                if (session?.type == ServerType.SUBSONIC) loadExtensions()
            }
        }
    }

    /** The active Subsonic session, or null when signed out or on another server type. */
    val session: UserSession?
        get() = sessionManager.session.value?.takeIf { it.type == ServerType.SUBSONIC }

    val credentials: SubsonicCredentials?
        get() = session?.let { SubsonicCredentials(it.serverUrl, it.userName, it.accessToken, it.authSalt) }

    /** Calls [endpoint] and returns the inner response. Throws when signed out or on failure. */
    suspend fun call(endpoint: String, params: List<Pair<String, Any?>> = emptyList()): JsonObject {
        val creds = credentials ?: error("Not signed in")
        return try {
            http.get(creds.url(endpoint, params))
        } catch (e: SubsonicException) {
            if (e.isAuthFailure) sessionManager.invalidate()
            throw e
        }
    }

    /** Calls [endpoint] and decodes its [key] element (null when the server left it out). */
    suspend fun <T> get(
        endpoint: String,
        key: String,
        deserializer: DeserializationStrategy<T>,
        params: List<Pair<String, Any?>> = emptyList(),
    ): T? = http.decode(call(endpoint, params), key, deserializer)

    private suspend fun loadExtensions() {
        runCatching {
            get("getOpenSubsonicExtensions", "openSubsonicExtensions", ListSerializer(ExtensionDto.serializer()))
        }.onSuccess { list ->
            _extensions.value = list.orEmpty().map { it.name }.toSet()
        }.onFailure {
            // Plain Subsonic servers don't have the endpoint; that just means "no extensions".
            Logx.d(TAG, "No OpenSubsonic extensions: ${it.message}")
        }
    }

    companion object {
        private const val TAG = "Subsonic"
        const val EXT_SONG_LYRICS = "songLyrics"
        const val EXT_TOP_SONGS_BY_ID = "topSongsByArtistId"
    }
}
