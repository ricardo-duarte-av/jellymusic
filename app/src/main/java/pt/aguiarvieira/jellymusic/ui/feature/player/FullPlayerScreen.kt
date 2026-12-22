package pt.aguiarvieira.jellymusic.ui.feature.player

import pt.aguiarvieira.jellymusic.domain.model.QueueSource
import pt.aguiarvieira.jellymusic.domain.model.QueueSourceType
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import pt.aguiarvieira.jellymusic.domain.model.Lyrics
import pt.aguiarvieira.jellymusic.playback.AppliedGain
import pt.aguiarvieira.jellymusic.playback.GainSource
import pt.aguiarvieira.jellymusic.playback.PlaybackProgress
import pt.aguiarvieira.jellymusic.playback.PlaybackUiState
import pt.aguiarvieira.jellymusic.playback.QueueItem
import pt.aguiarvieira.jellymusic.playback.RepeatMode
import pt.aguiarvieira.jellymusic.ui.components.ArtworkImage
import pt.aguiarvieira.jellymusic.ui.components.FavoriteToggleButton
import pt.aguiarvieira.jellymusic.ui.components.RatingButton
import pt.aguiarvieira.jellymusic.ui.components.NOW_PLAYING_ART_KEY
import pt.aguiarvieira.jellymusic.ui.components.nowPlayingContainerTransform
import pt.aguiarvieira.jellymusic.ui.components.sharedElementArt
import pt.aguiarvieira.jellymusic.ui.feature.info.LocalItemInfo
import pt.aguiarvieira.jellymusic.domain.model.InfoTarget
import pt.aguiarvieira.jellymusic.domain.model.ItemKind
import pt.aguiarvieira.jellymusic.ui.theme.AlbumTheme
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FullPlayerScreen(
    onCollapse: () -> Unit,
    onOpenSettings: () -> Unit,
    onNavigateToAlbum: (albumId: String, albumName: String, artworkUrl: String?) -> Unit,
    onNavigateToArtist: (artistId: String, artistName: String) -> Unit,
    onNavigateToSource: (QueueSource) -> Unit,
    viewModel: PlaybackViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val qualityLabel by viewModel.qualityLabel.collectAsStateWithLifecycle()
    val appliedGain by viewModel.appliedGain.collectAsStateWithLifecycle()
    val queue by viewModel.queue.collectAsStateWithLifecycle()
    val isFavorite by viewModel.isFavorite.collectAsStateWithLifecycle()
    val rating by viewModel.rating.collectAsStateWithLifecycle()
    val capabilities by viewModel.capabilities.collectAsStateWithLifecycle()
    val lyricsState by viewModel.lyrics.collectAsStateWithLifecycle()

    var showQueue by remember { mutableStateOf(false) }

    // Tapping the lyrics box shrinks the cover into the corner and gives the lyrics the rest of the
    // screen. Reset whenever the incoming track has no lyrics — there'd be nothing to read.
    var lyricsExpanded by remember { mutableStateOf(false) }
    val lyrics = (lyricsState as? LyricsState.Available)?.lyrics
    LaunchedEffect(lyrics == null) { if (lyrics == null) lyricsExpanded = false }

    // Drives the whole header morph (cover size and position, metadata placement, top spacing). An
    // Animatable rather than animateFloatAsState because the back gesture below scrubs it directly.
    val morph = remember { Animatable(0f) }
    val morphSpec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    LaunchedEffect(lyricsExpanded) { morph.animateTo(if (lyricsExpanded) 1f else 0f, morphSpec) }

    // First back collapses the lyrics rather than leaving the player: the reverse morph follows the
    // finger, so releasing mid-swipe rewinds it and completing the gesture carries it home.
    PredictiveBackHandler(enabled = lyricsExpanded) { backEvents ->
        try {
            backEvents.collect { event -> morph.snapTo(1f - event.progress) }
            lyricsExpanded = false // The LaunchedEffect above settles the remaining distance to 0.
        } catch (cancelled: CancellationException) {
            morph.animateTo(1f, morphSpec)
            throw cancelled
        }
    }

    val headerFraction = morph.value
    val compactHeader = headerFraction > 0.5f

    AlbumTheme(artworkUrl = state.artworkUri) {
    // Container transform: this whole screen grows out of (and collapses back into) the mini player
    // bar, with the cover riding on top as a shared element.
    Box(modifier = Modifier.nowPlayingContainerTransform()) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { state.source?.let { PlayingFrom(it, onClick = { onNavigateToSource(it) }) } },
                navigationIcon = {
                    IconButton(onClick = onCollapse) {
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Collapse")
                    }
                },
                actions = {
                    if (state.hasMedia && capabilities.ratings) {
                        RatingButton(rating = rating, onRate = viewModel::setRating)
                    }
                    if (state.hasMedia) {
                        FavoriteToggleButton(favorite = isFavorite, onToggle = { viewModel.toggleFavorite() })
                    }
                    IconButton(onClick = { showQueue = true }) {
                        Icon(Icons.AutoMirrored.Filled.PlaylistPlay, contentDescription = "Queue")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = "Settings")
                    }
                },
            )
        },
    ) { padding ->
            Column(
                // Horizontal padding is applied per child rather than here, so the cover can run
                // closer to the edges than the controls do when there is no lyrics box.
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Everything above the seek bar, measured as one region so the cover can be capped
                // against its height rather than swallowing it.
                NowPlayingBody(
                    state = state,
                    qualityLabel = qualityLabel,
                    appliedGain = appliedGain,
                    lyrics = lyrics,
                    progress = viewModel.progress,
                    headerFraction = headerFraction,
                    lyricsExpanded = lyricsExpanded,
                    onToggleLyrics = { lyricsExpanded = !lyricsExpanded },
                    onNavigateToAlbum = onNavigateToAlbum,
                    onNavigateToArtist = onNavigateToArtist,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )

                // Collects the position flow internally so only the seek bar recomposes as it advances.
                Column(modifier = Modifier.padding(horizontal = PLAYER_PADDING)) {
                    PlayerSeekBar(
                        progress = viewModel.progress,
                        downloadFraction = viewModel.downloadFraction,
                        isPlaying = state.isPlaying,
                        onSeek = viewModel::seekTo,
                    )
                }

                Spacer(Modifier.height(24.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PLAYER_PADDING),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    // Shuffle toggle — tinted when enabled.
                    IconButton(onClick = viewModel::toggleShuffle, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.Filled.Shuffle,
                            contentDescription = if (state.shuffleEnabled) "Shuffle on" else "Shuffle off",
                            tint = if (state.shuffleEnabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    SkipButton(
                        icon = Icons.Filled.SkipPrevious,
                        contentDescription = "Previous",
                        onClick = viewModel::previous,
                    )
                    FilledIconButton(onClick = viewModel::togglePlayPause, modifier = Modifier.size(72.dp)) {
                        PlayPauseButtonContent(
                            isPlaying = state.isPlaying,
                            isBuffering = state.isBuffering,
                            size = 40.dp,
                        )
                    }
                    SkipButton(
                        icon = Icons.Filled.SkipNext,
                        contentDescription = "Next",
                        onClick = viewModel::next,
                    )
                    // Repeat toggle — off / all / one, tinted when active.
                    IconButton(onClick = viewModel::cycleRepeat, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = if (state.repeatMode == RepeatMode.ONE) {
                                Icons.Filled.RepeatOne
                            } else {
                                Icons.Filled.Repeat
                            },
                            contentDescription = "Repeat ${state.repeatMode.name.lowercase()}",
                            tint = if (state.repeatMode == RepeatMode.OFF) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
            }
        }

        if (showQueue) {
            // Start hidden and allow only Hidden/Expanded — the replacement for the old
            // skipPartiallyExpanded = true (no half-open detent for the queue sheet).
            val sheetState = rememberBottomSheetState(
                initialValue = SheetValue.Hidden,
                enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
            )
            ModalBottomSheet(
                onDismissRequest = { showQueue = false },
                sheetState = sheetState,
            ) {
                QueueSheet(
                    queue = queue,
                    onPlay = {
                        viewModel.playIndex(it)
                        showQueue = false
                    },
                    onRemove = viewModel::removeFromQueue,
                )
            }
        }
    }
    }
}


/**
 * Everything between the top bar and the seek bar: the cover, the track metadata and — when the
 * track has them — the lyrics.
 *
 * Measured as one region so the cover can be capped against its height. [headerFraction] runs the
 * morph from "cover above centred metadata" to "corner thumbnail beside it"; see [NowPlayingHeader].
 */
/**
 * "Playing from album · <name>" in the top bar: where the queue was started, tappable to go back to it.
 */
@Composable
private fun PlayingFrom(source: QueueSource, onClick: () -> Unit) {
    val kind = when (source.type) {
        QueueSourceType.ALBUM -> "album"
        QueueSourceType.PLAYLIST -> "playlist"
        QueueSourceType.ARTIST -> "artist mix"
        QueueSourceType.FOLDER -> "folder"
        QueueSourceType.RADIO -> "song radio"
    }
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = source.type != QueueSourceType.RADIO, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(
            text = "Playing from $kind".uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        if (source.name.isNotBlank()) {
            Text(
                text = source.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Previous/next transport button. Tapping has no visible state change of its own, so the icon
 * snaps to the theme's primary colour (album-derived when dynamic album theming is on) and fades
 * back to the default content colour as tap feedback.
 *
 * Deliberately not an [IconButton]: its ripple ran a second, bounded-circle animation over the same
 * frames as the tint fade — two overlapping effects that visibly fought each other, and one more
 * thing animating while the main thread is busy starting the new track. The colour flash is the
 * only feedback here, so indication is off and the click sits on a plain box.
 */
@Composable
private fun SkipButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    var taps by remember { mutableIntStateOf(0) }
    var lit by remember { mutableStateOf(false) }
    LaunchedEffect(taps) {
        if (taps > 0) {
            lit = true
            delay(90)
            lit = false
        }
    }
    val tint by animateColorAsState(
        targetValue = if (lit) MaterialTheme.colorScheme.primary else LocalContentColor.current,
        // Light up instantly, then ease back out.
        animationSpec = if (lit) tween(0) else tween(durationMillis = 800),
        label = "skipTint",
    )
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = {
                    taps++
                    onClick()
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(40.dp),
        )
    }
}

@Composable
private fun NowPlayingBody(
    state: PlaybackUiState,
    qualityLabel: String?,
    appliedGain: AppliedGain?,
    lyrics: Lyrics?,
    progress: StateFlow<PlaybackProgress>,
    headerFraction: Float,
    lyricsExpanded: Boolean,
    onToggleLyrics: () -> Unit,
    onNavigateToAlbum: (albumId: String, albumName: String, artworkUrl: String?) -> Unit,
    onNavigateToArtist: (artistId: String, artistName: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val compactHeader = headerFraction > 0.5f
    BoxWithConstraints(modifier = modifier) {
        // A full-width square cover leaves the lyrics a sliver on most phones, so when there
        // are lyrics to read the cover gives up half the region for them.
        val maxArtSize = if (lyrics != null) maxHeight * COVER_SHARE_WITH_LYRICS else Dp.Unspecified

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // With no lyrics on screen the cover sits centred in the region, as before. With
            // lyrics it rides near the top, and collapses right up to it once they're expanded.
            Spacer(Modifier.weight(lerp(if (lyrics != null) 0.06f else 1f, 0.02f, headerFraction)))

            NowPlayingHeader(
                fraction = headerFraction,
                // Width is what limits the cover on a phone, not height — so with no lyrics box to
                // make room for, letting it run closer to the screen edges is what makes it bigger.
                // The controls below keep the wider padding either way.
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (lyrics != null) PLAYER_PADDING else COVER_PADDING_NO_LYRICS),
                maxArtSize = maxArtSize,
                art = {
                    ArtworkImage(
                        url = state.artworkUri,
                        contentDescription = state.title,
                        modifier = Modifier
                            .fillMaxSize()
                            .sharedElementArt(NOW_PLAYING_ART_KEY),
                        // A 28dp radius reads as a lozenge once the cover is thumbnail-sized, so
                        // tighten the corners as it shrinks.
                        shape = RoundedCornerShape(lerp(28.dp, 12.dp, headerFraction)),
                    )
                },
                metadata = {
                    Column(
                        horizontalAlignment = if (compactHeader) Alignment.Start else Alignment.CenterHorizontally,
                        // The header runs wide so the cover can; the text stays at the normal inset.
                        modifier = Modifier.padding(
                            horizontal = if (lyrics != null) 0.dp else PLAYER_PADDING - COVER_PADDING_NO_LYRICS,
                        ),
                    ) {
                        val textAlign = if (compactHeader) TextAlign.Start else TextAlign.Center
                        // Track title and album both jump to the album detail screen; artist jumps to the
                        // artist detail screen. Each is tappable only when the id is known.
                        val albumTarget = state.albumId
                        Text(
                            text = state.title,
                            style = if (compactHeader) {
                                MaterialTheme.typography.titleLargeEmphasized
                            } else {
                                MaterialTheme.typography.headlineSmallEmphasized
                            },
                            textAlign = textAlign,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickableTo(
                                enabled = albumTarget != null,
                                onClick = {
                                    albumTarget?.let {
                                        onNavigateToAlbum(it, state.album.orEmpty(), state.artworkUri)
                                    }
                                },
                            ),
                        )
                        state.album?.takeIf { it.isNotBlank() }?.let { album ->
                            Text(
                                text = album,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = textAlign,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .clickableTo(
                                        enabled = albumTarget != null,
                                        onClick = {
                                            albumTarget?.let { onNavigateToAlbum(it, album, state.artworkUri) }
                                        },
                                    ),
                            )
                        }
                        val artistTarget = state.artistId
                        Text(
                            text = state.artist,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = textAlign,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .clickableTo(
                                    enabled = artistTarget != null,
                                    onClick = { artistTarget?.let { onNavigateToArtist(it, state.artist) } },
                                ),
                        )
                        // Quality and source are detail for browsing, not for reading along —
                        // they fold away to leave the lyrics as much room as possible.
                        AnimatedVisibility(
                            visible = !compactHeader,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically(),
                        ) {
                            // Tapping the quality/source lines opens the full track info.
                            val showInfo = LocalItemInfo.current
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.clickableTo(
                                    enabled = showInfo != null && state.trackId != null,
                                    onClick = {
                                        state.trackId?.let {
                                            showInfo?.invoke(InfoTarget(it, ItemKind.TRACK, state.title, state.artworkUri))
                                        }
                                    },
                                ),
                            ) {
                                // File quality: original details, "original → transcoded" when streaming
                                // transcode is on, or just the transcoded format when playing a
                                // downloaded transcoded file.
                                qualityLabel?.let {
                                    Text(
                                        text = it,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(top = 6.dp),
                                    )
                                }
                                // Source: playing from a local download vs streaming from the server.
                                if (state.hasMedia) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(top = 4.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (state.isLocal) {
                                                Icons.Filled.Save
                                            } else {
                                                Icons.Filled.CloudQueue
                                            },
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = buildString {
                                                append(if (state.isLocal) "Downloaded" else "Streaming")
                                                // The normalization actually applied to this track.
                                                appliedGain?.let { append("  ·  ").append(it.label()) }
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Icon(
                                            imageVector = Icons.Outlined.Info,
                                            contentDescription = "Track info",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
            )

            // The gap the removed colour banner and the tightened cover spacing gave back: with
            // lyrics it's the reading area, without them it's the same empty breathing room the
            // screen has always had above the seek bar.
            if (lyrics != null) {
                Spacer(Modifier.height(12.dp))
                LyricsPanel(
                    lyrics = lyrics,
                    progress = progress,
                    isPlaying = state.isPlaying,
                    expanded = lyricsExpanded,
                    onToggleExpanded = onToggleLyrics,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PLAYER_PADDING)
                        .weight(1f),
                )
                Spacer(Modifier.height(4.dp))
            } else {
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun QueueSheet(
    queue: List<QueueItem>,
    onPlay: (Int) -> Unit,
    onRemove: (Int) -> Unit,
) {
    Text(
        text = "Up next",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
    )
    LazyColumn {
        items(queue, key = { "${it.index}-${it.id}" }) { item ->
            ListItem(
                modifier = Modifier.clickable { onPlay(item.index) },
                colors = if (item.isCurrent) {
                    ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                } else {
                    ListItemDefaults.colors()
                },
                leadingContent = {
                    ArtworkImage(
                        url = item.artworkUri,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        shape = MaterialTheme.shapes.small,
                    )
                },
                supportingContent = if (item.artist.isNotEmpty()) {
                    { Text(item.artist, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                } else {
                    null
                },
                trailingContent = {
                    IconButton(onClick = { onRemove(item.index) }) {
                        Icon(Icons.Filled.Close, contentDescription = "Remove from queue")
                    }
                },
            ) {
                Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * Seek bar + elapsed/total labels. Collects [progress] locally so it is the only thing that
 * recomposes as playback advances (~2 Hz), keeping the rest of the player screen stable.
 */
@Composable
private fun PlayerSeekBar(
    progress: StateFlow<PlaybackProgress>,
    downloadFraction: StateFlow<Float?>,
    isPlaying: Boolean,
    onSeek: (Long) -> Unit,
) {
    val p by progress.collectAsStateWithLifecycle()
    val downloaded by downloadFraction.collectAsStateWithLifecycle()
    // While dragging, the thumb follows the finger. After release we keep showing the seeked
    // position (holding scrubFraction) until playback actually reaches it, so the bar never snaps
    // back to the old position in the gap before the player reports the new one.
    var scrubFraction by remember { mutableStateOf<Float?>(null) }
    var isScrubbing by remember { mutableStateOf(false) }

    val liveFraction = if (p.durationMs > 0) {
        (p.positionMs.toFloat() / p.durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    val displayFraction = scrubFraction ?: liveFraction

    // Once the seek is committed, hand control back to the live position as soon as it catches up.
    LaunchedEffect(isScrubbing, p.positionMs) {
        val target = scrubFraction ?: return@LaunchedEffect
        if (!isScrubbing && abs(liveFraction - target) < 0.01f) {
            scrubFraction = null
        }
    }
    // Safety net: if playback never quite reaches the target (e.g. a non-seekable stream), release
    // the held value after a short grace period instead of freezing the thumb.
    LaunchedEffect(isScrubbing) {
        if (!isScrubbing && scrubFraction != null) {
            delay(SEEK_SETTLE_GRACE_MS)
            scrubFraction = null
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val bubbleWidth = 56.dp
        val maxOffset = maxWidth - bubbleWidth
        val bubbleOffset = (maxOffset * displayFraction).coerceIn(0.dp, maxOffset)
        // Floating time tag that tracks the thumb while the user is holding the bar.
        if (isScrubbing) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = bubbleOffset)
                    .width(bubbleWidth),
            ) {
                Text(
                    text = formatTime((displayFraction * p.durationMs).toLong()),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                )
            }
        }
        Slider(
            value = displayFraction,
            onValueChange = {
                scrubFraction = it
                isScrubbing = true
            },
            onValueChangeFinished = {
                scrubFraction?.let { fraction -> onSeek((fraction * p.durationMs).toLong()) }
                isScrubbing = false
            },
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomStart)
                .padding(top = 28.dp),
            track = { sliderState ->
                WavySliderTrack(sliderState, downloaded, isPlaying, isScrubbing)
            },
        )
    }
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = formatTime((displayFraction * p.durationMs).toLong()),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = formatTime(p.durationMs),
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

/**
 * Makes a now-playing metadata line tappable (rounded ripple) only when a navigation target is
 * known; otherwise it stays plain text with no click affordance.
 */
@Composable
private fun Modifier.clickableTo(enabled: Boolean, onClick: () -> Unit): Modifier =
    if (enabled) {
        then(
            Modifier
                .clip(MaterialTheme.shapes.small)
                .clickable(onClick = onClick)
                .padding(horizontal = 8.dp, vertical = 2.dp),
        )
    } else {
        this
    }

/**
 * Share of the space above the seek bar the cover may take when the track has lyrics. The rest
 * carries the title/artist and the lyrics box — at half the region the box holds three or four
 * lines, enough to read along rather than just hint that lyrics exist.
 */
private const val COVER_SHARE_WITH_LYRICS = 0.5f

/** Side padding for the player's content: metadata, the lyrics box, the seek bar and the controls. */
private val PLAYER_PADDING = 24.dp

/** Tighter side padding for the cover alone when no lyrics box is competing for the space. */
private val COVER_PADDING_NO_LYRICS = 8.dp

private const val SEEK_SETTLE_GRACE_MS = 1_000L

/** e.g. "Album gain −8.8 dB", with the pre-amp appended when it isn't zero. */
private fun AppliedGain.label(): String {
    val base = when (source) {
        GainSource.OFF -> return "ReplayGain off"
        GainSource.TRACK -> "Track gain %+.1f dB".format(gainDb ?: 0f)
        GainSource.ALBUM -> "Album gain %+.1f dB".format(gainDb ?: 0f)
        GainSource.NONE -> "No ReplayGain data"
    }
    return if (preampDb != 0f) "$base, pre-amp %+.1f dB".format(preampDb) else base
}

private fun formatTime(ms: Long): String {
    if (ms <= 0) return "0:00"
    val totalSeconds = ms / 1000
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}
