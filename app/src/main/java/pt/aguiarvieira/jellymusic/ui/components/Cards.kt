package pt.aguiarvieira.jellymusic.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pt.aguiarvieira.jellymusic.domain.model.Album
import pt.aguiarvieira.jellymusic.domain.model.AlbumDownloadStatus
import pt.aguiarvieira.jellymusic.domain.model.Artist
import pt.aguiarvieira.jellymusic.domain.model.Playlist
import pt.aguiarvieira.jellymusic.domain.model.QueueSourceType
import pt.aguiarvieira.jellymusic.domain.playlist.PlaylistAddTarget
import pt.aguiarvieira.jellymusic.ui.feature.info.ItemInfoMenuItem
import pt.aguiarvieira.jellymusic.ui.feature.info.LocalItemInfo
import pt.aguiarvieira.jellymusic.ui.feature.playlists.LocalAddToPlaylist
import pt.aguiarvieira.jellymusic.domain.model.InfoTarget
import pt.aguiarvieira.jellymusic.domain.model.ItemKind
import pt.aguiarvieira.jellymusic.ui.feature.playlists.PlaylistSubtitle
import pt.aguiarvieira.jellymusic.ui.feature.downloads.AlbumArtDownloadBadge
import pt.aguiarvieira.jellymusic.ui.feature.downloads.AlbumDownloadBar

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AlbumCard(
    album: Album,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    downloadStatus: AlbumDownloadStatus? = null,
    onDownload: (() -> Unit)? = null,
    onRemoveLocal: (() -> Unit)? = null,
    /** Opens the album artist's page (tap the artist line, or long-press); null leaves it plain. */
    onArtistClick: (() -> Unit)? = null,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val addToPlaylist = LocalAddToPlaylist.current
    val showInfo = LocalItemInfo.current
    val hasMenu = onDownload != null || onRemoveLocal != null || onArtistClick != null || addToPlaylist != null ||
        showInfo != null
    val canRemove = downloadStatus?.isComplete == true || downloadStatus?.inProgress == true

    Box {
        Card(
            modifier = modifier
                .padding(6.dp)
                // Whole-card container transform into the album screen (cover shares separately).
                .albumContainerTransform(album.id)
                // Stable handle for the screenshot instrumentation test to open an album.
                .testTag("albumCard")
                .combinedClickable(
                    onClick = {
                        ContainerOrigin.mark()
                        onClick()
                    },
                    onLongClick = if (hasMenu) ({ menuOpen = true }) else null,
                ),
        ) {
            // Artwork lives in its own inner frame (card) inset from the outer card's edges.
            Box {
                Card(modifier = Modifier.padding(8.dp)) {
                    ArtworkImage(
                        url = album.artworkUrl,
                        contentDescription = album.name,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .sharedElementArt(albumArtSharedKey(album.id)),
                        shape = RectangleShape,
                    )
                }
                // Downloaded badge / progress ring at the album art's top-right corner.
                AlbumArtDownloadBadge(
                    status = downloadStatus,
                    modifier = Modifier.align(Alignment.TopEnd),
                )
                FavoriteArtworkMarker(
                    favorite = album.isFavorite,
                    modifier = Modifier.align(Alignment.TopStart),
                )
                // Marks the album the queue was started from.
                SourceNowPlayingBadge(
                    type = QueueSourceType.ALBUM,
                    id = album.id,
                    modifier = Modifier.align(Alignment.BottomStart).padding(14.dp),
                )
            }
            Column(modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp)) {
                Text(
                    text = album.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                album.artist?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        // Its own tap target inside the card: the line opens the artist, the rest the album.
                        modifier = if (onArtistClick != null) {
                            Modifier.clickable(onClick = onArtistClick).padding(vertical = 2.dp)
                        } else {
                            Modifier
                        },
                    )
                }
                // Album-wide download progress while queued/downloading.
                AlbumDownloadBar(
                    status = downloadStatus,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }

        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            onArtistClick?.let { goToArtist ->
                DropdownMenuItem(
                    text = { Text("Go to artist") },
                    leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                    onClick = {
                        menuOpen = false
                        goToArtist()
                    },
                )
            }
            addToPlaylist?.let { open ->
                AddToPlaylistMenuItem {
                    menuOpen = false
                    open(PlaylistAddTarget.Album(album.id, album.name, album.artworkUrl))
                }
            }
            onDownload?.let { download ->
                DropdownMenuItem(
                    text = { Text("Download") },
                    leadingIcon = { Icon(Icons.Filled.Save, contentDescription = null) },
                    onClick = {
                        menuOpen = false
                        download()
                    },
                )
            }
            if (canRemove) {
                onRemoveLocal?.let { remove ->
                    DropdownMenuItem(
                        text = { Text("Remove local") },
                        leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            remove()
                        },
                    )
                }
            }
            showInfo?.let { open ->
                ItemInfoMenuItem(ItemKind.ALBUM) {
                    menuOpen = false
                    open(InfoTarget.of(album))
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ArtistCard(artist: Artist, onClick: () -> Unit, modifier: Modifier = Modifier) {
    var menuOpen by remember { mutableStateOf(false) }
    val addToPlaylist = LocalAddToPlaylist.current
    // The menu anchors to the card, so the caller's modifier sizes this outer box.
    Box(modifier) {
        Column(
            modifier = Modifier
                .testTag("artistCard")
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = addToPlaylist?.let { { menuOpen = true } },
                )
                .padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box {
                ArtworkImage(
                    url = artist.artworkUrl,
                    contentDescription = artist.name,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .sharedElementArt(artistArtSharedKey(artist.id)),
                    shape = CircleShape,
                    fallbackIcon = Icons.Filled.Person,
                )
                FavoriteArtworkMarker(
                    favorite = artist.isFavorite,
                    modifier = Modifier.align(Alignment.BottomEnd),
                )
                // Marks the artist whose mix is playing.
                SourceNowPlayingBadge(
                    type = QueueSourceType.ARTIST,
                    id = artist.id,
                    modifier = Modifier.align(Alignment.BottomStart),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = artist.name,
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            addToPlaylist?.let { open ->
                AddToPlaylistMenuItem {
                    menuOpen = false
                    open(PlaylistAddTarget.Artist(artist.id, artist.name, artist.artworkUrl))
                }
            }
        }
    }
}

/** The long-press "Add to playlist" entry shared by cards and search rows. */
@Composable
fun AddToPlaylistMenuItem(onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text("Add to playlist") },
        leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null) },
        onClick = onClick,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlaylistCard(
    playlist: Playlist,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    downloadStatus: AlbumDownloadStatus? = null,
    onDownload: (() -> Unit)? = null,
    onRemoveLocal: (() -> Unit)? = null,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val showInfo = LocalItemInfo.current
    val hasMenu = onDownload != null || onRemoveLocal != null || showInfo != null
    val canRemove = downloadStatus?.isComplete == true || downloadStatus?.inProgress == true

    Box {
        Card(
            modifier = modifier
                .testTag("playlistCard")
                .padding(6.dp)
                // Whole-card container transform into the playlist screen (cover shares separately).
                .playlistContainerTransform(playlist.id)
                .combinedClickable(
                    onClick = {
                        ContainerOrigin.mark()
                        onClick()
                    },
                    onLongClick = if (hasMenu) ({ menuOpen = true }) else null,
                ),
        ) {
            Box {
                Card(modifier = Modifier.padding(8.dp)) {
                    PlaylistArtwork(
                        playlist = playlist,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .sharedElementArt(playlistArtSharedKey(playlist.id)),
                        shape = RectangleShape,
                    )
                }
                AlbumArtDownloadBadge(
                    status = downloadStatus,
                    modifier = Modifier.align(Alignment.TopEnd),
                )
                FavoriteArtworkMarker(
                    favorite = playlist.isFavorite,
                    modifier = Modifier.align(Alignment.TopStart),
                )
                SourceNowPlayingBadge(
                    type = QueueSourceType.PLAYLIST,
                    id = playlist.id,
                    modifier = Modifier.align(Alignment.BottomStart).padding(14.dp),
                )
            }
            Column(modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp)) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                PlaylistSubtitle(
                    playlist = playlist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                AlbumDownloadBar(
                    status = downloadStatus,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }

        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            onDownload?.let { download ->
                DropdownMenuItem(
                    text = { Text("Download") },
                    leadingIcon = { Icon(Icons.Filled.Save, contentDescription = null) },
                    onClick = {
                        menuOpen = false
                        download()
                    },
                )
            }
            if (canRemove) {
                onRemoveLocal?.let { remove ->
                    DropdownMenuItem(
                        text = { Text("Remove local") },
                        leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            remove()
                        },
                    )
                }
            }
            showInfo?.let { open ->
                ItemInfoMenuItem(ItemKind.PLAYLIST) {
                    menuOpen = false
                    open(InfoTarget.of(playlist))
                }
            }
        }
    }
}
