package pt.aguiarvieira.jellymusic.data.session

import dagger.Lazy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import pt.aguiarvieira.jellymusic.core.util.Logx
import pt.aguiarvieira.jellymusic.data.auth.CredentialStore
import pt.aguiarvieira.jellymusic.data.settings.QueueStore
import pt.aguiarvieira.jellymusic.data.settings.SettingsStore
import pt.aguiarvieira.jellymusic.domain.model.ServerType
import pt.aguiarvieira.jellymusic.domain.model.UserSession
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The single source of truth for the signed-in account, whichever kind of server it's on. Backends
 * (Jellyfin SDK client, Subsonic client) derive their authenticated clients from [session]; the app
 * reacts to it becoming null by returning to onboarding.
 */
@Singleton
class SessionManager @Inject constructor(
    private val credentialStore: CredentialStore,
    private val queueStore: QueueStore,
    private val settingsStore: SettingsStore,
    private val wiper: Lazy<ServerDataWiper>,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _session = MutableStateFlow<UserSession?>(null)
    val session: StateFlow<UserSession?> = _session.asStateFlow()

    val type: ServerType? get() = _session.value?.type

    /** Restores the persisted session, if any (no server-switch check: it's the same account). */
    suspend fun restore() {
        if (_session.value != null) return
        val saved = credentialStore.load() ?: return
        // Installs from before server-switch tracking: adopt the restored account as "the last one".
        if (settingsStore.lastServerKey() == null) settingsStore.setLastServerKey(saved.identityKey)
        _session.value = saved
    }

    /**
     * Activates a freshly authenticated [session] and persists it. Signing in to a *different*
     * account/server first wipes everything cached from the previous one — item ids from two servers
     * would otherwise collide in the caches, downloads and queue.
     */
    suspend fun signIn(session: UserSession) {
        val last = settingsStore.lastServerKey()
        if (last != null && last != session.identityKey) {
            Logx.d(TAG, "Server switch ($last -> ${session.identityKey}); wiping server-scoped data")
            wiper.get().wipe()
        }
        settingsStore.setLastServerKey(session.identityKey)
        credentialStore.save(session)
        _session.value = session
    }

    /** Signs out locally. Cached data is kept in case the same account signs back in. */
    fun signOut() {
        credentialStore.clear()
        clear()
    }

    /** The server rejected our credentials: drop the session *and* the persisted credentials. */
    fun invalidate() {
        Logx.w(TAG, "Session rejected by the server; signing out")
        credentialStore.clear()
        clear()
    }

    private fun clear() {
        _session.value = null
        // A queue belongs to the signed-in session; drop the persisted copy on sign-out/expiry.
        scope.launch { queueStore.clear() }
    }

    private companion object {
        const val TAG = "JellyMusicSession"
    }
}
