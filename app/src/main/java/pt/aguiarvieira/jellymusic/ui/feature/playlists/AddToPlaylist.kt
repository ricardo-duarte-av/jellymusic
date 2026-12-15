package pt.aguiarvieira.jellymusic.ui.feature.playlists

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import pt.aguiarvieira.jellymusic.domain.model.BackendCapabilities
import pt.aguiarvieira.jellymusic.domain.model.Playlist
import pt.aguiarvieira.jellymusic.domain.model.Track
import pt.aguiarvieira.jellymusic.domain.playlist.PlaylistAddResult
import pt.aguiarvieira.jellymusic.domain.playlist.PlaylistAddTarget
import pt.aguiarvieira.jellymusic.domain.playlist.PlaylistEditor
import pt.aguiarvieira.jellymusic.domain.repository.MusicRepository
import pt.aguiarvieira.jellymusic.ui.common.ContentState
import pt.aguiarvieira.jellymusic.ui.common.toContentState
import pt.aguiarvieira.jellymusic.ui.components.ArtworkImage

/**
 * Opens the add-to-playlist sheet for a target. Null when the server can't edit playlists, so menus
 * leave the entry out. Provided once at the root by [AddToPlaylistHost], so any card or row can
 * offer it without each screen threading a callback down.
 */
val LocalAddToPlaylist = compositionLocalOf<((PlaylistAddTarget) -> Unit)?> { null }

/** How long the sheet shows its confirmation tick before it closes itself. */
private const val CONFIRM_DISMISS_DELAY_MS = 900L

/** Where one row of the sheet is: idle, adding, done (with what happened) or failed. */
sealed interface RowStatus {
    data object Busy : RowStatus
    data class Done(val message: String) : RowStatus
    data class Failed(val message: String) : RowStatus
}

data class AddToPlaylistUiState(
    val target: PlaylistAddTarget? = null,
    /** How many songs the target stands for, once known (an artist takes a moment to resolve). */
    val songCount: Int? = null,
    val playlists: ContentState<List<Playlist>> = ContentState.Loading,
    val rowStatus: Map<String, RowStatus> = emptyMap(),
    /** Set once an add succeeded and the confirmation has shown: the sheet should close. */
    val finished: Boolean = false,
) {
    val busy: Boolean get() = rowStatus.values.any { it is RowStatus.Busy || it is RowStatus.Done }
}

@HiltViewModel
class AddToPlaylistViewModel @Inject constructor(
    private val editor: PlaylistEditor,
    musicRepository: MusicRepository,
) : ViewModel() {

    val capabilities: StateFlow<BackendCapabilities> = musicRepository.capabilities

    private val _state = MutableStateFlow(AddToPlaylistUiState())
    val state = _state.asStateFlow()

    private var tracks: Deferred<Result<List<Track>>>? = null
    private var session: Job? = null

    fun open(target: PlaylistAddTarget) {
        session?.cancel()
        _state.value = AddToPlaylistUiState(target = target)
        session = viewModelScope.launch {
            val resolving = async { editor.resolve(target) }
            tracks = resolving
            launch { loadPlaylists() }
            resolving.await().onSuccess { list -> _state.update { it.copy(songCount = list.size) } }
        }
    }

    fun close() {
        session?.cancel()
        tracks = null
        _state.value = AddToPlaylistUiState()
    }

    fun retry() {
        _state.value.target?.let(::open)
    }

    private suspend fun loadPlaylists() {
        // Others' public playlists are visible but not ours to add to.
        val playlists = editor.editablePlaylists().toContentState()
        _state.update { it.copy(playlists = playlists) }
    }

    fun addTo(playlist: Playlist) {
        if (_state.value.busy) return
        setStatus(playlist.id, RowStatus.Busy)
        viewModelScope.launch {
            val result = resolvedTracks().mapCatching { editor.add(playlist.id, it).getOrThrow() }
            result.fold(
                onSuccess = { finish(playlist.id, it.describe()) },
                onFailure = { setStatus(playlist.id, RowStatus.Failed(it.message ?: "Couldn't add")) },
            )
        }
    }

    /** Creates [name] holding the target's songs; it appears at the top of the list, ticked. */
    fun createWith(name: String, public: Boolean) {
        if (_state.value.busy) return
        val pendingId = NEW_ROW_ID
        setStatus(pendingId, RowStatus.Busy)
        viewModelScope.launch {
            val result = resolvedTracks().mapCatching { list -> editor.create(name, list, public).getOrThrow() to list.size }
            result.fold(
                onSuccess = { (created, count) ->
                    _state.update { s ->
                        val list = (s.playlists as? ContentState.Data)?.value.orEmpty()
                        s.copy(
                            playlists = ContentState.Data(listOf(created) + list),
                            rowStatus = s.rowStatus - pendingId,
                        )
                    }
                    finish(created.id, "Created with ${tracksLabel(count)}")
                },
                onFailure = { setStatus(pendingId, RowStatus.Failed(it.message ?: "Couldn't create the playlist")) },
            )
        }
    }

    private suspend fun resolvedTracks(): Result<List<Track>> =
        tracks?.await() ?: Result.failure(IllegalStateException("Nothing to add"))

    private suspend fun finish(rowId: String, message: String) {
        setStatus(rowId, RowStatus.Done(message))
        delay(CONFIRM_DISMISS_DELAY_MS)
        _state.update { it.copy(finished = true) }
    }

    private fun setStatus(id: String, status: RowStatus) {
        _state.update { it.copy(rowStatus = it.rowStatus + (id to status)) }
    }

    companion object {
        /** Row id of the "New playlist" entry, for its busy/failed state. */
        const val NEW_ROW_ID = "\u0000new"
    }
}

private fun PlaylistAddResult.describe(): String = when {
    added == 0 -> "Already in this playlist"
    skipped == 0 -> "Added ${tracksLabel(added)}"
    else -> "Added ${tracksLabel(added)} · $skipped already there"
}

internal fun tracksLabel(count: Int): String = if (count == 1) "1 track" else "$count tracks"

/**
 * Provides [LocalAddToPlaylist] to [content] and shows the add-to-playlist sheet when something
 * asks for it. Wrap the whole nav graph once.
 */
@Composable
fun AddToPlaylistHost(
    viewModel: AddToPlaylistViewModel = hiltViewModel(),
    content: @Composable () -> Unit,
) {
    val capabilities by viewModel.capabilities.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val open: (PlaylistAddTarget) -> Unit = remember(viewModel) { { viewModel.open(it) } }

    CompositionLocalProvider(LocalAddToPlaylist provides open.takeIf { capabilities.playlistEditing }) {
        content()
    }

    if (state.target != null) {
        AddToPlaylistSheet(
            state = state,
            allowPublic = capabilities.playlistVisibility,
            onDismiss = viewModel::close,
            onPick = viewModel::addTo,
            onCreate = viewModel::createWith,
            onRetry = viewModel::retry,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AddToPlaylistSheet(
    state: AddToPlaylistUiState,
    allowPublic: Boolean,
    onDismiss: () -> Unit,
    onPick: (Playlist) -> Unit,
    onCreate: (String, Boolean) -> Unit,
    onRetry: () -> Unit,
) {
    val target = state.target ?: return
    val sheetState = rememberModalBottomSheetState()
    var naming by rememberSaveable { mutableStateOf(false) }

    // Slide the sheet away (rather than cutting it) once the confirmation tick has had its moment.
    LaunchedEffect(state.finished) {
        if (state.finished) {
            sheetState.hide()
            onDismiss()
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        SheetHeader(target, state.songCount)
        HorizontalDivider(Modifier.padding(top = 16.dp))
        when (val playlists = state.playlists) {
            ContentState.Loading -> Box(
                modifier = Modifier.fillMaxWidth().height(180.dp),
                contentAlignment = Alignment.Center,
            ) { LoadingIndicator() }

            is ContentState.Error -> Column(
                modifier = Modifier.fillMaxWidth().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(playlists.message, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = onRetry) { Text("Try again") }
            }

            is ContentState.Data -> LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                item(key = "new") {
                    NewPlaylistRow(
                        status = state.rowStatus[AddToPlaylistViewModel.NEW_ROW_ID],
                        enabled = !state.busy,
                        onClick = { naming = true },
                    )
                }
                items(playlists.value, key = { it.id }) { playlist ->
                    PlaylistChoiceRow(
                        playlist = playlist,
                        status = state.rowStatus[playlist.id],
                        enabled = !state.busy,
                        onClick = { onPick(playlist) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }

    if (naming) {
        PlaylistNameDialog(
            title = "New playlist",
            confirmLabel = "Create",
            supportingText = state.songCount?.let { "Starts with ${tracksLabel(it)}" },
            showPublicSwitch = allowPublic,
            onConfirm = { name, public ->
                naming = false
                onCreate(name, public)
            },
            onDismiss = { naming = false },
        )
    }
}

@Composable
private fun SheetHeader(target: PlaylistAddTarget, songCount: Int?) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArtworkImage(
            url = target.artworkUrl,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            shape = if (target is PlaylistAddTarget.Artist) CircleShape else MaterialTheme.shapes.medium,
            fallbackIcon = when (target) {
                is PlaylistAddTarget.Artist -> Icons.Filled.Person
                is PlaylistAddTarget.Album -> Icons.Filled.Album
                is PlaylistAddTarget.Tracks -> Icons.Filled.MusicNote
            },
        )
        Column(Modifier.padding(start = 16.dp).weight(1f)) {
            Text(
                text = "Add to playlist",
                style = MaterialTheme.typography.titleLargeEmphasized,
            )
            Text(
                text = listOfNotNull(target.label, songCount?.let(::tracksLabel)).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun NewPlaylistRow(status: RowStatus?, enabled: Boolean, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Add,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        },
        supportingContent = (status as? RowStatus.Failed)?.let {
            { Text(it.message, color = MaterialTheme.colorScheme.error) }
        },
        trailingContent = { StatusSlot(status) },
    ) {
        Text("New playlist", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun PlaylistChoiceRow(
    playlist: Playlist,
    status: RowStatus?,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ListItem(
        modifier = modifier.clickable(enabled = enabled, onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = {
            ArtworkImage(
                url = playlist.artworkUrl,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                fallbackIcon = Icons.AutoMirrored.Filled.QueueMusic,
            )
        },
        supportingContent = {
            when (status) {
                is RowStatus.Done -> Text(status.message, color = MaterialTheme.colorScheme.primary)
                is RowStatus.Failed -> Text(status.message, color = MaterialTheme.colorScheme.error)
                else -> PlaylistSubtitle(playlist)
            }
        },
        trailingContent = { StatusSlot(status) },
    ) {
        Text(playlist.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Trailing slot: a small expressive loading indicator while working, then a tick that pops in. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StatusSlot(status: RowStatus?) {
    AnimatedContent(
        targetState = status?.let { it::class },
        transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.6f)) togetherWith fadeOut() },
        label = "playlistRowStatus",
        modifier = Modifier.heightIn(min = 32.dp),
    ) { kind ->
        when (kind) {
            RowStatus.Busy::class -> LoadingIndicator(Modifier.size(32.dp))
            RowStatus.Done::class -> Icon(
                Icons.Filled.CheckCircle,
                contentDescription = "Done",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp),
            )
            else -> Icon(
                Icons.AutoMirrored.Filled.PlaylistAdd,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
