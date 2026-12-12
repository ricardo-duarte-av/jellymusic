package pt.aguiarvieira.jellymusic.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import pt.aguiarvieira.jellymusic.domain.model.QueueSource
import pt.aguiarvieira.jellymusic.domain.model.QueueSourceType

/**
 * What is playing, app-wide: the queue's origin, the current track and whether audio is running.
 * Provided once at the root ([LocalNowPlaying]) so any card or row can mark itself without each
 * screen threading playback state down to it.
 */
@Immutable
data class NowPlaying(
    val source: QueueSource? = null,
    val trackId: String? = null,
    val isPlaying: Boolean = false,
) {
    fun isFrom(type: QueueSourceType, id: String): Boolean = source?.matches(type, id) == true
}

val LocalNowPlaying = compositionLocalOf { NowPlaying() }

/** Relative heights the bars rest at while paused — a frozen frame of the animation. */
private val PAUSED_HEIGHTS = floatArrayOf(0.45f, 0.8f, 0.3f)

/** Per-bar period (ms) of the bounce: different, so the bars never move in lockstep. */
private val BAR_PERIODS_MS = intArrayOf(520, 410, 620)

/**
 * Three bouncing equaliser bars, the usual "this is playing" mark. They move only while [playing];
 * paused, they freeze at uneven heights so the mark still reads as "this one" without motion.
 */
@Composable
fun NowPlayingBars(
    playing: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 16.dp,
    color: Color = LocalContentColor.current,
) {
    val heights = remember { PAUSED_HEIGHTS.map { Animatable(it) } }
    heights.forEachIndexed { i, anim ->
        LaunchedEffect(playing) {
            if (playing) {
                anim.animateTo(
                    targetValue = if (i == 1) 0.25f else 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(BAR_PERIODS_MS[i], easing = LinearEasing),
                        repeatMode = RepeatMode.Reverse,
                    ),
                )
            } else {
                anim.animateTo(PAUSED_HEIGHTS[i], tween(200))
            }
        }
    }
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = if (playing) "Now playing" else "Paused" },
    ) {
        val count = heights.size
        val gap = this.size.width * 0.14f
        val barWidth = (this.size.width - gap * (count - 1)) / count
        val radius = CornerRadius(barWidth / 2, barWidth / 2)
        heights.forEachIndexed { i, anim ->
            val h = (this.size.height * anim.value).coerceAtLeast(barWidth)
            drawRoundRect(
                color = color,
                topLeft = Offset(i * (barWidth + gap), this.size.height - h),
                size = Size(barWidth, h),
                cornerRadius = radius,
            )
        }
    }
}

/**
 * Small round badge with [NowPlayingBars], laid over a cover in the browse grids to mark the album,
 * playlist or artist the queue was started from.
 */
@Composable
fun NowPlayingBadge(playing: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(28.dp)
            .background(MaterialTheme.colorScheme.primary, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        NowPlayingBars(playing = playing, size = 14.dp, color = MaterialTheme.colorScheme.onPrimary)
    }
}

/** [NowPlayingBadge] when the queue was started from this item; nothing otherwise. */
@Composable
fun SourceNowPlayingBadge(type: QueueSourceType, id: String, modifier: Modifier = Modifier) {
    val nowPlaying = LocalNowPlaying.current
    if (nowPlaying.isFrom(type, id)) NowPlayingBadge(playing = nowPlaying.isPlaying, modifier = modifier)
}

/**
 * A detail screen's main Play button. While the queue was started from this screen's item it turns
 * into Pause / Resume for that queue instead of restarting it from the top.
 */
@Composable
fun SourcePlayButton(
    type: QueueSourceType,
    id: String,
    onPlay: () -> Unit,
    onTogglePlayback: () -> Unit,
    label: String = "Play",
) {
    val nowPlaying = LocalNowPlaying.current
    val active = nowPlaying.isFrom(type, id)
    Button(onClick = if (active) onTogglePlayback else onPlay) {
        Icon(
            imageVector = if (active && nowPlaying.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            contentDescription = null,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            when {
                !active -> label
                nowPlaying.isPlaying -> "Pause"
                else -> "Resume"
            },
        )
    }
}
