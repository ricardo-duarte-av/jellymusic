package pt.aguiarvieira.jellymusic.data.listenbrainz

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** The connected ListenBrainz account. [tokenRejected] is set when the server stops accepting it. */
data class ListenBrainzConnection(
    val userName: String,
    val token: String,
    val tokenRejected: Boolean = false,
)

/**
 * Persists the ListenBrainz token in its own [EncryptedSharedPreferences] file. Kept apart from the
 * Jellyfin [pt.aguiarvieira.jellymusic.data.auth.CredentialStore] so signing out of the server
 * doesn't drop the ListenBrainz link (or the other way round).
 */
// See CredentialStore for why the deprecated androidx.security.crypto is still used.
@Suppress("DEPRECATION")
@Singleton
class ListenBrainzAccount @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            FILE_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    private val _connection = MutableStateFlow<ListenBrainzConnection?>(null)
    private var loaded = false

    /** The current connection, or null when not connected. Call [load] first (off the main thread). */
    val connection: StateFlow<ListenBrainzConnection?> = _connection.asStateFlow()

    /** Reads the stored connection once; later calls return the in-memory value. Does disk I/O. */
    @Synchronized
    fun load(): ListenBrainzConnection? {
        if (!loaded) {
            val token = prefs.getString(KEY_TOKEN, null)
            val user = prefs.getString(KEY_USER_NAME, null)
            _connection.value = if (token != null && user != null) {
                ListenBrainzConnection(user, token, prefs.getBoolean(KEY_REJECTED, false))
            } else {
                null
            }
            loaded = true
        }
        return _connection.value
    }

    @Synchronized
    fun save(userName: String, token: String) {
        prefs.edit()
            .putString(KEY_TOKEN, token)
            .putString(KEY_USER_NAME, userName)
            .putBoolean(KEY_REJECTED, false)
            .apply()
        _connection.value = ListenBrainzConnection(userName, token)
        loaded = true
    }

    @Synchronized
    fun markTokenRejected() {
        val current = load() ?: return
        prefs.edit().putBoolean(KEY_REJECTED, true).apply()
        _connection.value = current.copy(tokenRejected = true)
    }

    @Synchronized
    fun clear() {
        prefs.edit().clear().apply()
        _connection.value = null
        loaded = true
    }

    private companion object {
        const val FILE_NAME = "jellymusic_listenbrainz"
        const val KEY_TOKEN = "token"
        const val KEY_USER_NAME = "user_name"
        const val KEY_REJECTED = "token_rejected"
    }
}
