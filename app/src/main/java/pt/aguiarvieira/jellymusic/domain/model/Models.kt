package pt.aguiarvieira.jellymusic.domain.model

/** Which media-server API a [Server] / [UserSession] speaks. */
enum class ServerType(val label: String) {
    JELLYFIN("Jellyfin"),

    /** Subsonic / OpenSubsonic (Navidrome, Gonic, Airsonic, …). */
    SUBSONIC("Subsonic"),
}

/** A media server, either discovered on the LAN or entered/validated manually. */
data class Server(
    val id: String?,
    val name: String,
    val address: String,
    val type: ServerType = ServerType.JELLYFIN,
    /** Server implementation as it reports itself (e.g. "gonic", "navidrome"); Subsonic only. */
    val flavor: String? = null,
)

/**
 * An authenticated user session against a specific server.
 *
 * For Jellyfin [accessToken] is the server-issued token. For Subsonic it is the salted token
 * `md5(password + authSalt)`; when [authSalt] is null the server refused token auth and
 * [accessToken] holds the hex-encoded password instead (sent as `p=enc:…`).
 */
data class UserSession(
    val serverUrl: String,
    val serverName: String,
    val userId: String,
    val userName: String,
    val accessToken: String,
    val type: ServerType = ServerType.JELLYFIN,
    val authSalt: String? = null,
    /** See [Server.flavor]. */
    val flavor: String? = null,
) {
    /** Identifies "the same account on the same server", to detect a server switch. */
    val identityKey: String get() = "${type.name}|${serverUrl.trimEnd('/')}|$userId"
}

/** In-progress Quick Connect handshake: the [code] is shown to the user, [secret] is polled. */
data class QuickConnectSession(
    val code: String,
    val secret: String,
)

/** A browsable music library (Jellyfin "view" of collectionType == music). */
data class MusicLibrary(
    val id: String,
    val name: String,
) {
    companion object {
        /** Sentinel representing "browse everything across all music libraries". */
        const val ALL_ID = "__all__"

        fun all(): MusicLibrary = MusicLibrary(ALL_ID, "All music")
    }
}
