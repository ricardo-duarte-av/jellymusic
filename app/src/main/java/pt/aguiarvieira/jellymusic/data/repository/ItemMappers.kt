package pt.aguiarvieira.jellymusic.data.repository

import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.MediaStreamType
import pt.aguiarvieira.jellymusic.domain.model.ItemDetails
import pt.aguiarvieira.jellymusic.domain.model.TrackFile
import pt.aguiarvieira.jellymusic.data.jellyfin.StreamUrlBuilder
import pt.aguiarvieira.jellymusic.domain.model.Album
import pt.aguiarvieira.jellymusic.domain.model.AlbumSort
import pt.aguiarvieira.jellymusic.domain.model.Artist
import pt.aguiarvieira.jellymusic.domain.model.Playlist
import pt.aguiarvieira.jellymusic.domain.model.Track
import pt.aguiarvieira.jellymusic.domain.model.TrackAudioInfo
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** The info-sheet fields read off the item itself; albums and playlists add their files' totals. */
internal fun BaseItemDto.toDetails() = ItemDetails(
    year = productionYear,
    genres = genres.orEmpty(),
    labels = studios.orEmpty().mapNotNull { it.name },
    playCount = userData?.playCount?.toLong(),
    lastPlayed = userData?.lastPlayedDate?.toInstantOrNull(),
    added = dateCreated?.toInstantOrNull(),
)

internal fun BaseItemDto.toTrackFile(urlBuilder: StreamUrlBuilder): TrackFile {
    val source = mediaSources?.firstOrNull()
    return TrackFile(toTrack(urlBuilder), source?.size, source?.path)
}

/**
 * The SDK hands out server times already converted to the device's zone. Null for .NET's "no date"
 * (0001-01-01, or the last day of year 0 west of UTC), which Jellyfin sends for some playlists.
 */
internal fun LocalDateTime.toInstantOrNull(): Instant? =
    takeIf { it.year > 1 }?.atZone(ZoneId.systemDefault())?.toInstant()

private const val TICKS_PER_MS = 10_000L

/** This item's own primary-image tag, so the artwork URL changes when the cover is re-tagged. */
private val BaseItemDto.primaryImageTag: String?
    get() = imageTags?.get(ImageType.PRIMARY)

/**
 * Id of the artist an album is shown under: the album artist when there is one, else the first
 * track artist — matching the `albumArtist ?: artists.first()` name used alongside it.
 */
internal val BaseItemDto.displayAlbumArtistId: String?
    get() = (if (albumArtist != null) albumArtists?.firstOrNull() else artistItems?.firstOrNull())
        ?.id?.toString()

/** Shared Jellyfin DTO → domain mappers, used by both the repository and the album PagingSource. */
internal fun BaseItemDto.toAlbum(urlBuilder: StreamUrlBuilder) = Album(
    id = id.toString(),
    name = name.orEmpty(),
    artist = albumArtist ?: artists?.firstOrNull(),
    year = productionYear,
    artworkUrl = urlBuilder.imageUrl(id.toString(), tag = primaryImageTag),
    isFavorite = userData?.isFavorite == true,
    artistId = displayAlbumArtistId,
)

internal fun BaseItemDto.toArtist(urlBuilder: StreamUrlBuilder) = Artist(
    id = id.toString(),
    name = name.orEmpty(),
    artworkUrl = urlBuilder.imageUrl(id.toString(), tag = primaryImageTag),
    isFavorite = userData?.isFavorite == true,
)

internal fun BaseItemDto.toPlaylist(urlBuilder: StreamUrlBuilder) = Playlist(
    id = id.toString(),
    name = name.orEmpty(),
    trackCount = childCount,
    // Only when the playlist has an image of its own: an untagged URL just 404s, while null lets the
    // app (and Android Auto) fall back to a mosaic of the playlist's album covers.
    artworkUrl = primaryImageTag?.let { urlBuilder.imageUrl(id.toString(), tag = it) },
    isFavorite = userData?.isFavorite == true,
)

internal fun BaseItemDto.toTrack(urlBuilder: StreamUrlBuilder) = Track(
    id = id.toString(),
    name = name.orEmpty(),
    artist = artists?.firstOrNull() ?: albumArtist,
    album = album,
    albumId = albumId?.toString(),
    // Prefer the track's own artist link; fall back to the album artist. Used to navigate from the
    // now-playing screen to the artist detail screen.
    artistId = (artistItems?.firstOrNull() ?: albumArtists?.firstOrNull())?.id?.toString(),
    albumArtist = albumArtist,
    albumArtistId = albumArtists?.firstOrNull()?.id?.toString(),
    // Jellyfin exposes the disc number as parentIndexNumber for audio tracks.
    discNumber = parentIndexNumber,
    trackNumber = indexNumber,
    durationMs = runTimeTicks?.let { it / TICKS_PER_MS },
    // Track artwork is the album's cover: use the album id + its primary-image tag so the URL
    // changes when the album cover is re-tagged. Fall back to the track's own image if album-less.
    artworkUrl = albumId?.let { urlBuilder.imageUrl(it.toString(), tag = albumPrimaryImageTag) }
        ?: urlBuilder.imageUrl(id.toString(), tag = primaryImageTag),
    normalizationGainDb = normalizationGain,
    isFavorite = userData?.isFavorite == true,
    // Populated only when the query requested MediaSources (e.g. album/playlist/search track lists).
    audioInfo = mediaSources?.firstOrNull()?.mediaStreams
        ?.firstOrNull { it.type == MediaStreamType.AUDIO }
        ?.let {
            TrackAudioInfo(
                codec = it.codec,
                sampleRateHz = it.sampleRate,
                bitDepth = it.bitDepth,
                bitrateKbps = it.bitRate?.let { bps -> bps / 1000 },
                channels = it.channels,
            )
        },
)

internal fun AlbumSort.toItemSortBy(): ItemSortBy = when (this) {
    AlbumSort.ALBUM_ARTIST -> ItemSortBy.ALBUM_ARTIST
    AlbumSort.ID -> ItemSortBy.DEFAULT
    AlbumSort.COMMUNITY_RATING -> ItemSortBy.COMMUNITY_RATING
    AlbumSort.CRITIC_RATING -> ItemSortBy.CRITIC_RATING
    AlbumSort.NAME -> ItemSortBy.SORT_NAME
    AlbumSort.PLAY_COUNT -> ItemSortBy.PLAY_COUNT
    AlbumSort.RANDOM -> ItemSortBy.RANDOM
    AlbumSort.DATE_ADDED -> ItemSortBy.DATE_CREATED
    AlbumSort.DATE_RELEASED -> ItemSortBy.PREMIERE_DATE
}
