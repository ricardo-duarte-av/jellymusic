package pt.aguiarvieira.jellymusic.ui.feature.detail

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pt.aguiarvieira.jellymusic.domain.model.ArtistInfo
import pt.aguiarvieira.jellymusic.domain.model.QueueSourceType
import pt.aguiarvieira.jellymusic.ui.components.ArtistCard
import pt.aguiarvieira.jellymusic.ui.components.ArtworkImage
import pt.aguiarvieira.jellymusic.ui.components.artistArtSharedKey
import pt.aguiarvieira.jellymusic.ui.components.sharedElementArt
import pt.aguiarvieira.jellymusic.ui.components.LocalNowPlaying
import pt.aguiarvieira.jellymusic.ui.components.NowPlayingBars

private const val BIO_COLLAPSED_LINES = 4
private val AVATAR_SIZE = 160.dp

/**
 * Above the artist's albums: a mix button, the biography (tap to expand) and similar artists. Each
 * part only shows when the server provided it.
 */
@Composable
internal fun ArtistHeader(
    info: ArtistInfo?,
    artistId: String,
    artistName: String,
    /** The artist's image, when opened from a card that had one; null shows no avatar. */
    avatarUrl: String?,
    mixLoading: Boolean,
    onPlayMix: () -> Unit,
    onTogglePlayback: () -> Unit,
    onArtistClick: (String, String, String?) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        avatarUrl?.let { ArtistAvatar(url = it, name = artistName, artistId = artistId) }
        // While this artist's mix is the queue, the button pauses/resumes it instead of fetching a
        // fresh one.
        val nowPlaying = LocalNowPlaying.current
        val mixActive = nowPlaying.isFrom(QueueSourceType.ARTIST, artistId)
        FilledTonalButton(onClick = if (mixActive) onTogglePlayback else onPlayMix, enabled = !mixLoading) {
            when {
                mixLoading ->
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                mixActive ->
                    NowPlayingBars(playing = nowPlaying.isPlaying, size = 18.dp)
                else ->
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Text(
                text = when {
                    !mixActive -> "Artist mix"
                    nowPlaying.isPlaying -> "Pause mix"
                    else -> "Resume mix"
                },
                modifier = Modifier.padding(start = 8.dp),
            )
        }

        info?.biography?.let { bio ->
            var expanded by rememberSaveable { mutableStateOf(false) }
            Text(
                text = bio,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (expanded) Int.MAX_VALUE else BIO_COLLAPSED_LINES,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .animateContentSize()
                    .clickable { expanded = !expanded },
            )
        }

        val similar = info?.similarArtists.orEmpty()
        if (similar.isNotEmpty()) {
            Text("Similar artists", style = MaterialTheme.typography.titleMedium)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(end = 8.dp),
            ) {
                items(similar, key = { it.id }) { artist ->
                    ArtistCard(
                        artist = artist,
                        onClick = { onArtistClick(artist.id, artist.name, artist.artworkUrl) },
                        modifier = Modifier.width(112.dp),
                    )
                }
            }
        }
        Text("Albums", style = MaterialTheme.typography.titleMedium)
    }
}

/**
 * The artist's round picture, centred at the top of the artist screen. Shares its key with the
 * artist's grid card, so the picture grows out of the tapped card into place (and back).
 */
@Composable
internal fun ArtistAvatar(url: String, name: String, artistId: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        ArtworkImage(
            url = url,
            contentDescription = name,
            modifier = Modifier.size(AVATAR_SIZE).sharedElementArt(artistArtSharedKey(artistId)),
            shape = CircleShape,
            fallbackIcon = Icons.Filled.Person,
        )
    }
}
