package pt.aguiarvieira.jellymusic.data.subsonic

import pt.aguiarvieira.jellymusic.domain.model.Album
import pt.aguiarvieira.jellymusic.domain.model.Artist
import pt.aguiarvieira.jellymusic.domain.model.Folder
import pt.aguiarvieira.jellymusic.domain.model.ItemDetails
import pt.aguiarvieira.jellymusic.domain.model.LyricLine
import pt.aguiarvieira.jellymusic.domain.model.Lyrics
import pt.aguiarvieira.jellymusic.domain.model.Playlist
import pt.aguiarvieira.jellymusic.domain.model.Track
import pt.aguiarvieira.jellymusic.domain.model.TrackAudioInfo
import pt.aguiarvieira.jellymusic.domain.model.TrackFile
import pt.aguiarvieira.jellymusic.domain.model.commonFolder
import pt.aguiarvieira.jellymusic.domain.model.withFiles
import java.time.Instant
import java.time.OffsetDateTime

private const val MS_PER_SECOND = 1000L

/** Subsonic DTO → domain mappers. [art] turns a `coverArt` id into an authenticated URL. */
internal class SubsonicMapper(
    /** The signed-in user's name, to tell their own playlists from others' public ones. */
    private val currentUser: () -> String? = { null },
    private val art: (String?) -> String?,
) {

    fun track(song: SongDto) = Track(
        id = song.id,
        name = song.title.orEmpty(),
        artist = song.displayArtist?.takeIf { it.isNotBlank() }
            ?: song.artist
            ?: song.artists.firstOrNull()?.name,
        album = song.album,
        albumId = song.albumId,
        artistId = song.artistId
            ?: song.artists.firstOrNull()?.id
            ?: song.albumArtists.firstOrNull()?.id,
        albumArtist = song.albumArtists.firstOrNull()?.name,
        albumArtistId = song.albumArtists.firstOrNull()?.id,
        discNumber = song.discNumber,
        trackNumber = song.track,
        durationMs = song.duration?.let { it * MS_PER_SECOND },
        // coverArt ids are opaque per the spec, so use the song's own even if it's the album's cover.
        artworkUrl = art(song.coverArt),
        normalizationGainDb = song.replayGain?.trackGain,
        audioInfo = audioInfo(song),
        isFavorite = song.starred != null,
        userRating = song.userRating?.takeIf { it > 0 },
    )

    fun audioInfo(song: SongDto): TrackAudioInfo? {
        if (song.suffix == null && song.bitRate == null && song.samplingRate == null) return null
        return TrackAudioInfo(
            codec = song.suffix,
            sampleRateHz = song.samplingRate?.takeIf { it > 0 },
            bitDepth = song.bitDepth?.takeIf { it > 0 },
            bitrateKbps = song.bitRate?.takeIf { it > 0 },
            channels = song.channelCount?.takeIf { it > 0 },
        )
    }

    fun album(dto: AlbumDto) = Album(
        id = dto.id,
        name = dto.name ?: dto.title.orEmpty(),
        artist = dto.displayArtist?.takeIf { it.isNotBlank() } ?: dto.artist,
        year = dto.year?.takeIf { it > 0 },
        artworkUrl = art(dto.coverArt),
        isFavorite = dto.starred != null,
        userRating = dto.userRating?.takeIf { it > 0 },
        artistId = dto.artistId,
    )

    fun artist(dto: ArtistDto) = Artist(
        id = dto.id,
        name = dto.name,
        artworkUrl = dto.coverArt?.let(art) ?: dto.artistImageUrl?.takeIf { it.isNotBlank() },
        isFavorite = dto.starred != null,
    )

    fun playlist(dto: PlaylistDto) = Playlist(
        id = dto.id,
        name = dto.name,
        trackCount = dto.songCount,
        artworkUrl = art(dto.coverArt),
        isFavorite = false,
        isPublic = dto.public,
        owner = dto.owner,
        canEdit = isOwnedByCurrentUser(dto.owner),
        changedAt = dto.changed,
    )

    /** No owner reported (older servers), or no known user: assume it's editable and let the server say no. */
    private fun isOwnedByCurrentUser(owner: String?): Boolean {
        val me = currentUser()
        return owner == null || me == null || owner.equals(me, ignoreCase = true)
    }

    fun details(song: SongDto) = ItemDetails.of(track(song)).copy(
        composer = song.displayComposer,
        year = song.year?.takeIf { it > 0 },
        genres = genreNames(song.genres, song.genre),
        sizeBytes = song.size,
        path = song.path,
        albumGainDb = song.replayGain?.albumGain,
        // Servers leave the count out for songs never played.
        playCount = song.playCount ?: 0,
        lastPlayed = song.played.toInstantOrNull(),
        added = song.created.toInstantOrNull(),
    )

    fun details(dto: AlbumDto): ItemDetails {
        val files = dto.song.map(::file)
        return ItemDetails(
            artist = album(dto).artist,
            year = dto.year?.takeIf { it > 0 },
            genres = genreNames(dto.genres, dto.genre),
            labels = dto.recordLabels.mapNotNull { it.name },
            discCount = dto.song.mapNotNull { it.discNumber }.distinct().size,
            path = commonFolder(files),
            albumGainDb = dto.song.firstNotNullOfOrNull { it.replayGain?.albumGain },
            playCount = dto.playCount ?: 0,
            lastPlayed = dto.played.toInstantOrNull(),
            added = dto.created.toInstantOrNull(),
        ).withFiles(files)
    }

    fun details(dto: PlaylistDto) = ItemDetails(
        owner = dto.owner,
        isPublic = dto.public,
        comment = dto.comment,
        added = dto.created.toInstantOrNull(),
        changed = dto.changed.toInstantOrNull(),
    ).withFiles(dto.entry.map(::file))

    private fun file(song: SongDto) = TrackFile(track(song), song.size, song.path)

    /** OpenSubsonic's genre list, or plain Subsonic's single genre. */
    private fun genreNames(genres: List<NamedDto>, genre: String?): List<String> =
        genres.mapNotNull { it.name }.ifEmpty { listOfNotNull(genre) }

    fun folder(dto: SongDto) = Folder(id = dto.id, name = dto.title.orEmpty(), artworkUrl = art(dto.coverArt))

    fun folder(dto: ArtistDto) = Folder(id = dto.id, name = dto.name, artworkUrl = art(dto.coverArt))
}

/** An ISO time with a zone, or null when missing or in some other shape. */
private fun String?.toInstantOrNull(): Instant? =
    this?.let { runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull() }

/**
 * Picks the best of a song's structured lyrics: synchronized when there are any, else the first
 * plain set. Applies the entry's offset. Null when there's nothing to show.
 */
internal fun List<StructuredLyricsDto>.toLyrics(): Lyrics? {
    val best = firstOrNull { it.synced && it.line.isNotEmpty() } ?: firstOrNull { it.line.isNotEmpty() } ?: return null
    val offset = best.offset ?: 0L
    val lines = best.line.map { line ->
        LyricLine(
            text = line.value.trim(),
            startMs = if (best.synced) line.start?.let { (it + offset).coerceAtLeast(0L) } else null,
        )
    }
    if (lines.all { it.text.isEmpty() }) return null
    return Lyrics(lines = lines, synced = best.synced && lines.all { it.startMs != null })
}

/** Legacy plain-text lyrics, one line per line. */
internal fun String.toPlainLyrics(): Lyrics? {
    val lines = lines().map { LyricLine(text = it.trim(), startMs = null) }
    return if (lines.all { it.text.isEmpty() }) null else Lyrics(lines = lines, synced = false)
}
