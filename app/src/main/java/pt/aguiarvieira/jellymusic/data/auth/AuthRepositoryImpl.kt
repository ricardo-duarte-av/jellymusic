package pt.aguiarvieira.jellymusic.data.auth

import pt.aguiarvieira.jellymusic.core.util.Logx
import pt.aguiarvieira.jellymusic.data.jellyfin.JellyfinClientProvider
import pt.aguiarvieira.jellymusic.data.session.SessionManager
import pt.aguiarvieira.jellymusic.data.subsonic.SubsonicAuth
import pt.aguiarvieira.jellymusic.domain.model.ServerType
import pt.aguiarvieira.jellymusic.domain.model.QuickConnectSession
import pt.aguiarvieira.jellymusic.domain.model.Server
import pt.aguiarvieira.jellymusic.domain.model.UserSession
import pt.aguiarvieira.jellymusic.domain.repository.AuthRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.jellyfin.sdk.api.operations.QuickConnectApi
import org.jellyfin.sdk.api.operations.SystemApi
import org.jellyfin.sdk.api.operations.UserApi
import org.jellyfin.sdk.model.api.AuthenticateUserByName
import org.jellyfin.sdk.model.api.QuickConnectDto
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepositoryImpl @Inject constructor(
    private val clientProvider: JellyfinClientProvider,
    private val sessionManager: SessionManager,
    private val subsonicAuth: SubsonicAuth,
) : AuthRepository {

    override val session: StateFlow<UserSession?> = sessionManager.session

    override suspend fun restoreSession() {
        withContext(Dispatchers.IO) { sessionManager.restore() }
    }

    override suspend fun discoverServers(): List<Server> = withContext(Dispatchers.IO) {
        runCatching {
            clientProvider.discovery.discoverLocalServers().toList().map {
                Server(id = it.id, name = it.name, address = it.address)
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Works out what's at [input]: probes for Jellyfin and Subsonic at the same time and returns the
     * first that answers. Neither answers the other's probe, so the first success is definitive.
     */
    override suspend fun connect(input: String): Result<Server> = withContext(Dispatchers.IO) {
        coroutineScope {
            val subsonic = async {
                withTimeoutOrNull(CONNECT_TIMEOUT_MS) { subsonicAuth.probe(input) }
                    ?: Result.failure(IllegalStateException("timed out"))
            }
            val jellyfin = async { connectJellyfin(input) }
            val first = select {
                subsonic.onAwait { it }
                jellyfin.onAwait { it }
            }
            if (first.isSuccess) {
                subsonic.cancel()
                jellyfin.cancel()
                return@coroutineScope first
            }
            val sub = subsonic.await()
            val jf = jellyfin.await()
            when {
                sub.isSuccess -> sub
                jf.isSuccess -> jf
                else -> Result.failure(
                    IllegalStateException(
                        jf.exceptionOrNull()?.message
                            ?.replace("a Jellyfin server", "a Jellyfin or Subsonic server")
                            ?: "Couldn't reach a server at \"$input\"",
                    ),
                )
            }
        }.onSuccess { Logx.d(TAG, "connect: ${it.type} server at ${it.address}") }
    }

    private suspend fun connectJellyfin(input: String): Result<Server> {
        val candidates = runCatching { clientProvider.discovery.getAddressCandidates(input) }
            .getOrElse {
                Logx.w(TAG, "getAddressCandidates failed for \"$input\"", it)
                listOf(input)
            }
        Logx.d(TAG, "connect(\"$input\") candidates=$candidates")

        var lastError: Throwable? = null
        for (candidate in candidates) {
            val result = runCatching {
                // Bound each attempt so an unreachable/stalled host fails fast and visibly
                // instead of leaving the UI spinning forever.
                withTimeout(CONNECT_TIMEOUT_MS) {
                    val api = clientProvider.unauthenticatedApi(candidate)
                    val info = SystemApi(api).getPublicSystemInfo().content
                    Server(
                        id = info.id,
                        name = info.serverName ?: candidate,
                        address = candidate,
                    )
                }
            }
            result
                .onSuccess { Logx.d(TAG, "connect ok via $candidate -> ${it.name}") }
                .onFailure {
                    lastError = it
                    Logx.w(TAG, "connect attempt failed for $candidate: ${it.message}", it)
                }
            if (result.isSuccess) return result
        }
        // Surface the real reason (SSL / DNS / engine / timeout) instead of a generic message.
        val reason = lastError?.let { "${it::class.simpleName}: ${it.message}" } ?: "unknown error"
        return Result.failure(IllegalStateException("Couldn't reach a Jellyfin server at \"$input\" ($reason)"))
    }

    override suspend fun loginWithPassword(
        server: Server,
        username: String,
        password: String,
    ): Result<UserSession> = withContext(Dispatchers.IO) {
        runCatching {
            if (server.type == ServerType.SUBSONIC) {
                return@runCatching subsonicAuth.login(server, username, password).also { activateAndPersist(it) }
            }
            val api = clientProvider.unauthenticatedApi(server.address)
            val auth = UserApi(api)
                .authenticateUserByName(AuthenticateUserByName(username = username, pw = password))
                .content
            auth.toSession(server).also { activateAndPersist(it) }
        }
    }

    override suspend fun initiateQuickConnect(server: Server): Result<QuickConnectSession> =
        withContext(Dispatchers.IO) {
            runCatching {
                val api = clientProvider.unauthenticatedApi(server.address)
                val state = QuickConnectApi(api).initiateQuickConnect().content
                QuickConnectSession(code = state.code, secret = state.secret)
            }
        }

    override suspend fun pollQuickConnect(
        server: Server,
        secret: String,
    ): Result<UserSession?> = withContext(Dispatchers.IO) {
        runCatching {
            val api = clientProvider.unauthenticatedApi(server.address)
            val state = QuickConnectApi(api).getQuickConnectState(secret).content
            if (!state.authenticated) {
                null
            } else {
                val auth = UserApi(api)
                    .authenticateWithQuickConnect(QuickConnectDto(secret = secret))
                    .content
                auth.toSession(server).also { activateAndPersist(it) }
            }
        }
    }

    override fun logout() {
        sessionManager.signOut()
    }

    private suspend fun activateAndPersist(session: UserSession) {
        sessionManager.signIn(session)
    }

    private fun org.jellyfin.sdk.model.api.AuthenticationResult.toSession(server: Server): UserSession {
        val user = user ?: error("Authentication returned no user")
        return UserSession(
            serverUrl = server.address,
            serverName = server.name,
            userId = user.id.toString(),
            userName = user.name ?: "",
            accessToken = accessToken ?: error("Authentication returned no access token"),
        )
    }

    private companion object {
        const val TAG = "JellyMusicAuth"
        const val CONNECT_TIMEOUT_MS = 15_000L
    }
}
