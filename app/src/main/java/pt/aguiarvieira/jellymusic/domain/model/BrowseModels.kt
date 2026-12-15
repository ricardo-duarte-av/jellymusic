package pt.aguiarvieira.jellymusic.domain.model

data class Album(
    val id: String,
    val name: String,
    val artist: String?,
    val year: Int?,
    val artworkUrl: String?,
    val isFavorite: Boolean = false,
    /** The user's 1–5 star rating, null when unrated (servers with ratings only). */
    val userRating: Int? = null,
    /** Id of the artist named in [artist], for linking to their page; null when unknown. */
    val artistId: String? = null,
)

data class Artist(
    val id: String,
    val name: String,
    val artworkUrl: String?,
    val isFavorite: Boolean = false,
)

data class Playlist(
    val id: String,
    val name: String,
    val trackCount: Int?,
    val artworkUrl: String?,
    val isFavorite: Boolean = false,
    /** Whether other users on the server can see it; null when the server doesn't say. */
    val isPublic: Boolean? = null,
    /** Who made it; null when the server doesn't say. */
    val owner: String? = null,
    /** Whether the signed-in user may rename, delete or change its songs (false for others' public ones). */
    val canEdit: Boolean = true,
    /** When it was last edited, as the server reports it; null when unknown. Keys the cover mosaic cache. */
    val changedAt: String? = null,
)

data class Track(
    val id: String,
    val name: String,
    val artist: String?,
    val album: String?,
    val albumId: String?,
    val artistId: String?,
    val discNumber: Int?,
    val trackNumber: Int?,
    val durationMs: Long?,
    val artworkUrl: String?,
    /**
     * Jellyfin's loudness-normalization gain in dB (from its server-side LUFS scan), applied at
     * playback by the ReplayGain audio processor. Negative attenuates loud masters, positive boosts
     * quiet tracks. Null when the server hasn't scanned the item.
     */
    val normalizationGainDb: Float? = null,
    /** Original audio-stream details, populated only when the query requested MediaSources. */
    val audioInfo: TrackAudioInfo? = null,
    /** Whether this item is in the user's favourites (needs a query with UserData on Jellyfin). */
    val isFavorite: Boolean = false,
    /** The user's 1–5 star rating, null when unrated (servers with ratings only). */
    val userRating: Int? = null,
    /**
     * The album's artist (vs. [artist], the track's own), so an album page can name and link the
     * album artist rather than whoever sings track 1. Null when the server didn't say (e.g. offline).
     */
    val albumArtist: String? = null,
    val albumArtistId: String? = null,
)

/** Combined results of a library search, grouped by content type. */
data class SearchResults(
    val tracks: List<Track> = emptyList(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
) {
    val isEmpty: Boolean
        get() = tracks.isEmpty() && albums.isEmpty() && artists.isEmpty() && playlists.isEmpty()
}
