package pt.aguiarvieira.jellymusic.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.PlaylistRemove
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.filled.Save
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pt.aguiarvieira.jellymusic.domain.model.Track
import pt.aguiarvieira.jellymusic.domain.model.TrackDownloadStatus
import pt.aguiarvieira.jellymusic.domain.playlist.PlaylistAddTarget
import pt.aguiarvieira.jellymusic.ui.feature.info.ItemInfoMenuItem
import pt.aguiarvieira.jellymusic.ui.feature.info.LocalItemInfo
import pt.aguiarvieira.jellymusic.ui.feature.playlists.LocalAddToPlaylist
import pt.aguiarvieira.jellymusic.domain.model.InfoTarget
import pt.aguiarvieira.jellymusic.domain.model.ItemKind
import pt.aguiarvieira.jellymusic.ui.feature.downloads.TrackDownloadBar
import pt.aguiarvieira.jellymusic.ui.feature.downloads.TrackDownloadIndicator

/** Artist / metadata lines are muted against whichever container the row is wearing. */
private const val SECONDARY_TEXT_ALPHA = 0.75f

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrackRow(
    track: Track,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showArtwork: Boolean = false,
    /** Render the whole row inside a raised M3 card instead of flat on the list background. */
    asCard: Boolean = false,
    /**
     * Overrides the card's container (and, with [contentColor], its text/icon colours). Playlists
     * pass the colour derived from *this track's* own cover, so each card carries its own art's
     * hue instead of the whole list sharing the playlist cover's one. Null keeps the ambient
     * scheme's card colours.
     */
    containerColor: Color? = null,
    contentColor: Color? = null,
    downloadStatus: TrackDownloadStatus? = null,
    onDownload: (() -> Unit)? = null,
    onRemoveLocal: (() -> Unit)? = null,
    onToggleFavorite: (() -> Unit)? = null,
    /** Long-press "Go to album"; shown only when set and the track knows its album. */
    onGoToAlbum: ((Track) -> Unit)? = null,
    /** Long-press "Go to artist"; shown only when set and the track knows its artist. */
    onGoToArtist: ((Track) -> Unit)? = null,
    /** Long-press "Remove from playlist"; set only on a playlist's own page. */
    onRemoveFromPlaylist: (() -> Unit)? = null,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val hasMenu = trackHasMenu(
        track, onToggleFavorite, onDownload, onRemoveLocal, onGoToAlbum, onGoToArtist,
        extraActions = LocalItemInfo.current != null || LocalAddToPlaylist.current != null || onRemoveFromPlaylist != null,
    )
    // The playing track, wherever it's listed, shows equaliser bars in its leading slot.
    val nowPlaying = LocalNowPlaying.current
    val playing = nowPlaying.trackId == track.id

    Box {
      // The card wraps the row's *entire* content — artwork, title, artist, the codec/sample-rate/
      // bitrate/ReplayGain line, duration and the download progress bar — so a track reads as one
      // raised object. Flat (no card) unless asked, which is what search results still use.
      CardOrNot(asCard, containerColor, contentColor) {
        ListItem(
            modifier = modifier.combinedClickable(
                onClick = onClick,
                onLongClick = if (hasMenu) ({ menuOpen = true }) else null,
            ),
            // Inside a card the ListItem must not paint its own surface over the card container.
            // ListItem takes its text colours from its own defaults rather than LocalContentColor,
            // so a tinted card has to hand them over explicitly or the labels stay onSurface.
            colors = when {
                contentColor != null -> ListItemDefaults.colors(
                    containerColor = Color.Transparent,
                    headlineColor = contentColor,
                    supportingColor = contentColor.copy(alpha = SECONDARY_TEXT_ALPHA),
                    trailingIconColor = contentColor,
                    leadingIconColor = contentColor,
                )
                asCard -> ListItemDefaults.colors(containerColor = Color.Transparent)
                else -> ListItemDefaults.colors()
            },
            supportingContent = trackSupporting(track, downloadStatus, contentColor),
            leadingContent = {
                if (showArtwork) {
                    Box(contentAlignment = Alignment.Center) {
                        ArtworkImage(
                            url = track.artworkUrl,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                        )
                        if (playing) {
                            // Dimmed cover with the bars on top, so they read on any artwork.
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .clip(MaterialTheme.shapes.medium)
                                    .background(Color.Black.copy(alpha = 0.45f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                NowPlayingBars(playing = nowPlaying.isPlaying, size = 20.dp, color = Color.White)
                            }
                        }
                    }
                } else {
                    Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) {
                        if (playing) {
                            NowPlayingBars(
                                playing = nowPlaying.isPlaying,
                                color = contentColor ?: MaterialTheme.colorScheme.primary,
                            )
                        } else {
                            Text(
                                text = track.trackNumber?.toString() ?: "•",
                                style = MaterialTheme.typography.bodyMedium,
                                color = contentColor?.copy(alpha = SECONDARY_TEXT_ALPHA)
                                    ?: MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            },
            trailingContent = {
                Column(horizontalAlignment = Alignment.End) {
                    TrackDownloadIndicator(downloadStatus)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FavoriteMarker(favorite = track.isFavorite, size = 16.dp)
                        track.durationMs?.let { ms ->
                            Text(
                                formatDuration(ms),
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                    }
                }
            },
        ) {
            Text(
                text = track.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                // Untinted rows (search, folders, downloads) also lift the playing title to primary.
                color = if (playing && contentColor == null) MaterialTheme.colorScheme.primary else Color.Unspecified,
            )
        }
        TrackDownloadBar(
            status = downloadStatus,
            modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 6.dp),
        )
      }

        TrackMenu(
            expanded = menuOpen,
            onDismiss = { menuOpen = false },
            track = track,
            downloadStatus = downloadStatus,
            onToggleFavorite = onToggleFavorite,
            onDownload = onDownload,
            onRemoveLocal = onRemoveLocal,
            onGoToAlbum = onGoToAlbum,
            onGoToArtist = onGoToArtist,
            onRemoveFromPlaylist = onRemoveFromPlaylist,
        )
    }
}

/** Whether [TrackMenu] would have any entry for this track. */
internal fun trackHasMenu(
    track: Track,
    onToggleFavorite: (() -> Unit)?,
    onDownload: (() -> Unit)?,
    onRemoveLocal: (() -> Unit)?,
    onGoToAlbum: ((Track) -> Unit)?,
    onGoToArtist: ((Track) -> Unit)?,
    /** Entries that don't depend on the track itself (track info, add to / remove from playlist). */
    extraActions: Boolean = false,
): Boolean = extraActions || onDownload != null || onRemoveLocal != null || onToggleFavorite != null ||
    (onGoToAlbum != null && track.albumId != null) || (onGoToArtist != null && track.artistId != null)

/**
 * A track's long-press menu, shared by list rows and album track cards: go to album / artist (each
 * only when navigable), favourite, add to / remove from playlist, download, remove local, track info.
 */
@Composable
internal fun TrackMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    track: Track,
    downloadStatus: TrackDownloadStatus?,
    onToggleFavorite: (() -> Unit)?,
    onDownload: (() -> Unit)?,
    onRemoveLocal: (() -> Unit)?,
    onGoToAlbum: ((Track) -> Unit)?,
    onGoToArtist: ((Track) -> Unit)?,
    onRemoveFromPlaylist: (() -> Unit)? = null,
) {
    val canRemove = downloadStatus?.isComplete == true || downloadStatus?.isActive == true
    val addToPlaylist = LocalAddToPlaylist.current
    val showInfo = LocalItemInfo.current
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        if (onGoToAlbum != null && track.albumId != null) {
            TrackMenuItem("Go to album", Icons.Filled.Album, onDismiss) { onGoToAlbum(track) }
        }
        if (onGoToArtist != null && track.artistId != null) {
            TrackMenuItem("Go to artist", Icons.Filled.Person, onDismiss) { onGoToArtist(track) }
        }
        onToggleFavorite?.let {
            TrackMenuItem(
                text = if (track.isFavorite) "Remove from favourites" else "Add to favourites",
                icon = if (track.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                onDismiss = onDismiss,
                action = it,
            )
        }
        addToPlaylist?.let { open ->
            TrackMenuItem("Add to playlist", Icons.AutoMirrored.Filled.PlaylistAdd, onDismiss) {
                open(PlaylistAddTarget.of(track))
            }
        }
        onRemoveFromPlaylist?.let {
            TrackMenuItem("Remove from playlist", Icons.Filled.PlaylistRemove, onDismiss, it)
        }
        onDownload?.let { TrackMenuItem("Download", Icons.Filled.Save, onDismiss, it) }
        if (canRemove) {
            onRemoveLocal?.let { TrackMenuItem("Remove local", Icons.Filled.Delete, onDismiss, it) }
        }
        showInfo?.let { open ->
            ItemInfoMenuItem(ItemKind.TRACK) {
                onDismiss()
                open(InfoTarget.of(track))
            }
        }
    }
}

@Composable
private fun TrackMenuItem(text: String, icon: ImageVector, onDismiss: () -> Unit, action: () -> Unit) {
    DropdownMenuItem(
        text = { Text(text) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        onClick = {
            onDismiss()
            action()
        },
    )
}

/**
 * Wraps [content] in a raised card when [asCard], otherwise stacks it plainly. Elevation comes from
 * the M3 scheme in scope, so under [pt.aguiarvieira.jellymusic.ui.theme.AlbumTheme] the card picks
 * up the cover-derived tones.
 */
@Composable
private fun CardOrNot(
    asCard: Boolean,
    containerColor: Color?,
    contentColor: Color?,
    content: @Composable () -> Unit,
) {
    if (!asCard) {
        Column { content() }
        return
    }
    // Animated so a card slides into its tint once the cover has been scored, rather than popping.
    val container by animateColorAsState(
        targetValue = containerColor ?: MaterialTheme.colorScheme.surfaceContainer,
        label = "trackRowContainer",
    )
    val onContainer by animateColorAsState(
        targetValue = contentColor ?: MaterialTheme.colorScheme.onSurface,
        label = "trackRowContent",
    )
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = container, contentColor = onContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
    ) {
        Column { content() }
    }
}

/**
 * Supporting slot for a track row: the artist, plus a compact metadata line combining the upstream
 * codec, the downloaded local format (when present), and the ReplayGain value. Null when there's
 * nothing to show, so the row stays single-line.
 */
private fun trackSupporting(
    track: Track,
    downloadStatus: TrackDownloadStatus?,
    contentColor: Color? = null,
): (@Composable () -> Unit)? {
    val meta = trackMetaLine(track, downloadStatus)
    if (track.artist == null && meta == null) return null
    return {
        Column {
            track.artist?.let { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            meta?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor?.copy(alpha = SECONDARY_TEXT_ALPHA)
                        ?: MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Compact metadata line shown under a track title, mirroring the now-playing quality label:
 * "FLAC · 44.1 kHz · 24-bit · 1206 kbps · ↓ AAC 256 · RG ±x.x dB". Each part shows only when known;
 * null when nothing is available.
 */
internal fun trackMetaLine(track: Track, downloadStatus: TrackDownloadStatus?): String? {
    val parts = buildList {
        track.audioInfo?.let { info ->
            info.codec?.let { add(it.uppercase()) }
            info.sampleRateHz?.let { add("%.1f kHz".format(it / 1000.0)) }
            info.bitDepth?.let { add("$it-bit") }
            info.bitrateKbps?.let { add("$it kbps") }
        }
        downloadStatus?.localFormat?.let { add("↓ $it") }
        track.normalizationGainDb?.let { add("RG %+.1f dB".format(it)) }
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString("  ·  ")
}

private fun formatDuration(ms: Long): String {
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
