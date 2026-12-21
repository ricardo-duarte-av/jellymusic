package pt.aguiarvieira.jellymusic.ui.components

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import coil3.compose.LocalPlatformContext
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Scale
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull

/**
 * Warms Coil's memory cache with the covers just outside a grid's viewport ([rowsAhead] rows below
 * and above), so a scrolled-in cell finds its cover already decoded instead of showing the
 * placeholder while it's read from disk (or the server) and decoded.
 *
 * Requests are sized to the grid cell: Coil reuses a cached bitmap for any request no larger than
 * it, so the slightly-bigger-than-the-cover cell size still hits for the cover inside. Only URLs
 * that entered the prefetch window since the last pass are enqueued; one already in memory costs
 * Coil a lookup, and a cover evicted since is warmed again the next time it nears the viewport.
 *
 * Works for both backends: it only sees the artwork URLs [urlAt] returns.
 */
@Composable
fun PrefetchGridArtwork(
    state: LazyGridState,
    columns: Int,
    rowsAhead: Int = 3,
    urlAt: (index: Int) -> String?,
) {
    val context = LocalPlatformContext.current
    val currentUrlAt by rememberUpdatedState(urlAt)
    LaunchedEffect(state, columns, rowsAhead, context) {
        val loader = context.imageLoader
        var previous = emptySet<String>()
        snapshotFlow {
            val info = state.layoutInfo
            val visible = info.visibleItemsInfo
            if (visible.isEmpty()) {
                null
            } else {
                Window(
                    first = visible.first().index,
                    last = visible.last().index,
                    total = info.totalItemsCount,
                    cellPx = visible.first().size.width,
                )
            }
        }
            .filterNotNull()
            .distinctUntilChanged()
            .collect { w ->
                if (w.cellPx <= 0) return@collect
                val span = columns * rowsAhead
                val after = (w.last + 1)..minOf(w.total - 1, w.last + span)
                val before = maxOf(0, w.first - span) until w.first
                // Rows below the viewport first: that's the usual scroll direction.
                val window = (after + before).mapNotNullTo(LinkedHashSet()) { currentUrlAt(it) }
                window.forEach { url ->
                    if (url in previous) return@forEach
                    loader.enqueue(
                        ImageRequest.Builder(context)
                            .data(url)
                            .size(w.cellPx)
                            .scale(Scale.FILL)
                            .precision(Precision.INEXACT)
                            .build(),
                    )
                }
                previous = window
            }
    }
}

private data class Window(val first: Int, val last: Int, val total: Int, val cellPx: Int)
