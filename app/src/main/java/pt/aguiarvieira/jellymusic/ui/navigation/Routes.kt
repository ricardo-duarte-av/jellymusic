package pt.aguiarvieira.jellymusic.ui.navigation

import kotlinx.serialization.Serializable

/** Type-safe navigation destinations. */
object Routes {

    @Serializable
    object ConnectServer

    @Serializable
    data class Login(
        val serverId: String?,
        val serverName: String,
        val serverAddress: String,
        /** [pt.aguiarvieira.jellymusic.domain.model.ServerType] name. */
        val serverType: String = "JELLYFIN",
        val serverFlavor: String? = null,
    )

    /** The browse shell (Albums / Artists / Playlists) — the app's main surface. */
    @Serializable
    object Home

    @Serializable
    data class AlbumDetail(
        val albumId: String,
        val albumName: String,
        // Carried so the detail hero can render (and land the shared-element transition) before the
        // album's tracks — which is where the artwork URL otherwise comes from — have loaded.
        val artworkUrl: String? = null,
    )

    @Serializable
    data class ArtistDetail(
        val artistId: String,
        val artistName: String,
        // Like AlbumDetail's: the tapped card's image, so the artist screen's avatar can land the
        // shared-element transition from the first frame. Null when not opened from a card.
        val artworkUrl: String? = null,
    )

    @Serializable
    data class PlaylistDetail(
        val playlistId: String,
        val playlistName: String,
        // The playlist's server image, when it has one (the card shows it; so should the hero).
        val artworkUrl: String? = null,
    )

    /** Create, rename and delete playlists (servers that can edit them). */
    @Serializable
    object ManagePlaylists

    /** A server folder (Subsonic folder browsing). */
    @Serializable
    data class FolderDetail(val folderId: String, val folderName: String)

    /** Full-screen now-playing. */
    @Serializable
    object Player

    /** Search across songs / albums / artists / playlists. */
    @Serializable
    object Search

    @Serializable
    object Settings

    /** Offline downloads manager. */
    @Serializable
    object Downloads

    /** Per-version list of changes (hand-maintained). */
    @Serializable
    object Changelog

    /** App info: version, source links. */
    @Serializable
    object About
}
