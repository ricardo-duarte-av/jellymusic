package pt.aguiarvieira.jellymusic.ui.feature.playlists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pt.aguiarvieira.jellymusic.domain.model.Playlist

/**
 * A playlist's secondary line: a globe when it's public, its track count, and "by <owner>" when
 * it's someone else's. Empty (nothing drawn) when there's nothing to say.
 */
@Composable
fun PlaylistSubtitle(
    playlist: Playlist,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
) {
    val text = listOfNotNull(
        playlist.trackCount?.let(::tracksLabel),
        playlist.owner?.takeIf { !playlist.canEdit }?.let { "by $it" },
    ).joinToString(" · ")
    val public = playlist.isPublic == true
    if (text.isEmpty() && !public) return
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (public) {
            Icon(
                Icons.Filled.Public,
                contentDescription = "Public",
                tint = if (color == Color.Unspecified) LocalContentColor.current else color,
                modifier = Modifier.size(14.dp),
            )
        }
        Text(text, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
