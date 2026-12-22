package pt.aguiarvieira.jellymusic.data.subsonic

import kotlinx.serialization.Serializable

// Subsonic / OpenSubsonic JSON models (https://opensubsonic.netlify.app/docs/responses/). Only the
// fields JellyMusic reads; everything is optional because servers differ in what they send.
// Kept from R8 by the generic @Serializable rules plus an explicit keep in proguard-rules.pro.

@Serializable
data class SubsonicErrorDto(val code: Int = 0, val message: String? = null)

@Serializable
data class ArtistRefDto(val id: String? = null, val name: String? = null)

/** OpenSubsonic genres and record labels: objects holding just a name. */
@Serializable
data class NamedDto(val name: String? = null)

@Serializable
data class ReplayGainDto(
    val trackGain: Float? = null,
    val albumGain: Float? = null,
    val trackPeak: Float? = null,
    val albumPeak: Float? = null,
    val baseGain: Float? = null,
    val fallbackGain: Float? = null,
)

/** A song — or, in folder listings, a directory (`isDir`). Subsonic's `Child`. */
@Serializable
data class SongDto(
    val id: String,
    val title: String? = null,
    val album: String? = null,
    val albumId: String? = null,
    val artist: String? = null,
    val artistId: String? = null,
    val artists: List<ArtistRefDto> = emptyList(),
    val albumArtists: List<ArtistRefDto> = emptyList(),
    val displayArtist: String? = null,
    val track: Int? = null,
    val discNumber: Int? = null,
    val year: Int? = null,
    /** Seconds. */
    val duration: Int? = null,
    val coverArt: String? = null,
    val suffix: String? = null,
    val contentType: String? = null,
    val bitRate: Int? = null,
    val samplingRate: Int? = null,
    val bitDepth: Int? = null,
    val channelCount: Int? = null,
    val starred: String? = null,
    val userRating: Int? = null,
    val replayGain: ReplayGainDto? = null,
    val isDir: Boolean = false,
    val parent: String? = null,
    val path: String? = null,
    /** Bytes. */
    val size: Long? = null,
    val genre: String? = null,
    val genres: List<NamedDto> = emptyList(),
    val displayComposer: String? = null,
    val playCount: Long? = null,
    /** ISO times: last played, and added to the server. */
    val played: String? = null,
    val created: String? = null,
)

@Serializable
data class AlbumDto(
    val id: String,
    val name: String? = null,
    val title: String? = null,
    val artist: String? = null,
    val artistId: String? = null,
    val displayArtist: String? = null,
    val coverArt: String? = null,
    val songCount: Int? = null,
    val year: Int? = null,
    val starred: String? = null,
    val userRating: Int? = null,
    val genre: String? = null,
    val genres: List<NamedDto> = emptyList(),
    val recordLabels: List<NamedDto> = emptyList(),
    val playCount: Long? = null,
    val played: String? = null,
    val created: String? = null,
    val song: List<SongDto> = emptyList(),
)

@Serializable
data class ArtistDto(
    val id: String,
    val name: String = "",
    val coverArt: String? = null,
    val artistImageUrl: String? = null,
    val albumCount: Int? = null,
    val starred: String? = null,
    val userRating: Int? = null,
    val album: List<AlbumDto> = emptyList(),
)

@Serializable
data class IndexDto(val name: String? = null, val artist: List<ArtistDto> = emptyList())

/** `artists` (ID3) and `indexes` (folders) share this shape; `child` holds loose root files. */
@Serializable
data class IndexesDto(val index: List<IndexDto> = emptyList(), val child: List<SongDto> = emptyList())

@Serializable
data class AlbumListDto(val album: List<AlbumDto> = emptyList())

@Serializable
data class SongListDto(val song: List<SongDto> = emptyList())

@Serializable
data class PlaylistDto(
    val id: String,
    val name: String = "",
    val songCount: Int? = null,
    val coverArt: String? = null,
    val entry: List<SongDto> = emptyList(),
    val public: Boolean? = null,
    val owner: String? = null,
    /** ISO time of the last edit (Gonic bumps it on every change). */
    val changed: String? = null,
    val created: String? = null,
    val comment: String? = null,
)

@Serializable
data class PlaylistsDto(val playlist: List<PlaylistDto> = emptyList())

@Serializable
data class StarredDto(
    val artist: List<ArtistDto> = emptyList(),
    val album: List<AlbumDto> = emptyList(),
    val song: List<SongDto> = emptyList(),
)

@Serializable
data class SearchResultDto(
    val artist: List<ArtistDto> = emptyList(),
    val album: List<AlbumDto> = emptyList(),
    val song: List<SongDto> = emptyList(),
)

@Serializable
data class MusicFolderDto(val id: String, val name: String? = null)

@Serializable
data class MusicFoldersDto(val musicFolder: List<MusicFolderDto> = emptyList())

@Serializable
data class DirectoryDto(
    val id: String,
    val name: String = "",
    val parent: String? = null,
    val child: List<SongDto> = emptyList(),
)

@Serializable
data class ArtistInfoDto(
    val biography: String? = null,
    val similarArtist: List<ArtistDto> = emptyList(),
)

@Serializable
data class LyricLineDto(val start: Long? = null, val value: String = "")

@Serializable
data class StructuredLyricsDto(
    val lang: String? = null,
    val synced: Boolean = false,
    /** Milliseconds to add to every line's start. */
    val offset: Long? = null,
    val line: List<LyricLineDto> = emptyList(),
)

@Serializable
data class LyricsListDto(val structuredLyrics: List<StructuredLyricsDto> = emptyList())

/** Legacy `getLyrics` (by artist + title): plain text. */
@Serializable
data class LegacyLyricsDto(val value: String? = null)

@Serializable
data class PlayQueueDto(
    val current: String? = null,
    /** Milliseconds into [current]. */
    val position: Long? = null,
    val changed: String? = null,
    val changedBy: String? = null,
    val entry: List<SongDto> = emptyList(),
)

@Serializable
data class ExtensionDto(val name: String, val versions: List<Int> = emptyList())
