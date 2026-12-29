package pt.aguiarvieira.jellymusic.ui.feature.detail

import androidx.compose.ui.platform.LocalContext

import android.widget.Toast

import androidx.compose.foundation.lazy.grid.GridItemSpan

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import pt.aguiarvieira.jellymusic.domain.model.Album
import pt.aguiarvieira.jellymusic.domain.model.Track
import pt.aguiarvieira.jellymusic.domain.model.TrackDownloadStatus
import pt.aguiarvieira.jellymusic.ui.common.ContentState
import pt.aguiarvieira.jellymusic.ui.components.AlbumCard
import pt.aguiarvieira.jellymusic.ui.components.AlbumCardSkeleton
import pt.aguiarvieira.jellymusic.ui.components.ArtworkImage
import pt.aguiarvieira.jellymusic.ui.components.AlbumDetailSkeleton
import pt.aguiarvieira.jellymusic.ui.components.GridSkeleton
import pt.aguiarvieira.jellymusic.ui.components.albumArtSharedKey
import pt.aguiarvieira.jellymusic.ui.components.albumContainerTransform
import pt.aguiarvieira.jellymusic.ui.components.playlistArtSharedKey
import pt.aguiarvieira.jellymusic.ui.components.LocalPlaylistCollages
import pt.aguiarvieira.jellymusic.domain.playlist.PlaylistCollageLoader
import kotlinx.coroutines.flow.MutableStateFlow
import pt.aguiarvieira.jellymusic.ui.components.containerChrome
import pt.aguiarvieira.jellymusic.ui.components.playlistContainerTransform
import pt.aguiarvieira.jellymusic.ui.components.sharedElementArt
import pt.aguiarvieira.jellymusic.ui.components.FavoriteMarker
import pt.aguiarvieira.jellymusic.ui.components.FavoriteToggleButton
import pt.aguiarvieira.jellymusic.ui.components.RatingButton
import pt.aguiarvieira.jellymusic.ui.components.TrackListDetailSkeleton
import pt.aguiarvieira.jellymusic.ui.components.TrackRow
import pt.aguiarvieira.jellymusic.ui.components.TrackMenu
import pt.aguiarvieira.jellymusic.ui.components.trackHasMenu
import androidx.compose.ui.draw.clip
import pt.aguiarvieira.jellymusic.ui.components.bottomInset
import pt.aguiarvieira.jellymusic.ui.components.trackMetaLine
import pt.aguiarvieira.jellymusic.ui.components.withoutBottom
import pt.aguiarvieira.jellymusic.ui.feature.downloads.DownloadDialogs
import pt.aguiarvieira.jellymusic.ui.feature.downloads.DownloadTarget
import pt.aguiarvieira.jellymusic.ui.feature.downloads.DownloadsViewModel
import pt.aguiarvieira.jellymusic.ui.feature.downloads.TrackDownloadBar
import pt.aguiarvieira.jellymusic.ui.feature.downloads.TrackDownloadIndicator
import pt.aguiarvieira.jellymusic.ui.components.LocalNowPlaying
import pt.aguiarvieira.jellymusic.ui.components.NowPlayingBars
import pt.aguiarvieira.jellymusic.ui.components.SourcePlayButton
import pt.aguiarvieira.jellymusic.domain.model.QueueSource
import pt.aguiarvieira.jellymusic.domain.model.QueueSourceType
import pt.aguiarvieira.jellymusic.ui.feature.player.MiniPlayer
import pt.aguiarvieira.jellymusic.ui.feature.player.PlaybackViewModel
import pt.aguiarvieira.jellymusic.ui.feature.info.ItemInfoButton
import pt.aguiarvieira.jellymusic.ui.feature.info.LocalItemInfo
import pt.aguiarvieira.jellymusic.ui.feature.playlists.LocalAddToPlaylist
import pt.aguiarvieira.jellymusic.domain.model.InfoTarget
import pt.aguiarvieira.jellymusic.domain.model.ItemKind
import pt.aguiarvieira.jellymusic.ui.components.CoverCollage
import pt.aguiarvieira.jellymusic.domain.playlist.collageCovers
import pt.aguiarvieira.jellymusic.ui.theme.AlbumTheme
import pt.aguiarvieira.jellymusic.ui.theme.ArtworkTheme
import pt.aguiarvieira.jellymusic.ui.theme.rememberArtworkColorScheme

private val MAX_ART_HEIGHT = 340.dp
private const val MIN_ART_FRACTION = 0.25f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumDetailScreen(
    onBack: () -> Unit,
    onArtistClick: (String, String) -> Unit,
    onExpandPlayer: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: AlbumDetailViewModel = hiltViewModel(),
    playbackViewModel: PlaybackViewModel = hiltViewModel(),
    downloadsViewModel: DownloadsViewModel = hiltViewModel(),
) {
    val tracksState by viewModel.tracks.collectAsStateWithLifecycle()
    val isFavorite by viewModel.isFavorite.collectAsStateWithLifecycle()
    val rating by viewModel.rating.collectAsStateWithLifecycle()
    val capabilities by viewModel.capabilities.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val trackStatuses by downloadsViewModel.trackStatuses.collectAsStateWithLifecycle()
    val downloadSettings by downloadsViewModel.downloadSettings.collectAsStateWithLifecycle()
    var pendingDownload by remember { mutableStateOf<DownloadTarget?>(null) }
    // Only the *identity* of the playing track matters here (it tints that track's card), so map it
    // out of the playback state rather than collecting the whole thing — otherwise every transport
    // change (play/pause, buffering) would recompose this screen.
    val playingTrackId by remember(playbackViewModel) {
        playbackViewModel.state.map { it.trackId }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = null)

    DownloadDialogs(
        target = pendingDownload,
        downloadSettings = downloadSettings,
        isMetered = downloadsViewModel::isMetered,
        onConfirm = { target, transcode ->
            if (target is DownloadTarget.TrackItem) {
                downloadsViewModel.downloadTrack(target.track, transcode)
            }
            pendingDownload = null
        },
        onDismiss = { pendingDownload = null },
    )

    // Retint the album screen to its cover once tracks (and their artwork) have loaded. The artwork
    // URL carries the album's Jellyfin image tag, so a pull-to-refresh that picks up a re-tagged
    // cover yields a new URL — Coil fetches it and the theme reseeds off the new colours.
    // Prefer the loaded track artwork (picks up server-side cover changes on refresh); fall back to
    // the URL handed in via the route so the hero — and the shared-element landing spot — exists from
    // the first frame, before tracks load.
    val loadedArt = (tracksState as? ContentState.Data)?.value?.firstOrNull()?.artworkUrl
    val heroArt = loadedArt ?: viewModel.heroArtworkUrl
    val albumSource = remember(viewModel) {
        QueueSource(QueueSourceType.ALBUM, viewModel.albumId, viewModel.title)
    }
    AlbumTheme(artworkUrl = heroArt) {
    Scaffold(
        // Transparent so the Scaffold draws no opaque fill of its own: without this it defaults to an
        // opaque colorScheme.background behind everything, which — being part of the destination root —
        // is what predictive back scaled down as a lingering frame, underneath (and independent of)
        // the fastExitFade backdrop. With it transparent, the backdrop below is the only fill and its
        // fade actually reveals the browse grid.
        containerColor = Color.Transparent,
        // Must be set explicitly *because* the container is transparent. Scaffold defaults its
        // contentColor to contentColorFor(containerColor), which has no match for Transparent and so
        // falls back to the ambient LocalContentColor — and nothing in this app wraps the root in a
        // Surface, so that ambient value is still Compose's default of Color.Black. Any Text here
        // without an explicit colour (the album title in AlbumHeader) then rendered black-on-dark in
        // dark mode. The body's backdrop below is colorScheme.surface, so onSurface is its pair.
        contentColor = MaterialTheme.colorScheme.onSurface,
        // (1) No album name in the header — keeps space for the Settings action.
        topBar = {
            // Scaffold chrome, outside the container transform: it fades in over the growing body
            // and clears the moment the screen starts leaving. See containerChrome.
            TopAppBar(
                modifier = Modifier.containerChrome(),
                title = {},
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (capabilities.ratings) RatingButton(rating = rating, onRate = viewModel::setRating)
                    FavoriteToggleButton(favorite = isFavorite, onToggle = { viewModel.toggleFavorite() })
                    ItemInfoButton(InfoTarget(viewModel.albumId, ItemKind.ALBUM, viewModel.title, heroArt))
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = "Settings")
                    }
                },
            )
        },
        // The mini player bar stays outside the album's container transform (below), so it can run its
        // own now-playing container transform into the full player without the two fighting.
        bottomBar = { MiniPlayer(onExpand = onExpandPlayer) },
    ) { padding ->
        // Container transform scoped to the album body: it grows out of the tapped grid card (and
        // back) while the top bar and mini player — Scaffold chrome outside it — stay put.
        Box(modifier = Modifier.fillMaxSize().albumContainerTransform(viewModel.albumId, fullScreen = true)) {
            // The list backdrop (the surface seen behind/between the track and disc cards) is part of
            // the container: it grows out of the card and shrinks back into it, crossfading with it.
            // Full-size, behind the scaffold chrome too.
            Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface))
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = viewModel::refresh,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding.withoutBottom()),
            ) {
                when (val state = tracksState) {
                    // Hero (lands the shared element) + header/track skeletons where they'll land.
                    ContentState.Loading -> Column(modifier = Modifier.fillMaxSize()) {
                        AlbumHeroArt(
                            url = heroArt,
                            title = viewModel.title,
                            albumId = viewModel.albumId,
                            modifier = Modifier.fillMaxWidth().height(MAX_ART_HEIGHT),
                        )
                        AlbumDetailSkeleton()
                    }
                    is ContentState.Error -> AlbumHeroStatus(heroArt, viewModel.albumId, viewModel.title) {
                        Text(state.message, color = MaterialTheme.colorScheme.error)
                    }

                    is ContentState.Data -> AlbumTrackList(
                        title = viewModel.title,
                        contentPadding = padding.bottomInset(),
                        albumId = viewModel.albumId,
                        tracks = state.value,
                        heroArtworkUrl = heroArt,
                        playingTrackId = playingTrackId,
                        onPlay = { list, index -> playbackViewModel.play(list, index, albumSource) },
                        onShufflePlay = { playbackViewModel.playShuffled(it, albumSource) },
                        onTogglePlayback = playbackViewModel::togglePlayPause,
                        trackStatuses = trackStatuses,
                        onRequestDownload = { pendingDownload = DownloadTarget.TrackItem(it) },
                        onRemoveTrack = downloadsViewModel::removeTrack,
                        onToggleTrackFavorite = viewModel::toggleTrackFavorite,
                        onArtistClick = onArtistClick,
                    )
                }
            }
        }
    }
    }
}

/** Album track list with a collapsing hero image (shrinks to 25% on scroll, then scrolls away). */
@Composable
private fun AlbumTrackList(
    title: String,
    contentPadding: PaddingValues,
    albumId: String,
    tracks: List<Track>,
    heroArtworkUrl: String?,
    /** Id of the track playing right now (from any screen), tinted tertiary in the list. */
    playingTrackId: String?,
    onPlay: (List<Track>, Int) -> Unit,
    onShufflePlay: (List<Track>) -> Unit,
    onTogglePlayback: () -> Unit,
    trackStatuses: Map<String, TrackDownloadStatus>,
    onRequestDownload: (Track) -> Unit,
    onRemoveTrack: (String) -> Unit,
    onToggleTrackFavorite: (Track) -> Unit,
    onArtistClick: (String, String) -> Unit,
) {
    val goToArtist: (Track) -> Unit = { t -> t.artistId?.let { onArtistClick(it, t.artist.orEmpty()) } }
    // The album artist when the server names one (so a compilation shows "Various Artists", not
    // track 1's singer); otherwise the first track's artist, as before.
    val first = tracks.firstOrNull()
    val headerArtist = first?.albumArtist ?: first?.artist
    val headerArtistId = if (first?.albumArtist != null) first.albumArtistId else first?.artistId
    val density = LocalDensity.current
    val maxArtPx = with(density) { MAX_ART_HEIGHT.toPx() }
    val minArtPx = maxArtPx * MIN_ART_FRACTION
    var artHeightPx by remember { mutableFloatStateOf(maxArtPx) }

    // (4) Scroll shrinks the art (consuming the scroll) until it hits the min; only then does the
    // list scroll and carry the shrunk art off the top.
    val collapseConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                if (delta < 0f) {
                    val newHeight = (artHeightPx + delta).coerceIn(minArtPx, maxArtPx)
                    val consumed = newHeight - artHeightPx
                    artHeightPx = newHeight
                    return Offset(0f, consumed)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                val delta = available.y
                if (delta > 0f) {
                    val newHeight = (artHeightPx + delta).coerceIn(minArtPx, maxArtPx)
                    val used = newHeight - artHeightPx
                    artHeightPx = newHeight
                    return Offset(0f, used)
                }
                return Offset.Zero
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(collapseConnection),
        contentPadding = contentPadding,
    ) {
        item(key = "art") {
            AlbumHeroArt(
                url = heroArtworkUrl,
                title = title,
                albumId = albumId,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(with(density) { artHeightPx.toDp() }),
            )
        }
        // Pins to the top once the art has scrolled away; the track list scrolls beneath it.
        stickyHeader(key = "header") {
            AlbumHeader(
                title = title,
                albumId = albumId,
                artist = headerArtist,
                onArtistClick = headerArtistId?.let { id -> { onArtistClick(id, headerArtist.orEmpty()) } },
                trackCount = tracks.size,
                onPlay = { onPlay(tracks, 0) },
                onShuffle = { onShufflePlay(tracks) },
                onTogglePlayback = onTogglePlayback,
            )
        }
        val multiDisc = tracks.mapNotNull { it.discNumber }.distinct().size > 1
        if (multiDisc) {
            // Each disc is a low-elevation container card; its track cards sit raised on top.
            var start = 0
            val sections = tracks.groupBy { it.discNumber ?: 1 }.map { (disc, discTracks) ->
                DiscSection(disc, discTracks, start).also { start += discTracks.size }
            }
            items(sections, key = { "disc-${it.disc}" }) { section ->
                DiscCard(
                    section = section,
                    allTracks = tracks,
                    trackStatuses = trackStatuses,
                    playingTrackId = playingTrackId,
                    onPlay = onPlay,
                    onRequestDownload = onRequestDownload,
                    onRemoveTrack = onRemoveTrack,
                    onToggleTrackFavorite = onToggleTrackFavorite,
                    onGoToArtist = goToArtist,
                )
            }
        } else {
            itemsIndexed(tracks, key = { _, t -> t.id }) { index, track ->
                TrackCard(
                    track = track,
                    onClick = { onPlay(tracks, index) },
                    downloadStatus = trackStatuses[track.id],
                    onDownload = { onRequestDownload(track) },
                    onRemoveLocal = { onRemoveTrack(track.id) },
                    onToggleFavorite = { onToggleTrackFavorite(track) },
                    onGoToArtist = goToArtist,
                    playing = track.id == playingTrackId,
                )
            }
        }
    }
}

/**
 * The album cover as a shared element, keyed on the album so it morphs to/from the matching grid
 * card. [ContentScale.Fit] lets it shrink with the collapsing frame instead of clipping.
 */
@Composable
private fun AlbumHeroArt(url: String?, title: String, albumId: String, modifier: Modifier) {
    ArtworkImage(
        url = url,
        contentDescription = title,
        modifier = modifier.sharedElementArt(albumArtSharedKey(albumId)),
        shape = RectangleShape,
        contentScale = ContentScale.Fit,
    )
}

/**
 * Loading/error placeholder that still renders the hero on top, so the shared-element transition has
 * a landing spot the instant the screen appears (tracks — and thus the full list — arrive later).
 */
@Composable
private fun AlbumHeroStatus(
    heroArtworkUrl: String?,
    albumId: String,
    title: String,
    content: @Composable () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        AlbumHeroArt(
            url = heroArtworkUrl,
            title = title,
            albumId = albumId,
            modifier = Modifier.fillMaxWidth().height(MAX_ART_HEIGHT),
        )
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
    }
}

/** A disc and its tracks, plus the tracks' starting position in the full album list. */
private data class DiscSection(val disc: Int, val tracks: List<Track>, val startIndex: Int)

@Composable
private fun DiscCard(
    section: DiscSection,
    allTracks: List<Track>,
    trackStatuses: Map<String, TrackDownloadStatus>,
    playingTrackId: String?,
    onPlay: (List<Track>, Int) -> Unit,
    onRequestDownload: (Track) -> Unit,
    onRemoveTrack: (String) -> Unit,
    onToggleTrackFavorite: (Track) -> Unit,
    onGoToArtist: (Track) -> Unit,
) {
    // Neutral tonal ladder: surface (page) < surfaceContainerLow (disc) < surfaceContainerHigh
    // (track). The disc reads as a distinct surface beneath its raised track cards.
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Text(
            text = "Disc ${section.disc}",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 2.dp),
        )
        section.tracks.forEachIndexed { i, track ->
            TrackCard(
                track = track,
                onClick = { onPlay(allTracks, section.startIndex + i) },
                downloadStatus = trackStatuses[track.id],
                onDownload = { onRequestDownload(track) },
                onRemoveLocal = { onRemoveTrack(track.id) },
                onToggleFavorite = { onToggleTrackFavorite(track) },
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                onGoToArtist = onGoToArtist,
                playing = track.id == playingTrackId,
            )
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun AlbumHeader(
    title: String,
    albumId: String,
    artist: String?,
    /** Opens the artist's page; null when the artist isn't known to the server. */
    onArtistClick: (() -> Unit)?,
    trackCount: Int,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onTogglePlayback: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmallEmphasized,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        // (2) Album artist — smaller than the title, larger than track rows.
        if (!artist.isNullOrEmpty()) {
            Text(
                text = artist,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(top = 4.dp)
                    .clip(MaterialTheme.shapes.small)
                    .then(if (onArtistClick != null) Modifier.clickable(onClick = onArtistClick) else Modifier)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        // (5) Play (enqueue + play) and Shuffle (enqueue in order with shuffle mode on). While this
        // album is the queue, Play becomes Pause/Resume rather than restarting it.
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SourcePlayButton(
                type = QueueSourceType.ALBUM,
                id = albumId,
                onPlay = onPlay,
                onTogglePlayback = onTogglePlayback,
            )
            FilledTonalButton(onClick = onShuffle) {
                Icon(Icons.Filled.Shuffle, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Shuffle")
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "$trackCount tracks",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    // Bottom shade (album-tinted) marking where the pinned header ends and the list begins.
    Box(
        Modifier
            .fillMaxWidth()
            .height(8.dp)
            .background(
                Brush.verticalGradient(
                    listOf(MaterialTheme.colorScheme.primary.copy(alpha = 0.20f), Color.Transparent),
                ),
            ),
    )
    }
}

/** (3) Each track in an M3 filled card with a small (non-pill) corner radius. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrackCard(
    track: Track,
    onClick: () -> Unit,
    downloadStatus: TrackDownloadStatus? = null,
    onDownload: (() -> Unit)? = null,
    onRemoveLocal: (() -> Unit)? = null,
    onToggleFavorite: (() -> Unit)? = null,
    onGoToArtist: ((Track) -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    playing: Boolean = false,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val hasMenu = trackHasMenu(
        track, onToggleFavorite, onDownload, onRemoveLocal, null, onGoToArtist,
        extraActions = LocalItemInfo.current != null || LocalAddToPlaylist.current != null,
    )

    // The playing track wears the album's tertiary accent (AlbumTheme derives it from the cover), so
    // it stands out from the neutral tonal ladder the other cards sit on. Animated so it slides into
    // place when the track changes rather than popping.
    val container by animateColorAsState(
        targetValue = if (playing) MaterialTheme.colorScheme.tertiaryContainer else containerColor,
        label = "trackCardContainer",
    )
    val onContainer = if (playing) {
        MaterialTheme.colorScheme.onTertiaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    // Secondary lines (artist, codec/ReplayGain, duration) — muted against whichever container wins.
    val onContainerVariant = if (playing) {
        MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.75f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = if (hasMenu) ({ menuOpen = true }) else null,
                ),
            shape = RoundedCornerShape(8.dp),
            colors = CardDefaults.cardColors(containerColor = container, contentColor = onContainer),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.width(28.dp), contentAlignment = Alignment.Center) {
                        if (playing) {
                            NowPlayingBars(playing = LocalNowPlaying.current.isPlaying, color = onContainer)
                        } else {
                            Text(
                                text = track.trackNumber?.toString() ?: "•",
                                style = MaterialTheme.typography.bodyMedium,
                                color = onContainerVariant,
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.name,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        track.artist?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodySmall,
                                color = onContainerVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        // Upstream codec + local download format + ReplayGain.
                        trackMetaLine(track, downloadStatus)?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.labelSmall,
                                color = onContainerVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    // Download state sits above the duration.
                    Column(horizontalAlignment = Alignment.End) {
                        TrackDownloadIndicator(downloadStatus)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FavoriteMarker(favorite = track.isFavorite, size = 16.dp)
                            track.durationMs?.let { ms ->
                                Text(
                                    text = formatDuration(ms),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = onContainerVariant,
                                    modifier = Modifier.padding(start = 6.dp),
                                )
                            }
                        }
                    }
                }
                TrackDownloadBar(
                    status = downloadStatus,
                    modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 8.dp),
                )
            }
        }

        TrackMenu(
            expanded = menuOpen,
            onDismiss = { menuOpen = false },
            track = track,
            downloadStatus = downloadStatus,
            onToggleFavorite = onToggleFavorite,
            onDownload = onDownload,
            onRemoveLocal = onRemoveLocal,
            // Already on the album, so only the artist (differs per track on compilations).
            onGoToAlbum = null,
            onGoToArtist = onGoToArtist,
        )
    }
}

private fun formatDuration(ms: Long): String {
    val totalSeconds = ms / 1000
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

@Composable
fun PlaylistDetailScreen(
    onBack: () -> Unit,
    onAlbumClick: (String, String, String?) -> Unit,
    onArtistClick: (String, String) -> Unit,
    onExpandPlayer: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: PlaylistDetailViewModel = hiltViewModel(),
    playbackViewModel: PlaybackViewModel = hiltViewModel(),
    downloadsViewModel: DownloadsViewModel = hiltViewModel(),
) {
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val isFavorite by viewModel.isFavorite.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val canEdit by viewModel.canEdit.collectAsStateWithLifecycle()
    val trackStatuses by downloadsViewModel.trackStatuses.collectAsStateWithLifecycle()
    val downloadSettings by downloadsViewModel.downloadSettings.collectAsStateWithLifecycle()
    var pendingDownload by remember { mutableStateOf<DownloadTarget?>(null) }
    val playlistSource = remember(viewModel) {
        QueueSource(QueueSourceType.PLAYLIST, viewModel.playlistId, viewModel.title)
    }
    // Same as the album screen: only the playing track's identity matters here (it tints that row).
    val playingTrackId by remember(playbackViewModel) {
        playbackViewModel.state.map { it.trackId }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = null)
    // The hero shows what the playlist's card shows, so the cover can fly from card to hero (shared
    // element) from the first frame: the server's own image when it has one; otherwise the mosaic
    // of the loaded songs, or — until they load — the mosaic the grid card already built.
    val collageLoader = LocalPlaylistCollages.current
    val noCollages = remember { MutableStateFlow(emptyMap<String, PlaylistCollageLoader.Collage>()) }
    val cardCollages by (collageLoader?.covers ?: noCollages).collectAsStateWithLifecycle()
    val loadedTracks = (tracks as? ContentState.Data)?.value
    val loadedCovers = remember(loadedTracks) { loadedTracks?.let(::collageCovers) }
    val heroCovers = viewModel.heroArtworkUrl?.let(::listOf)
        ?: loadedCovers
        ?: cardCollages[viewModel.playlistId]?.urls.orEmpty()

    DownloadDialogs(
        target = pendingDownload,
        downloadSettings = downloadSettings,
        isMetered = downloadsViewModel::isMetered,
        onConfirm = { target, transcode ->
            if (target is DownloadTarget.TrackItem) {
                downloadsViewModel.downloadTrack(target.track, transcode)
            }
            pendingDownload = null
        },
        onDismiss = { pendingDownload = null },
    )
    TrackListDetail(
        title = viewModel.title,
        heroCovers = heroCovers,
        heroSharedKey = playlistArtSharedKey(viewModel.playlistId),
        containerModifier = Modifier.playlistContainerTransform(viewModel.playlistId, fullScreen = true),
        tracksState = tracks,
        isRefreshing = isRefreshing,
        onRefresh = viewModel::refresh,
        onBack = onBack,
        onExpandPlayer = onExpandPlayer,
        onOpenSettings = onOpenSettings,
        source = playlistSource,
        onPlay = { list, index -> playbackViewModel.play(list, index, playlistSource) },
        onShufflePlay = { playbackViewModel.playShuffled(it, playlistSource) },
        onTogglePlayback = playbackViewModel::togglePlayPause,
        showTrackArtwork = true,
        playingTrackId = playingTrackId,
        trackStatuses = trackStatuses,
        onRequestDownload = { pendingDownload = DownloadTarget.TrackItem(it) },
        onRemoveTrack = downloadsViewModel::removeTrack,
        // Null hides the heart: some servers (Subsonic) can't favourite playlists.
        favorite = isFavorite.takeIf { viewModel.canFavorite },
        onToggleFavorite = { viewModel.toggleFavorite() },
        onToggleTrackFavorite = viewModel::toggleTrackFavorite,
        onGoToAlbum = { t -> t.albumId?.let { onAlbumClick(it, t.album.orEmpty(), t.artworkUrl) } },
        onGoToArtist = { t -> t.artistId?.let { onArtistClick(it, t.artist.orEmpty()) } },
        onRemoveFromPlaylist = if (canEdit) viewModel::removeAt else null,
        infoTarget = InfoTarget(
            viewModel.playlistId, ItemKind.PLAYLIST, viewModel.title, viewModel.heroArtworkUrl ?: heroCovers.firstOrNull(),
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrackListDetail(
    title: String,
    /** Covers for the hero mosaic, available before the tracks load. */
    heroCovers: List<String>,
    /** Shared-element key tying the hero to the card it was opened from. */
    heroSharedKey: Any,
    /** The body's half of the card ↔ screen container transform. */
    containerModifier: Modifier,
    tracksState: ContentState<List<Track>>,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    onExpandPlayer: () -> Unit,
    onOpenSettings: () -> Unit,
    /** The item this list plays as; its Play button turns into Pause/Resume while it's the queue. */
    source: QueueSource,
    onPlay: (List<Track>, Int) -> Unit,
    onShufflePlay: (List<Track>) -> Unit,
    onTogglePlayback: () -> Unit,
    showTrackArtwork: Boolean = false,
    /** Id of the track playing right now; its row wears the tertiary accent, as on the album screen. */
    playingTrackId: String? = null,
    trackStatuses: Map<String, TrackDownloadStatus> = emptyMap(),
    onRequestDownload: (Track) -> Unit = {},
    onRemoveTrack: (String) -> Unit = {},
    favorite: Boolean? = null,
    onToggleFavorite: (Boolean) -> Unit = {},
    onToggleTrackFavorite: (Track) -> Unit = {},
    onGoToAlbum: ((Track) -> Unit)? = null,
    onGoToArtist: ((Track) -> Unit)? = null,
    /** Removes the song at the given position (playlists the server lets you edit). */
    onRemoveFromPlaylist: ((Int) -> Unit)? = null,
    /** What the top bar's info button describes; null hides it. */
    infoTarget: InfoTarget? = null,
) {
    // Same treatment as the album viewer: seed the M3 scheme off the cover shown at the top of this
    // list, so Play/Shuffle and the track cards match the artwork when album colour is enabled.
    val heroArt = (tracksState as? ContentState.Data)?.value?.firstOrNull()?.artworkUrl
    AlbumTheme(artworkUrl = heroArt) {
    Scaffold(
        // Transparent, with the surface drawn inside the container transform below instead, so the
        // body is what grows out of the tapped card. (Same as the album screen; contentColor must
        // then be explicit, or it falls back to the ambient black.)
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        topBar = {
            DetailTopBar(
                title = title,
                onBack = onBack,
                onOpenSettings = onOpenSettings,
                favorite = favorite,
                onToggleFavorite = onToggleFavorite,
                infoTarget = infoTarget,
                modifier = Modifier.containerChrome(),
            )
        },
        bottomBar = { MiniPlayer(onExpand = onExpandPlayer) },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().then(containerModifier)) {
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface))
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize().padding(padding.withoutBottom()),
        ) {
            when (tracksState) {
                ContentState.Loading -> TrackListDetailSkeleton(
                    showTrackArtwork = showTrackArtwork,
                    // The real cover, so the shared element has somewhere to land while loading.
                    hero = { TrackListHero(heroCovers, title, heroSharedKey) },
                )
                // Scrollable so pull-to-refresh has something to drag on an error.
                is ContentState.Error -> CenteredScrollable {
                    Text(tracksState.message, color = MaterialTheme.colorScheme.error)
                }

                is ContentState.Data -> {
                    val tracks = tracksState.value
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding.bottomInset()) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                // Same cover as the playlist's card: its image, or up to four albums' covers.
                                TrackListHero(heroCovers, title, heroSharedKey)
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.headlineMediumEmphasized,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(top = 16.dp),
                                )
                                Text(
                                    text = "${tracks.size} tracks",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(16.dp))
                                // Play (enqueue + play) and Shuffle (enqueue in order with shuffle
                                // mode on), matching the album viewer.
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    SourcePlayButton(
                                        type = source.type,
                                        id = source.id,
                                        onPlay = { onPlay(tracks, 0) },
                                        onTogglePlayback = onTogglePlayback,
                                    )
                                    FilledTonalButton(onClick = { onShufflePlay(tracks) }) {
                                        Icon(Icons.Filled.Shuffle, contentDescription = null)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Shuffle")
                                    }
                                }
                            }
                        }
                        // A playlist can hold the same song twice, so its id alone isn't a unique key.
                        val keys = occurrenceKeys(tracks)
                        itemsIndexed(tracks, key = { index, _ -> keys[index] }) { index, track ->
                            // A playlist mixes albums, so each row's own cover — not the playlist's
                            // hero art — is the honest seed for that card. secondaryContainer
                            // (rather than surfaceContainer) because TonalSpot's neutrals are too
                            // low-chroma to tell two covers apart down a scrolling list.
                            val trackScheme = if (showTrackArtwork) {
                                rememberArtworkColorScheme(track.artworkUrl)
                            } else {
                                null
                            }
                            // Removed songs slide out and the rest close the gap.
                            Box(Modifier.animateItem()) {
                            ArtworkTheme(trackScheme) {
                                // The playing row takes the tertiary accent of its own cover's
                                // scheme (or the ambient one), like the album screen's playing card.
                                val playing = track.id == playingTrackId
                                TrackRow(
                                    track = track,
                                    onClick = { onPlay(tracks, index) },
                                    showArtwork = showTrackArtwork,
                                    asCard = true,
                                    containerColor = if (playing) {
                                        MaterialTheme.colorScheme.tertiaryContainer
                                    } else {
                                        trackScheme?.secondaryContainer
                                    },
                                    contentColor = if (playing) {
                                        MaterialTheme.colorScheme.onTertiaryContainer
                                    } else {
                                        trackScheme?.onSecondaryContainer
                                    },
                                    downloadStatus = trackStatuses[track.id],
                                    onDownload = { onRequestDownload(track) },
                                    onRemoveLocal = { onRemoveTrack(track.id) },
                                    onToggleFavorite = { onToggleTrackFavorite(track) },
                                    onGoToAlbum = onGoToAlbum,
                                    onGoToArtist = onGoToArtist,
                                    onRemoveFromPlaylist = onRemoveFromPlaylist?.let { remove -> { remove(index) } },
                                )
                            }
                            }
                        }
                    }
                }
            }
        }
        }
    }
    }
}

/** The playlist screen's 200dp cover; one half of the card ↔ screen shared-element transition. */
@Composable
private fun TrackListHero(covers: List<String>, title: String, sharedKey: Any) {
    CoverCollage(
        urls = covers,
        contentDescription = title,
        modifier = Modifier.size(200.dp).sharedElementArt(sharedKey),
        shape = MaterialTheme.shapes.extraLarge,
    )
}

@Composable
fun ArtistDetailScreen(
    onBack: () -> Unit,
    onAlbumClick: (String, String, String?) -> Unit,
    /** Artist id, name and image (null when unknown). */
    onArtistClick: (String, String, String?) -> Unit,
    onExpandPlayer: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: ArtistDetailViewModel = hiltViewModel(),
    playbackViewModel: PlaybackViewModel = hiltViewModel(),
) {
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val info by viewModel.info.collectAsStateWithLifecycle()
    val mixLoading by viewModel.mixLoading.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val isFavorite by viewModel.isFavorite.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    ArtistDetailContent(
        title = viewModel.title,
        albumsState = albums,
        isRefreshing = isRefreshing,
        onRefresh = viewModel::refresh,
        onBack = onBack,
        onAlbumClick = onAlbumClick,
        onExpandPlayer = onExpandPlayer,
        onOpenSettings = onOpenSettings,
        artistId = viewModel.artistId,
        avatarUrl = viewModel.heroArtworkUrl,
        onArtistClick = onArtistClick,
        favorite = isFavorite,
        onToggleFavorite = { viewModel.toggleFavorite() },
        header = {
            ArtistHeader(
                info = info,
                artistId = viewModel.artistId,
                artistName = viewModel.title,
                avatarUrl = viewModel.heroArtworkUrl,
                mixLoading = mixLoading,
                onPlayMix = {
                    viewModel.loadMix { tracks ->
                        if (tracks.isEmpty()) {
                            Toast.makeText(context, "No mix available for this artist", Toast.LENGTH_SHORT).show()
                        } else {
                            val source = QueueSource(QueueSourceType.ARTIST, viewModel.artistId, viewModel.title)
                            playbackViewModel.play(tracks, 0, source)
                            onExpandPlayer()
                        }
                    }
                },
                onTogglePlayback = playbackViewModel::togglePlayPause,
                onArtistClick = onArtistClick,
            )
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArtistDetailContent(
    title: String,
    albumsState: ContentState<List<Album>>,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    onAlbumClick: (String, String, String?) -> Unit,
    onExpandPlayer: () -> Unit,
    onOpenSettings: () -> Unit,
    artistId: String,
    /** The artist's image from the tapped card; shown above the albums while they load too. */
    avatarUrl: String?,
    onArtistClick: (String, String, String?) -> Unit,
    favorite: Boolean? = null,
    onToggleFavorite: (Boolean) -> Unit = {},
    header: @Composable () -> Unit = {},
) {
    Scaffold(
        topBar = {
            DetailTopBar(
                title = title,
                onBack = onBack,
                onOpenSettings = onOpenSettings,
                favorite = favorite,
                onToggleFavorite = onToggleFavorite,
            )
        },
        bottomBar = { MiniPlayer(onExpand = onExpandPlayer) },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize().padding(padding.withoutBottom()),
        ) {
            when (albumsState) {
                ContentState.Loading -> Column(Modifier.fillMaxSize()) {
                    // Where the header will put it, so the avatar lands its transition right away.
                    if (avatarUrl != null) {
                        ArtistAvatar(
                            url = avatarUrl,
                            name = title,
                            artistId = artistId,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                    GridSkeleton(
                        cells = GridCells.Adaptive(minSize = 150.dp),
                        modifier = Modifier.weight(1f),
                    ) { AlbumCardSkeleton() }
                }
                // Scrollable so pull-to-refresh has something to drag even with no albums/an error.
                is ContentState.Error -> CenteredScrollable {
                    Text(albumsState.message, color = MaterialTheme.colorScheme.error)
                }

                is ContentState.Data -> if (albumsState.value.isEmpty()) {
                    CenteredScrollable {
                        Text("No albums", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 150.dp),
                        modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                        contentPadding = padding.bottomInset(),
                    ) {
                        item(span = { GridItemSpan(maxLineSpan) }) { header() }
                        items(albumsState.value, key = { it.id }) { album ->
                            AlbumCard(
                                album,
                                onClick = { onAlbumClick(album.id, album.name, album.artworkUrl) },
                                // Only when it's someone else (a feature or compilation): this page is already the artist.
                                onArtistClick = album.artistId?.takeIf { it != artistId }?.let { id ->
                                    { onArtistClick(id, album.artist.orEmpty(), null) }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailTopBar(
    title: String,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    favorite: Boolean? = null,
    onToggleFavorite: (Boolean) -> Unit = {},
    infoTarget: InfoTarget? = null,
    modifier: Modifier = Modifier,
) {
    TopAppBar(
        modifier = modifier,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
        },
        actions = {
            favorite?.let { FavoriteToggleButton(favorite = it, onToggle = onToggleFavorite) }
            infoTarget?.let { ItemInfoButton(it) }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Filled.Settings, contentDescription = "Settings")
            }
        },
    )
}

/** "id#n" for the n-th time a song appears, so repeats get distinct keys that survive removals above them. */
private fun occurrenceKeys(tracks: List<Track>): List<String> {
    val seen = HashMap<String, Int>()
    return tracks.map { t ->
        val n = seen.merge(t.id, 1, Int::plus) ?: 1
        "${t.id}#$n"
    }
}

/** A centred single child, vertically scrollable so an enclosing pull-to-refresh can be dragged. */
@Composable
private fun CenteredScrollable(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.Center,
    ) { content() }
}
