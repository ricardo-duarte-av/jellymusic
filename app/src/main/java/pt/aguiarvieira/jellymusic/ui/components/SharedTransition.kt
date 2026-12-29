package pt.aguiarvieira.jellymusic.ui.components

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

/**
 * Shared-element plumbing for cross-screen transitions (album/artist/playlist grid ↔ their screens).
 *
 * The [SharedTransitionScope] is provided once, around the whole NavHost; each nav destination
 * provides its own [AnimatedVisibilityScope] (the `AnimatedContentScope` receiver of its
 * `composable { }` block). A tagged element reads both locals via [sharedElementArt] — when either
 * is absent (e.g. a Compose preview) it degrades to a plain modifier.
 */
val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }
val LocalNavAnimatedVisibilityScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** Shared-element key for an album's cover, matched between the grid card and the detail hero. */
fun albumArtSharedKey(albumId: String): Any = "album-art-$albumId"

/** Shared-element key for an artist's avatar, matched between the grid card and the artist screen. */
fun artistArtSharedKey(artistId: String): Any = "artist-art-$artistId"

/** Shared-element key for a playlist's cover, matched between the grid card and the playlist screen. */
fun playlistArtSharedKey(playlistId: String): Any = "playlist-art-$playlistId"

/**
 * Shared-element key for the now-playing cover, matched between the mini player bar and the full
 * player. Constant — only one track is playing at a time, so only one of each is ever on screen.
 */
const val NOW_PLAYING_ART_KEY = "nowplaying-art"

/** Shared-bounds key for an album's whole surface (the container that morphs card ↔ screen). */
private fun albumContainerKey(albumId: String): Any = "album-container-$albumId"

/** Shared-bounds key for a playlist's whole surface (card ↔ playlist screen). */
private fun playlistContainerKey(playlistId: String): Any = "playlist-container-$playlistId"

/** Shared-bounds key for the now-playing surface (mini player bar ↔ full player screen). */
private const val NOW_PLAYING_CONTAINER_KEY = "nowplaying-container"

/**
 * Set by a surface that grows into the screen it opens (an album or playlist card, the mini player)
 * just before it navigates. The nav host reads it once, for the navigation that follows, to decide
 * whether that destination opens as a container transform (screens held still, only the container
 * moves) or with the plain crossfade. Expires so a tap that never navigates can't leak into a later,
 * unrelated navigation.
 */
object ContainerOrigin {
    private var markedAt = 0L

    fun mark() {
        markedAt = SystemClock.uptimeMillis()
    }

    /** Whether a container was tapped just now; clears the mark either way. */
    fun consume(): Boolean {
        val fresh = markedAt != 0L && SystemClock.uptimeMillis() - markedAt < MARK_VALID_MS
        markedAt = 0L
        return fresh
    }

    private const val MARK_VALID_MS = 1_000L
}

/**
 * Material's springs run until they're within 0.01 px, long after the eye sees them stop, and the
 * held-still screen underneath stays until they do. This ends them at [threshold] instead.
 */
fun <T> FiniteAnimationSpec<T>.endingAt(threshold: T): FiniteAnimationSpec<T> =
    if (this is SpringSpec<T>) spring(dampingRatio, stiffness, threshold) else this

/**
 * The bounds spring for everything that moves between screens: Material's slow spatial spring, as
 * for transitions that fill the screen. Shared by containers and the covers riding on them, so the
 * two land together.
 */
@Composable
private fun sharedBoundsSpec(): FiniteAnimationSpec<Rect> =
    MaterialTheme.motionScheme.slowSpatialSpec<Rect>().endingAt(Rect.VisibilityThreshold)

/**
 * M3 container transform: a surface grows into a destination screen (and shrinks back into it),
 * the two contents crossfading inside the moving bounds. The screens themselves stay still meanwhile
 * (see the nav host); a cover tagged separately with [sharedElementArt] rides on top.
 *
 * [shape] is the small side's. On the side that fills the screen ([fullScreen]) the corners go from
 * [shape]'s to square as the screen opens, so it doesn't land with rounded corners that then snap
 * away, and round again as it shrinks back (following the back gesture frame by frame).
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun Modifier.containerTransform(key: Any, shape: CornerBasedShape, fullScreen: Boolean): Modifier {
    val sharedScope = LocalSharedTransitionScope.current ?: return this
    val animScope = LocalNavAnimatedVisibilityScope.current ?: return this
    val spec = sharedBoundsSpec()
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val clip = if (fullScreen) {
        val cornerSpec = MaterialTheme.motionScheme.slowSpatialSpec<Float>().endingAt(CORNER_THRESHOLD)
        val rounded = animScope.transition.animateFloat({ cornerSpec }, label = "containerCorners") {
            if (it == EnterExitState.Visible) 0f else 1f
        }
        ShrinkingCorners(shape, rounded)
    } else {
        shape
    }
    return with(sharedScope) {
        this@containerTransform.sharedBounds(
            rememberSharedContentState(key = key),
            animatedVisibilityScope = animScope,
            enter = fadeIn(effects),
            exit = fadeOut(effects),
            boundsTransform = { _, _ -> spec },
            // Each side is laid out at the moving bounds, as Material's container transform does,
            // instead of being stretched; clipped to the card's shape on the way.
            resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
            clipInOverlayDuringTransition = OverlayClip(clip),
        )
    }
}

private const val CORNER_THRESHOLD = 0.001f

/** [shape] with its corners scaled by [fraction]: whole at 1, square at 0. Read as it's drawn. */
private class ShrinkingCorners(private val shape: CornerBasedShape, private val fraction: State<Float>) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val f = fraction.value.coerceIn(0f, 1f)
        fun CornerSize.scaled() = CornerSize(toPx(size, density) * f)
        return shape.copy(
            topStart = shape.topStart.scaled(),
            topEnd = shape.topEnd.scaled(),
            bottomEnd = shape.bottomEnd.scaled(),
            bottomStart = shape.bottomStart.scaled(),
        ).createOutline(size, layoutDirection, density)
    }
}

/**
 * Container transform for the album card ↔ album screen. The card passes `fullScreen = false`, the
 * album screen's body `true`. See [containerTransform].
 */
@Composable
fun Modifier.albumContainerTransform(albumId: String, fullScreen: Boolean = false): Modifier =
    containerTransform(albumContainerKey(albumId), CardDefaults.shape as CornerBasedShape, fullScreen)

/** Container transform for the playlist card ↔ playlist screen. See [albumContainerTransform]. */
@Composable
fun Modifier.playlistContainerTransform(playlistId: String, fullScreen: Boolean = false): Modifier =
    containerTransform(playlistContainerKey(playlistId), CardDefaults.shape as CornerBasedShape, fullScreen)

/**
 * Container transform for the mini player bar ↔ full player screen. See [containerTransform].
 * The bar passes `fullScreen = false`, the full player `true`.
 */
@Composable
fun Modifier.nowPlayingContainerTransform(fullScreen: Boolean = false): Modifier =
    containerTransform(NOW_PLAYING_CONTAINER_KEY, MaterialTheme.shapes.large, fullScreen)

/**
 * For a container-transform screen's chrome that sits outside the container (its top bar): since the
 * screen itself doesn't animate while the container grows, this fades the bar in on its own, drawn
 * above the moving container, and fades it out fast the moment the screen starts leaving.
 *
 * The exit reads the destination's *target* state and runs on its own clock rather than being an
 * exit spec: predictive back seeks the transition, and an opaque bar that only followed the seek
 * would linger as a frame over the shrinking container. The instant a back gesture or the back
 * button starts, the target leaves [EnterExitState.Visible] and the bar fades over
 * [exitMillis]. Degrades to a plain modifier outside a nav destination (e.g. previews).
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.containerChrome(exitMillis: Int = 120): Modifier {
    val animScope = LocalNavAnimatedVisibilityScope.current ?: return this
    val transition = animScope.transition
    val visible = transition.targetState == EnterExitState.Visible
    val alpha = remember { Animatable(if (transition.currentState == EnterExitState.Visible) 1f else 0f) }
    val enterSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    LaunchedEffect(visible) {
        alpha.animateTo(if (visible) 1f else 0f, if (visible) enterSpec else tween(exitMillis))
    }
    val lifted = LocalSharedTransitionScope.current?.let { shared ->
        with(shared) { this@containerChrome.renderInSharedTransitionScopeOverlay(zIndexInOverlay = 1f) }
    } ?: this
    return lifted.graphicsLayer { this.alpha = alpha.value }
}

/**
 * Marks this element as one half of a shared-element transition keyed by [key]. Applied to the same
 * key on both the source (grid card artwork) and destination (detail hero artwork), Compose tweens
 * its bounds between the two screens as the nav transition runs.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedElementArt(key: Any): Modifier {
    val sharedScope = LocalSharedTransitionScope.current ?: return this
    val animScope = LocalNavAnimatedVisibilityScope.current ?: return this
    val spec = sharedBoundsSpec()
    return with(sharedScope) {
        this@sharedElementArt.sharedElement(
            rememberSharedContentState(key = key),
            animatedVisibilityScope = animScope,
            boundsTransform = { _, _ -> spec },
        )
    }
}
