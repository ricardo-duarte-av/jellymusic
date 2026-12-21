package pt.aguiarvieira.jellymusic.ui.feature.browse

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.adaptive.navigationsuite.ExperimentalMaterial3AdaptiveNavigationSuiteApi
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import pt.aguiarvieira.jellymusic.domain.model.Album
import pt.aguiarvieira.jellymusic.domain.model.AlbumDownloadStatus
import pt.aguiarvieira.jellymusic.domain.model.AlbumSort
import pt.aguiarvieira.jellymusic.domain.model.BackendCapabilities
import pt.aguiarvieira.jellymusic.domain.model.MusicLibrary
import pt.aguiarvieira.jellymusic.ui.common.ContentState
import pt.aguiarvieira.jellymusic.ui.components.AlbumCard
import pt.aguiarvieira.jellymusic.ui.components.AlbumCardSkeleton
import pt.aguiarvieira.jellymusic.ui.components.PrefetchGridArtwork
import pt.aguiarvieira.jellymusic.ui.components.ArtistCard
import pt.aguiarvieira.jellymusic.ui.components.ArtistCardSkeleton
import pt.aguiarvieira.jellymusic.ui.components.GridSkeleton
import pt.aguiarvieira.jellymusic.ui.components.PlaylistCard
import pt.aguiarvieira.jellymusic.ui.components.bottomInset
import pt.aguiarvieira.jellymusic.ui.components.withoutBottom
import pt.aguiarvieira.jellymusic.ui.feature.downloads.DownloadDialogs
import pt.aguiarvieira.jellymusic.ui.feature.downloads.DownloadTarget
import pt.aguiarvieira.jellymusic.ui.feature.downloads.DownloadsViewModel
import pt.aguiarvieira.jellymusic.ui.feature.folders.FolderList
import pt.aguiarvieira.jellymusic.ui.feature.player.MiniPlayer

private enum class BrowseTab(val label: String, val icon: ImageVector) {
    ALBUMS("Albums", Icons.Filled.Album),
    ARTISTS("Artists", Icons.Filled.Person),
    PLAYLISTS("Playlists", Icons.AutoMirrored.Filled.QueueMusic),
    FOLDERS("Folders", Icons.Filled.Folder),
}

/** The tabs this server supports (Folders only where the server can browse by folder). */
private fun BackendCapabilities.browseTabs(): List<BrowseTab> =
    BrowseTab.entries.filter { it != BrowseTab.FOLDERS || folders }

// One branch per tab, plus per-server gating of tabs, sorts and filters.
@Suppress("CyclomaticComplexMethod")
@OptIn(ExperimentalMaterial3AdaptiveNavigationSuiteApi::class, ExperimentalMaterial3Api::class)
@Composable
fun BrowseShell(
    onAlbumClick: (String, String, String?) -> Unit,
    /** Artist id, name and image (the image lets the artist screen land the avatar transition). */
    onArtistClick: (String, String, String?) -> Unit,
    /** Playlist id, name and server image (null when it has none). */
    onPlaylistClick: (String, String, String?) -> Unit,
    onFolderClick: (String, String) -> Unit,
    onExpandPlayer: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit,
    onManagePlaylists: () -> Unit,
    viewModel: BrowseViewModel = hiltViewModel(),
    downloadsViewModel: DownloadsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val capabilities by viewModel.capabilities.collectAsStateWithLifecycle()
    val tabs = capabilities.browseTabs()
    val snackbarHostState = remember { SnackbarHostState() }
    RemoteQueueOffer(snackbarHostState)
    val albumItems = viewModel.albumsPaging.collectAsLazyPagingItems()
    val albumStatuses by downloadsViewModel.albumStatuses.collectAsStateWithLifecycle()
    val playlistStatuses by downloadsViewModel.playlistStatuses.collectAsStateWithLifecycle()
    val downloadSettings by downloadsViewModel.downloadSettings.collectAsStateWithLifecycle()
    var pendingDownload by remember { mutableStateOf<DownloadTarget?>(null) }
    var selectedTab by rememberSaveable { mutableStateOf(BrowseTab.ALBUMS) }
    // A tab the current server doesn't offer (Folders after switching servers) falls back to Albums.
    if (selectedTab !in tabs) selectedTab = BrowseTab.ALBUMS
    // How the last tab change happened, so the content transition can differ: a swipe slides
    // laterally (M3 shared X axis), a tab tap crossfades. Reset appropriately at each entry point.
    var switchedViaGesture by remember { mutableStateOf(false) }
    // Grid column count, adjustable by pinch (shared across tabs).
    var columns by rememberSaveable { mutableIntStateOf(2) }
    val onZoom: (Int) -> Unit = { delta -> columns = (columns + delta).coerceIn(1, 4) }

    // Lazily load Artists/Playlists the first time their tab is shown (Albums loads eagerly).
    // Re-keyed on the library so a library switch reloads the currently-visible tab.
    LaunchedEffect(selectedTab, state.selectedLibrary.id, state.favoritesOnly) {
        when (selectedTab) {
            BrowseTab.ARTISTS -> viewModel.ensureArtists()
            BrowseTab.PLAYLISTS -> viewModel.ensurePlaylists()
            BrowseTab.FOLDERS -> viewModel.ensureFolders()
            BrowseTab.ALBUMS -> Unit
        }
    }

    NavigationSuiteScaffold(
        navigationSuiteItems = {
            tabs.forEach { tab ->
                item(
                    selected = tab == selectedTab,
                    onClick = {
                        switchedViaGesture = false
                        selectedTab = tab
                    },
                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                    label = { Text(tab.label) },
                )
            }
        },
    ) {
        Scaffold(
            // The top bar and the mini player each apply the inset they need; the body sits between
            // them and must stay flush so the grid can scroll under the floating bar.
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = { MiniPlayer(onExpand = onExpandPlayer) },
            topBar = {
                TopAppBar(
                    modifier = Modifier.statusBarsPadding(),
                    // Search/Settings live on the same row as the library/sort controls (not in the
                    // TopAppBar actions slot) so they line up with them instead of centring against the
                    // taller two-line title.
                    title = {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = selectedTab.label,
                                style = MaterialTheme.typography.titleLargeEmphasized,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                LibrarySelector(
                                    selected = state.selectedLibrary,
                                    libraries = state.libraries,
                                    onSelect = viewModel::selectLibrary,
                                )
                                // Sort/order sit right next to the library dropdown (Albums tab only).
                                if (selectedTab == BrowseTab.ALBUMS) {
                                    AlbumSortControls(
                                        capabilities = capabilities,
                                        sort = state.albumSort,
                                        descending = state.albumSortDescending,
                                        onSortSelected = viewModel::setAlbumSort,
                                        onToggleOrder = viewModel::toggleAlbumSortOrder,
                                    )
                                }
                                // Favourites filter — narrows the current tab to favourites (all tabs
                                // whose items the server can favourite).
                                if (selectedTab.canFilterFavorites(capabilities)) {
                                    FavoritesFilterIcon(
                                        selected = state.favoritesOnly,
                                        onClick = viewModel::toggleFavoritesOnly,
                                    )
                                }
                                // Shortcut to create/rename/delete, beside the tab's other controls.
                                if (selectedTab == BrowseTab.PLAYLISTS && capabilities.playlistEditing) {
                                    Icon(
                                        imageVector = Icons.Filled.EditNote,
                                        contentDescription = "Manage playlists",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .clickable(onClick = onManagePlaylists)
                                            .padding(4.dp)
                                            .size(24.dp),
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                Icon(
                                    imageVector = Icons.Filled.Search,
                                    contentDescription = "Search",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .clickable(onClick = onOpenSearch)
                                        .padding(4.dp)
                                        .size(24.dp),
                                )
                                Icon(
                                    imageVector = Icons.Filled.Settings,
                                    contentDescription = "Settings",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .clickable(onClick = onOpenSettings)
                                        .padding(4.dp)
                                        .size(24.dp),
                                )
                            }
                        }
                    },
                )
            },
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    // Only the top inset: the mini player floats over the grid rather than pushing
                    // it up, so the content keeps running to the bottom of the window behind it.
                    .padding(padding.withoutBottom())
                    // Horizontal swipe moves to the adjacent tab. Vertical scroll/pinch stay with the
                    // grid — detectHorizontalDragGestures only claims horizontal-dominant drags.
                    .pointerInput(selectedTab) {
                        var total = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { total = 0f },
                            onDragEnd = {
                                val threshold = size.width * SWIPE_THRESHOLD_FRACTION
                                val idx = tabs.indexOf(selectedTab)
                                when {
                                    total <= -threshold && idx < tabs.lastIndex -> {
                                        switchedViaGesture = true
                                        selectedTab = tabs[idx + 1]
                                    }
                                    total >= threshold && idx > 0 -> {
                                        switchedViaGesture = true
                                        selectedTab = tabs[idx - 1]
                                    }
                                }
                            },
                            onHorizontalDrag = { _, delta -> total += delta },
                        )
                    },
            ) {
                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = {
                        if (switchedViaGesture) {
                            // Shared X axis: new tab enters from the direction of travel, old leaves
                            // the opposite way, both fading.
                            val forward = targetState.ordinal > initialState.ordinal
                            val dir = if (forward) 1 else -1
                            (slideInHorizontally { w -> dir * w } + fadeIn()) togetherWith
                                (slideOutHorizontally { w -> -dir * w } + fadeOut())
                        } else {
                            fadeIn() togetherWith fadeOut()
                        }
                    },
                    label = "browseTabs",
                ) { tab ->
                    when (tab) {
                        BrowseTab.ALBUMS -> AlbumsPagingContent(
                            albums = albumItems,
                            contentPadding = padding.bottomInset(),
                            columns = columns,
                            onZoom = onZoom,
                            onAlbumClick = onAlbumClick,
                            onArtistClick = { id, name -> onArtistClick(id, name, null) },
                            albumStatuses = albumStatuses,
                            onRequestDownload = { album ->
                                pendingDownload = DownloadTarget.Album(album.id, album.name, album.artist, album.artworkUrl)
                            },
                            onRemoveAlbum = downloadsViewModel::removeAlbum,
                        )

                        BrowseTab.ARTISTS -> ContentSection(
                            state = state.artists,
                            emptyMessage = "No artists found",
                            loadingContent = { GridSkeleton(columns = columns) { ArtistCardSkeleton() } },
                        ) { artists ->
                            PullToRefreshBox(
                                isRefreshing = state.refreshing,
                                onRefresh = viewModel::refreshArtists,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                Grid(
                                    columns = columns,
                                    onZoom = onZoom,
                                    contentPadding = padding.bottomInset(),
                                    artworkUrlAt = { i -> artists.getOrNull(i)?.artworkUrl },
                                ) {
                                    items(artists, key = { it.id }) { artist ->
                                        ArtistCard(artist, onClick = { onArtistClick(artist.id, artist.name, artist.artworkUrl) })
                                    }
                                }
                            }
                        }

                        BrowseTab.PLAYLISTS -> ContentSection(
                            state = state.playlists,
                            emptyMessage = "No playlists found",
                            loadingContent = { GridSkeleton(columns = columns) { AlbumCardSkeleton() } },
                        ) { playlists ->
                            PullToRefreshBox(
                                isRefreshing = state.refreshing,
                                onRefresh = viewModel::refreshPlaylists,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                Grid(
                                    columns = columns,
                                    onZoom = onZoom,
                                    contentPadding = padding.bottomInset(),
                                    artworkUrlAt = { i -> playlists.getOrNull(i)?.artworkUrl },
                                ) {
                                    items(playlists, key = { it.id }) { playlist ->
                                        PlaylistCard(
                                            playlist,
                                            onClick = { onPlaylistClick(playlist.id, playlist.name, playlist.artworkUrl) },
                                            downloadStatus = playlistStatuses[playlist.id],
                                            onDownload = {
                                                pendingDownload = DownloadTarget.Playlist(
                                                    playlist.id, playlist.name, playlist.artworkUrl,
                                                )
                                            },
                                            onRemoveLocal = { downloadsViewModel.removePlaylist(playlist.id) },
                                        )
                                    }
                                }
                            }
                        }

                        BrowseTab.FOLDERS -> ContentSection(
                            state = state.folders,
                            emptyMessage = "No folders found",
                            loadingContent = { GridSkeleton(columns = 1) { ArtistCardSkeleton() } },
                        ) { folders ->
                            PullToRefreshBox(
                                isRefreshing = state.refreshing,
                                onRefresh = viewModel::refreshFolders,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                FolderList(
                                    folders = folders,
                                    onFolderClick = { onFolderClick(it.id, it.name) },
                                    contentPadding = padding.bottomInset(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    DownloadDialogs(
        target = pendingDownload,
        downloadSettings = downloadSettings,
        isMetered = downloadsViewModel::isMetered,
        onConfirm = { target, transcode ->
            when (target) {
                is DownloadTarget.Album ->
                    downloadsViewModel.downloadAlbum(target.id, target.name, target.artist, target.artworkUrl, transcode)
                is DownloadTarget.Playlist ->
                    downloadsViewModel.downloadPlaylist(target.id, target.name, target.artworkUrl, transcode)
                is DownloadTarget.TrackItem -> Unit // browse has no standalone tracks
            }
            pendingDownload = null
        },
        onDismiss = { pendingDownload = null },
    )
}

/** Playlists can only be filtered to favourites on servers that can favourite them. */
private fun BrowseTab.canFilterFavorites(capabilities: BackendCapabilities): Boolean =
    this != BrowseTab.PLAYLISTS || capabilities.playlistFavorites

/**
 * Icon-only heart toggle that narrows the active tab to the user's favourites. Sized to match the
 * sort/order icons it sits beside; tinted primary when active.
 */
@Composable
private fun FavoritesFilterIcon(selected: Boolean, onClick: () -> Unit) {
    Icon(
        imageVector = if (selected) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
        contentDescription = if (selected) "Showing favourites only" else "Show favourites only",
        tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(4.dp)
            .size(24.dp),
    )
}

/** Compact sort field + order controls, sized to sit inline next to the library dropdown. */
@Composable
private fun AlbumSortControls(
    capabilities: BackendCapabilities,
    sort: AlbumSort,
    descending: Boolean,
    onSortSelected: (AlbumSort) -> Unit,
    onToggleOrder: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    Box {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.Sort,
            contentDescription = "Sort by ${capabilities.label(sort)}",
            tint = tint,
            modifier = Modifier
                .clickable { expanded = true }
                .padding(4.dp)
                .size(24.dp),
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            capabilities.albumSorts.forEach { option ->
                DropdownMenuItem(
                    text = { Text(capabilities.label(option)) },
                    onClick = {
                        onSortSelected(option)
                        expanded = false
                    },
                    trailingIcon = if (option == sort) {
                        { Icon(Icons.Filled.Check, contentDescription = null) }
                    } else {
                        null
                    },
                )
            }
        }
    }
    // Some servers' lists have a fixed order (e.g. Subsonic "newest"); hide the toggle for those.
    if (!capabilities.isReversible(sort)) return
    Icon(
        imageVector = if (descending) Icons.Filled.VerticalAlignTop else Icons.Filled.VerticalAlignBottom,
        contentDescription = if (descending) "Sort descending" else "Sort ascending",
        tint = tint,
        modifier = Modifier
            .clickable { onToggleOrder() }
            .padding(4.dp)
            .size(24.dp),
    )
}

/** The library name in the top bar, tappable to switch between "All music" and a single library. */
@Composable
private fun LibrarySelector(
    selected: MusicLibrary,
    libraries: List<MusicLibrary>,
    onSelect: (MusicLibrary) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .clickable { expanded = true }
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = selected.name,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Icon(
                imageVector = Icons.Filled.ArrowDropDown,
                contentDescription = "Choose library",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            libraries.forEach { library ->
                DropdownMenuItem(
                    text = { Text(library.name) },
                    onClick = {
                        onSelect(library)
                        expanded = false
                    },
                    trailingIcon = if (library.id == selected.id) {
                        { Icon(Icons.Filled.Check, contentDescription = null) }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

/** Paged album grid with pull-to-refresh and load-state handling. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlbumsPagingContent(
    albums: LazyPagingItems<Album>,
    contentPadding: PaddingValues,
    columns: Int,
    onZoom: (Int) -> Unit,
    onAlbumClick: (String, String, String?) -> Unit,
    onArtistClick: (String, String) -> Unit,
    albumStatuses: Map<String, AlbumDownloadStatus>,
    onRequestDownload: (Album) -> Unit,
    onRemoveAlbum: (String) -> Unit,
) {
    val refresh = albums.loadState.refresh
    when {
        // Have cached/loaded data: always show the grid (a background refresh shows as the pull
        // indicator rather than replacing the grid with a spinner).
        albums.itemCount > 0 -> PullToRefreshBox(
            isRefreshing = refresh is LoadState.Loading,
            onRefresh = { albums.refresh() },
            modifier = Modifier.fillMaxSize(),
        ) {
            Grid(
                columns = columns,
                onZoom = onZoom,
                contentPadding = contentPadding,
                // peek: reading ahead must not trigger page loads (and skips the trailing spinner).
                artworkUrlAt = { i -> if (i < albums.itemCount) albums.peek(i)?.artworkUrl else null },
            ) {
                items(
                    count = albums.itemCount,
                    key = albums.itemKey { it.id },
                    contentType = albums.itemContentType { "album" },
                ) { index ->
                    albums[index]?.let { album ->
                        AlbumCard(
                            album = album,
                            onClick = { onAlbumClick(album.id, album.name, album.artworkUrl) },
                            downloadStatus = albumStatuses[album.id],
                            onDownload = { onRequestDownload(album) },
                            onRemoveLocal = { onRemoveAlbum(album.id) },
                            onArtistClick = album.artistId?.let { id -> { onArtistClick(id, album.artist.orEmpty()) } },
                        )
                    }
                }
                if (albums.loadState.append is LoadState.Loading) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }
            }
        }

        refresh is LoadState.Loading -> GridSkeleton(columns = columns) { AlbumCardSkeleton() }
        refresh is LoadState.Error -> Centered {
            Text(
                text = refresh.error.message ?: "Couldn't load albums",
                color = MaterialTheme.colorScheme.error,
            )
        }

        else -> Centered {
            Text("No albums found", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Fixed-column grid whose column count is pinch-adjustable. Pinching out (fingers apart) drops a
 * column for bigger items; pinching in adds one. [onZoom] receives the step (-1 / +1) and the caller
 * clamps to 1..4.
 */
@Composable
private fun Grid(
    columns: Int,
    onZoom: (Int) -> Unit,
    contentPadding: PaddingValues,
    /** Artwork URL of the item at an index (null if none/not loaded), to load covers ahead of the scroll. */
    artworkUrlAt: ((Int) -> String?)? = null,
    content: androidx.compose.foundation.lazy.grid.LazyGridScope.() -> Unit,
) {
    val gridState = rememberLazyGridState()
    if (artworkUrlAt != null) PrefetchGridArtwork(gridState, columns, urlAt = artworkUrlAt)
    Box(
        modifier = Modifier
            .fillMaxSize()
            // Intercept two-finger pinches on the Initial pass and consume them, so the grid's own
            // vertical scroll (which fought the earlier detectTransformGestures) doesn't win.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    var cumulative = 1f
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.count { it.pressed } >= 2) {
                            val zoom = event.calculateZoom()
                            if (zoom != 1f) {
                                cumulative *= zoom
                                when {
                                    cumulative > PINCH_STEP -> {
                                        onZoom(-1)
                                        cumulative = 1f
                                    }

                                    cumulative < 1f / PINCH_STEP -> {
                                        onZoom(+1)
                                        cumulative = 1f
                                    }
                                }
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
                }
            },
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            state = gridState,
            contentPadding = contentPadding,
            content = content,
        )
    }
}

/** Cumulative zoom factor within one pinch that triggers a one-column step. */
private const val PINCH_STEP = 1.3f

/** Fraction of the content width a horizontal swipe must cover to switch to the adjacent tab. */
private const val SWIPE_THRESHOLD_FRACTION = 0.2f

@Composable
private fun <T> ContentSection(
    state: ContentState<List<T>>,
    emptyMessage: String,
    loadingContent: @Composable () -> Unit = { Centered { CircularProgressIndicator() } },
    content: @Composable (List<T>) -> Unit,
) {
    when (state) {
        ContentState.Loading -> loadingContent()
        is ContentState.Error -> Centered {
            Text(state.message, color = MaterialTheme.colorScheme.error)
        }

        is ContentState.Data -> if (state.value.isEmpty()) {
            Centered { Text(emptyMessage, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            content(state.value)
        }
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}
