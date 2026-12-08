package pt.aguiarvieira.jellymusic.data.jellyfin

import org.jellyfin.sdk.Jellyfin
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.discovery.DiscoveryService
import pt.aguiarvieira.jellymusic.data.session.SessionManager
import pt.aguiarvieira.jellymusic.domain.model.ServerType
import pt.aguiarvieira.jellymusic.domain.model.UserSession
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Holds the Jellyfin SDK instance and derives the authenticated [ApiClient] from the active
 * [SessionManager] session (when it's a Jellyfin one).
 */
@Singleton
class JellyfinClientProvider @Inject constructor(
    private val jellyfin: Jellyfin,
    private val sessionManager: SessionManager,
) {
    private class Cached(val session: UserSession, val api: ApiClient)

    @Volatile
    private var cached: Cached? = null

    /** The active Jellyfin session, or null when signed out or signed in to another server type. */
    val session: UserSession?
        get() = sessionManager.session.value?.takeIf { it.type == ServerType.JELLYFIN }

    /** The authenticated API client, or null when there's no Jellyfin session. */
    val api: ApiClient?
        get() {
            val current = session ?: return null
            cached?.takeIf { it.session == current }?.let { return it.api }
            val api = jellyfin.createApi(baseUrl = current.serverUrl, accessToken = current.accessToken)
            cached = Cached(current, api)
            return api
        }

    val discovery: DiscoveryService get() = jellyfin.discovery

    /** An unauthenticated client for a given base URL (used during the connect/login flow). */
    fun unauthenticatedApi(baseUrl: String): ApiClient =
        jellyfin.createApi(baseUrl = baseUrl)

    /** The server rejected our access token (401). */
    fun invalidateSession() = sessionManager.invalidate()
}
