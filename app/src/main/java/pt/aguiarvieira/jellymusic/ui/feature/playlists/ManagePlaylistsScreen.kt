package pt.aguiarvieira.jellymusic.ui.feature.playlists

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import pt.aguiarvieira.jellymusic.domain.model.BackendCapabilities
import pt.aguiarvieira.jellymusic.domain.model.Playlist
import pt.aguiarvieira.jellymusic.domain.repository.MusicRepository
import pt.aguiarvieira.jellymusic.domain.playlist.PlaylistEditor
import pt.aguiarvieira.jellymusic.ui.common.ContentState
import pt.aguiarvieira.jellymusic.ui.common.toContentState
import pt.aguiarvieira.jellymusic.ui.components.ArtworkImage
import javax.inject.Inject

@HiltViewModel
class ManagePlaylistsViewModel @Inject constructor(
    private val editor: PlaylistEditor,
    musicRepository: MusicRepository,
) : ViewModel() {

    /** Whether to offer the public/private choice. */
    val capabilities: StateFlow<BackendCapabilities> = musicRepository.capabilities

    private val _playlists = MutableStateFlow<ContentState<List<Playlist>>>(ContentState.Loading)
    val playlists = _playlists.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    val refreshing = _refreshing.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)

    /** One-off results for the snackbar ("Deleted …", "Couldn't rename: …"). */
    val messages = _messages.receiveAsFlow()

    init {
        viewModelScope.launch { load() }
        // Edits made elsewhere (the add sheet, a playlist page) keep the counts here current.
        viewModelScope.launch { editor.changes.collect { load() } }
    }

    private suspend fun load() {
        val result = editor.playlists()
        // Keep what's on screen when a background reload fails; only a first load shows the error.
        if (result.isSuccess || _playlists.value !is ContentState.Data) _playlists.value = result.toContentState()
    }

    fun refresh() {
        if (_refreshing.value) return
        viewModelScope.launch {
            _refreshing.value = true
            load()
            _refreshing.value = false
        }
    }

    fun create(name: String, public: Boolean) = viewModelScope.launch {
        editor.create(name, emptyList(), public).fold(
            onSuccess = { _messages.send("Created “${it.name}”") },
            onFailure = { _messages.send("Couldn't create the playlist: ${it.message}") },
        )
    }

    fun rename(playlist: Playlist, name: String) = viewModelScope.launch {
        editor.rename(playlist.id, name).fold(
            onSuccess = { _messages.send("Renamed to “${name.trim()}”") },
            onFailure = { _messages.send("Couldn't rename: ${it.message}") },
        )
    }

    fun setPublic(playlist: Playlist, public: Boolean) = viewModelScope.launch {
        // Flip the badge at once; a failure flips it back.
        val before = _playlists.value
        (before as? ContentState.Data)?.let { data ->
            _playlists.value = ContentState.Data(
                data.value.map { if (it.id == playlist.id) it.copy(isPublic = public) else it },
            )
        }
        editor.setPublic(playlist.id, public).fold(
            onSuccess = {
                _messages.send(if (public) "“${playlist.name}” is now public" else "“${playlist.name}” is now private")
            },
            onFailure = {
                _playlists.value = before
                _messages.send("Couldn't change who can see it: ${it.message}")
            },
        )
    }

    fun delete(playlist: Playlist) = viewModelScope.launch {
        // Drop it from the list straight away; the reload after the edit confirms it (or a failure restores it).
        val before = _playlists.value
        (before as? ContentState.Data)?.let { data ->
            _playlists.value = ContentState.Data(data.value.filterNot { it.id == playlist.id })
        }
        editor.delete(playlist.id).fold(
            onSuccess = { _messages.send("Deleted “${playlist.name}”") },
            onFailure = {
                _playlists.value = before
                _messages.send("Couldn't delete: ${it.message}")
            },
        )
    }
}

/** What dialog, if any, the manage screen is showing. */
private sealed interface ManageDialog {
    data object Create : ManageDialog
    data class Rename(val playlist: Playlist) : ManageDialog
    data class Delete(val playlist: Playlist) : ManageDialog
}

/**
 * Lists the server's playlists for editing: create (the FAB), rename and delete (each row's overflow
 * menu). Tapping a row opens the playlist. Reached from the Playlists tab's edit action.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ManagePlaylistsScreen(
    onBack: () -> Unit,
    onPlaylistClick: (String, String) -> Unit,
    viewModel: ManagePlaylistsViewModel = hiltViewModel(),
) {
    val state by viewModel.playlists.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val capabilities by viewModel.capabilities.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var dialog by remember { mutableStateOf<ManageDialog?>(null) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val listState = rememberLazyListState()
    // The FAB shows its label at the top of the list and shrinks to the icon once scrolled.
    val fabExpanded by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { snackbar.showSnackbar(it) }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            MediumFlexibleTopAppBar(
                title = { Text("Playlists") },
                subtitle = (state as? ContentState.Data)?.value?.size?.let { count ->
                    { Text(if (count == 1) "1 playlist" else "$count playlists") }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { dialog = ManageDialog.Create },
                expanded = fabExpanded,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("New playlist") },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            when (val s = state) {
                ContentState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    LoadingIndicator()
                }

                is ContentState.Error -> CenteredMessage {
                    Text(s.message, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                    TextButton(onClick = viewModel::refresh) { Text("Try again") }
                }

                is ContentState.Data -> if (s.value.isEmpty()) {
                    EmptyPlaylists()
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        // Room under the last row for the FAB.
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        itemsIndexed(s.value, key = { _, p -> p.id }) { index, playlist ->
                            ManagedPlaylistRow(
                                playlist = playlist,
                                shape = segmentShape(index, s.value.size),
                                onClick = { onPlaylistClick(playlist.id, playlist.name) },
                                onRename = { dialog = ManageDialog.Rename(playlist) },
                                onDelete = { dialog = ManageDialog.Delete(playlist) },
                                onSetPublic = if (capabilities.playlistVisibility) {
                                    { public -> viewModel.setPublic(playlist, public) }
                                } else {
                                    null
                                },
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                }
            }
        }
    }

    when (val d = dialog) {
        ManageDialog.Create -> PlaylistNameDialog(
            title = "New playlist",
            confirmLabel = "Create",
            supportingText = "Add songs by long-pressing them anywhere in the app",
            showPublicSwitch = capabilities.playlistVisibility,
            onConfirm = { name, public ->
                dialog = null
                viewModel.create(name, public)
            },
            onDismiss = { dialog = null },
        )

        is ManageDialog.Rename -> PlaylistNameDialog(
            title = "Rename playlist",
            confirmLabel = "Rename",
            initialName = d.playlist.name,
            icon = Icons.Filled.DriveFileRenameOutline,
            onConfirm = { name, _ ->
                dialog = null
                viewModel.rename(d.playlist, name)
            },
            onDismiss = { dialog = null },
        )

        is ManageDialog.Delete -> DeletePlaylistDialog(
            name = d.playlist.name,
            onConfirm = {
                dialog = null
                viewModel.delete(d.playlist)
            },
            onDismiss = { dialog = null },
        )

        null -> Unit
    }
}

/**
 * Expressive segmented-list corners: the group is one rounded block whose rows meet with tight
 * inner corners, like Android 16's settings lists.
 */
private fun segmentShape(index: Int, count: Int): RoundedCornerShape {
    val outer = 20.dp
    val inner = 4.dp
    return RoundedCornerShape(
        topStart = if (index == 0) outer else inner,
        topEnd = if (index == 0) outer else inner,
        bottomStart = if (index == count - 1) outer else inner,
        bottomEnd = if (index == count - 1) outer else inner,
    )
}

@Composable
private fun ManagedPlaylistRow(
    playlist: Playlist,
    shape: RoundedCornerShape,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    /** Null hides the Public switch (servers without playlist visibility). */
    onSetPublic: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        ListItem(
            modifier = Modifier.clickable(onClick = onClick),
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = {
                ArtworkImage(
                    url = playlist.artworkUrl,
                    contentDescription = null,
                    modifier = Modifier.size(56.dp),
                    fallbackIcon = Icons.AutoMirrored.Filled.QueueMusic,
                )
            },
            supportingContent = { PlaylistSubtitle(playlist) },
            // Someone else's public playlist: listed so you know it's there, but not yours to change.
            trailingContent = if (!playlist.canEdit) null else { {
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "More options for ${playlist.name}")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Rename") },
                            leadingIcon = { Icon(Icons.Filled.DriveFileRenameOutline, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onRename()
                            },
                        )
                        onSetPublic?.let { setPublic ->
                            val public = playlist.isPublic == true
                            DropdownMenuItem(
                                text = { Text("Public") },
                                leadingIcon = {
                                    Icon(if (public) Icons.Filled.Public else Icons.Filled.Lock, contentDescription = null)
                                },
                                // A menu switch reflects the state; tapping anywhere on the item flips it.
                                trailingIcon = { Switch(checked = public, onCheckedChange = null) },
                                onClick = {
                                    menuOpen = false
                                    setPublic(!public)
                                },
                            )
                        }
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = {
                                Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            },
                            onClick = {
                                menuOpen = false
                                onDelete()
                            },
                        )
                    }
                }
            } },
        ) {
            Text(
                playlist.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun EmptyPlaylists() = CenteredMessage {
    Box(
        modifier = Modifier
            .size(112.dp)
            .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.AutoMirrored.Filled.QueueMusic,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(48.dp),
        )
    }
    Text("No playlists yet", style = MaterialTheme.typography.titleLarge)
    Text(
        "Create one with New playlist, or long-press any song, album or artist and choose Add to playlist.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

/** Centred column, scrollable so pull-to-refresh can still be dragged on an empty or error state. */
@Composable
private fun CenteredMessage(content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // A scrolling column has no height of its own to centre in, so give it the viewport's.
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .fillMaxWidth()
                .heightIn(min = maxHeight)
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) { content() }
    }
}
