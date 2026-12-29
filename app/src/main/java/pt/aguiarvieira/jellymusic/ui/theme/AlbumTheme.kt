package pt.aguiarvieira.jellymusic.ui.theme

import android.content.Context
import android.util.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.materialkolor.PaletteStyle
import com.materialkolor.rememberDynamicColorScheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import pt.aguiarvieira.jellymusic.ui.components.LocalNavAnimatedVisibilityScope

/** Whether album art should retint the album/player surfaces. Provided from the user setting. */
val LocalDynamicColorEnabled = staticCompositionLocalOf { true }

/**
 * Wraps [content] in an M3 color scheme derived from [artworkUrl]'s cover, when dynamic album color
 * is enabled and a seed can be extracted. Otherwise renders [content] under the ambient theme.
 */
@Composable
fun AlbumTheme(artworkUrl: String?, content: @Composable () -> Unit) {
    ArtworkTheme(rememberArtworkColorScheme(artworkUrl), content)
}

/**
 * Applies [scheme] to [content], or renders it under the ambient theme when [scheme] is null (no
 * seed, or the user turned album colour off). Split out of [AlbumTheme] so callers that need the
 * scheme's individual roles — e.g. a playlist tinting each track card from *that track's* cover —
 * can resolve it once with [rememberArtworkColorScheme] and then both read it and apply it.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ArtworkTheme(scheme: ColorScheme?, content: @Composable () -> Unit) {
    // Always the same theme call, null scheme or not: switching between `content()` and a theme
    // wrapper when the cover's colours arrive changed the composition's structure, tearing down and
    // rebuilding the whole screen — mid container transform, a visible stutter.
    MaterialExpressiveTheme(
        colorScheme = animateColorScheme(scheme ?: MaterialTheme.colorScheme),
        motionScheme = MaterialTheme.motionScheme,
        shapes = MaterialTheme.shapes,
        typography = MaterialTheme.typography,
        content = content,
    )
}

/**
 * [target], faded into over [COLOR_FADE_MS] when it changes after the first frame (the cover's
 * colours arriving, or a new track's). A scheme known up front — a cached seed — applies at once.
 *
 * Inside a nav destination the fade waits for the screen's own transition to settle, so the retint
 * never lands in the middle of a card growing into the screen; until then the old colours hold.
 */
@Composable
private fun animateColorScheme(target: ColorScheme): ColorScheme {
    var from by remember { mutableStateOf(target) }
    var to by remember { mutableStateOf(target) }
    val progress = remember { Animatable(1f) }
    val navTransition = LocalNavAnimatedVisibilityScope.current?.transition
    LaunchedEffect(target) {
        if (target == to) return@LaunchedEffect
        // Start from what's on screen now, even if an earlier fade was cut short.
        from = lerp(from, to, progress.value)
        to = target
        progress.snapTo(0f)
        navTransition?.let { transition -> snapshotFlow { transition.isRunning }.first { running -> !running } }
        progress.animateTo(1f, tween(COLOR_FADE_MS))
    }
    val fraction = progress.value
    return if (fraction >= 1f) to else lerp(from, to, fraction)
}

private const val COLOR_FADE_MS = 450

/** Every colour role of the scheme blended [fraction] of the way from [start] to [stop]. */
private fun lerp(start: ColorScheme, stop: ColorScheme, fraction: Float): ColorScheme = when {
    fraction <= 0f -> start
    fraction >= 1f -> stop
    else -> stop.copy(
        primary = lerp(start.primary, stop.primary, fraction),
        onPrimary = lerp(start.onPrimary, stop.onPrimary, fraction),
        primaryContainer = lerp(start.primaryContainer, stop.primaryContainer, fraction),
        onPrimaryContainer = lerp(start.onPrimaryContainer, stop.onPrimaryContainer, fraction),
        inversePrimary = lerp(start.inversePrimary, stop.inversePrimary, fraction),
        secondary = lerp(start.secondary, stop.secondary, fraction),
        onSecondary = lerp(start.onSecondary, stop.onSecondary, fraction),
        secondaryContainer = lerp(start.secondaryContainer, stop.secondaryContainer, fraction),
        onSecondaryContainer = lerp(start.onSecondaryContainer, stop.onSecondaryContainer, fraction),
        tertiary = lerp(start.tertiary, stop.tertiary, fraction),
        onTertiary = lerp(start.onTertiary, stop.onTertiary, fraction),
        tertiaryContainer = lerp(start.tertiaryContainer, stop.tertiaryContainer, fraction),
        onTertiaryContainer = lerp(start.onTertiaryContainer, stop.onTertiaryContainer, fraction),
        background = lerp(start.background, stop.background, fraction),
        onBackground = lerp(start.onBackground, stop.onBackground, fraction),
        surface = lerp(start.surface, stop.surface, fraction),
        onSurface = lerp(start.onSurface, stop.onSurface, fraction),
        surfaceVariant = lerp(start.surfaceVariant, stop.surfaceVariant, fraction),
        onSurfaceVariant = lerp(start.onSurfaceVariant, stop.onSurfaceVariant, fraction),
        surfaceTint = lerp(start.surfaceTint, stop.surfaceTint, fraction),
        inverseSurface = lerp(start.inverseSurface, stop.inverseSurface, fraction),
        inverseOnSurface = lerp(start.inverseOnSurface, stop.inverseOnSurface, fraction),
        error = lerp(start.error, stop.error, fraction),
        onError = lerp(start.onError, stop.onError, fraction),
        errorContainer = lerp(start.errorContainer, stop.errorContainer, fraction),
        onErrorContainer = lerp(start.onErrorContainer, stop.onErrorContainer, fraction),
        outline = lerp(start.outline, stop.outline, fraction),
        outlineVariant = lerp(start.outlineVariant, stop.outlineVariant, fraction),
        scrim = lerp(start.scrim, stop.scrim, fraction),
        surfaceBright = lerp(start.surfaceBright, stop.surfaceBright, fraction),
        surfaceDim = lerp(start.surfaceDim, stop.surfaceDim, fraction),
        surfaceContainer = lerp(start.surfaceContainer, stop.surfaceContainer, fraction),
        surfaceContainerHigh = lerp(start.surfaceContainerHigh, stop.surfaceContainerHigh, fraction),
        surfaceContainerHighest = lerp(start.surfaceContainerHighest, stop.surfaceContainerHighest, fraction),
        surfaceContainerLow = lerp(start.surfaceContainerLow, stop.surfaceContainerLow, fraction),
        surfaceContainerLowest = lerp(start.surfaceContainerLowest, stop.surfaceContainerLowest, fraction),
        primaryFixed = lerp(start.primaryFixed, stop.primaryFixed, fraction),
        primaryFixedDim = lerp(start.primaryFixedDim, stop.primaryFixedDim, fraction),
        onPrimaryFixed = lerp(start.onPrimaryFixed, stop.onPrimaryFixed, fraction),
        onPrimaryFixedVariant = lerp(start.onPrimaryFixedVariant, stop.onPrimaryFixedVariant, fraction),
        secondaryFixed = lerp(start.secondaryFixed, stop.secondaryFixed, fraction),
        secondaryFixedDim = lerp(start.secondaryFixedDim, stop.secondaryFixedDim, fraction),
        onSecondaryFixed = lerp(start.onSecondaryFixed, stop.onSecondaryFixed, fraction),
        onSecondaryFixedVariant = lerp(start.onSecondaryFixedVariant, stop.onSecondaryFixedVariant, fraction),
        tertiaryFixed = lerp(start.tertiaryFixed, stop.tertiaryFixed, fraction),
        tertiaryFixedDim = lerp(start.tertiaryFixedDim, stop.tertiaryFixedDim, fraction),
        onTertiaryFixed = lerp(start.onTertiaryFixed, stop.onTertiaryFixed, fraction),
        onTertiaryFixedVariant = lerp(start.onTertiaryFixedVariant, stop.onTertiaryFixedVariant, fraction),
    )
}

/**
 * The M3 scheme seeded from [artworkUrl]'s cover, or null while it loads, when no seed qualifies, or
 * when the user disabled album colour.
 */
@Composable
fun rememberArtworkColorScheme(artworkUrl: String?): ColorScheme? {
    val seed = if (LocalDynamicColorEnabled.current) rememberAlbumSeed(artworkUrl) else null
    if (seed == null) return null
    // TonalSpot (the stock Android dynamic-color style) keeps the accent hue close to the seed, so
    // the UI visibly matches the album art. Expressive was livelier but hue-rotated the accents away
    // from the cover's actual colours.
    return rememberDynamicColorScheme(
        seedColor = seed,
        isDark = isSystemInDarkTheme(),
        isAmoled = false,
        style = PaletteStyle.TonalSpot,
    )
}

/**
 * Seeds are cached by URL because lists tint *per row*: a playlist scrolling through 200 tracks
 * would otherwise decode and quantize the same covers over and over as rows leave and re-enter
 * composition. [Color.Unspecified] is the "this cover has no seed" marker, so unscoreable covers are
 * not retried forever either.
 */
private val seedCache = LruCache<String, Color>(512)

@Composable
private fun rememberAlbumSeed(artworkUrl: String?): Color? {
    val context = LocalContext.current
    // Seed synchronously from the cache when we've already scored this cover, so a recycled row
    // paints tinted on its first frame instead of flashing neutral.
    var seed by remember(artworkUrl) { mutableStateOf(artworkUrl?.let(seedCache::get)) }
    LaunchedEffect(artworkUrl) {
        if (artworkUrl == null || seed != null) return@LaunchedEffect
        seed = extractSeed(context, artworkUrl)
    }
    return seed?.takeIf { it != Color.Unspecified }
}

/** Loads the cover (software bitmap) and picks its seed color via the shared [AlbumSeed] pipeline. */
private suspend fun extractSeed(context: Context, url: String): Color? =
    withContext(Dispatchers.Default) {
        val request = ImageRequest.Builder(context)
            .data(url)
            .allowHardware(false) // Seeding needs to read pixels off a software bitmap.
            .build()
        // A failed *load* (offline, 404) is not "no seed" — leave the cache untouched so the next
        // composition retries, rather than remembering the cover as colourless forever.
        val bitmap = (context.imageLoader.execute(request) as? SuccessResult)?.image?.toBitmap()
            ?: return@withContext null
        val seed = AlbumSeed.from(bitmap) ?: Color.Unspecified
        seedCache.put(url, seed)
        seed
    }
