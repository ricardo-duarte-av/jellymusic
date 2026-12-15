package pt.aguiarvieira.jellymusic.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.lifecycle.HiltViewModel
import pt.aguiarvieira.jellymusic.domain.model.Playlist
import pt.aguiarvieira.jellymusic.domain.playlist.COLLAGE_SIZE
import pt.aguiarvieira.jellymusic.domain.playlist.PlaylistCollageLoader
import javax.inject.Inject

/** The app-wide mosaic loader, provided at the root so any playlist image can ask for its covers. */
val LocalPlaylistCollages = staticCompositionLocalOf<PlaylistCollageLoader?> { null }

/** Hands the singleton [PlaylistCollageLoader] to the root composition. */
@HiltViewModel
class PlaylistCollageViewModel @Inject constructor(val loader: PlaylistCollageLoader) : ViewModel()

/**
 * A playlist's image: the server's own when it has one (Jellyfin, Navidrome), otherwise a mosaic of
 * its albums' covers (Gonic), loaded the first time the playlist is shown. Falls back to the playlist
 * icon while loading and for empty playlists.
 */
@Composable
fun PlaylistArtwork(
    playlist: Playlist,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.medium,
) {
    val loader = LocalPlaylistCollages.current
    if (playlist.artworkUrl != null || loader == null) {
        ArtworkImage(
            url = playlist.artworkUrl,
            contentDescription = playlist.name,
            modifier = modifier,
            shape = shape,
            fallbackIcon = Icons.AutoMirrored.Filled.QueueMusic,
        )
        return
    }
    LaunchedEffect(playlist.id, playlist.changedAt, playlist.trackCount) { loader.request(playlist) }
    val all by loader.covers.collectAsStateWithLifecycle()
    CoverCollage(
        urls = all[playlist.id]?.urls.orEmpty(),
        contentDescription = playlist.name,
        modifier = modifier,
        shape = shape,
    )
}

/**
 * 2×2 mosaic when there are four covers; one cover filling the frame for one to three (a lopsided
 * grid reads worse than a single image); the playlist icon for none.
 */
@Composable
fun CoverCollage(
    urls: List<String>,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.medium,
) {
    if (urls.size < COLLAGE_SIZE) {
        ArtworkImage(
            url = urls.firstOrNull(),
            contentDescription = contentDescription,
            modifier = modifier,
            shape = shape,
            fallbackIcon = Icons.AutoMirrored.Filled.QueueMusic,
        )
        return
    }
    Box(modifier.clip(shape)) {
        Column(Modifier.fillMaxSize()) {
            urls.take(COLLAGE_SIZE).chunked(2).forEach { row ->
                Row(Modifier.weight(1f)) {
                    row.forEach { url ->
                        ArtworkImage(
                            url = url,
                            contentDescription = null,
                            modifier = Modifier.weight(1f).fillMaxSize(),
                            shape = RectangleShape,
                        )
                    }
                }
            }
        }
    }
}
