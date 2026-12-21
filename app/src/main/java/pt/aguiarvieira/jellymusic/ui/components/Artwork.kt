package pt.aguiarvieira.jellymusic.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage

/** Album/artist/playlist artwork with a pulsing cover scaffold while loading + fallback icon. */
@Composable
fun ArtworkImage(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.medium,
    fallbackIcon: ImageVector = Icons.Filled.MusicNote,
    // Crop fills the frame (good for square grid cards); Fit scales the whole image to fit (used by
    // the collapsing album hero, so it shrinks rather than clips).
    contentScale: ContentScale = ContentScale.Crop,
) {
    Box(
        modifier = modifier.clip(shape),
        contentAlignment = Alignment.Center,
    ) {
        // Track load failures so a broken/absent image falls back to the icon rather than
        // leaving an empty placeholder box (e.g. artists with no artwork, whose image URL
        // 404s). Keyed on url so a new item re-tries.
        var failed by remember(url) { mutableStateOf(false) }
        var loaded by remember(url) { mutableStateOf(false) }
        if (url != null && !failed) {
            // Under the image: a pulsing cover scaffold until it lands, then fading out in step with
            // the image's crossfade (see JellyMusicApp) so the cover dissolves in over it.
            val scaffoldAlpha by animateFloatAsState(
                targetValue = if (loaded) 0f else 1f,
                animationSpec = tween(SCAFFOLD_FADE_MS),
                label = "artwork-scaffold",
            )
            if (scaffoldAlpha > 0f) CoverScaffold(fallbackIcon, alpha = { scaffoldAlpha })
            AsyncImage(
                model = url,
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale,
                onSuccess = { loaded = true },
                onError = { failed = true },
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = fallbackIcon,
                    contentDescription = contentDescription,
                    modifier = Modifier.size(32.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Loading stand-in for a cover: the frame's surface pulsing gently with a faint [icon] in the
 * middle, sized to the frame so it reads in a 48dp row thumbnail as well as a full-width card.
 * [alpha] is read in the draw phase, so the fade-out doesn't recompose.
 */
@Composable
private fun CoverScaffold(icon: ImageVector, alpha: () -> Float) {
    val pulse by rememberInfiniteTransition(label = "cover-scaffold").animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "cover-scaffold-pulse",
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { this.alpha = alpha() * pulse }
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(0.3f),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
        )
    }
}

/** Matches the image loader's crossfade, so scaffold and cover swap in one motion. */
private const val SCAFFOLD_FADE_MS = 150
