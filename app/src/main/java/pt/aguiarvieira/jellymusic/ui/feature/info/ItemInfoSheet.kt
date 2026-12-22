package pt.aguiarvieira.jellymusic.ui.feature.info

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import pt.aguiarvieira.jellymusic.domain.model.InfoTarget
import pt.aguiarvieira.jellymusic.domain.model.ItemDetails
import pt.aguiarvieira.jellymusic.domain.model.ItemKind
import pt.aguiarvieira.jellymusic.domain.repository.MusicRepository
import pt.aguiarvieira.jellymusic.ui.common.ContentState
import pt.aguiarvieira.jellymusic.ui.common.toContentState
import pt.aguiarvieira.jellymusic.ui.components.ArtworkImage
import javax.inject.Inject

/**
 * Opens the info sheet for a track, album or playlist. Provided once at the root by [ItemInfoHost],
 * so any card, row or screen can offer it; null (no entry) outside it.
 */
val LocalItemInfo = compositionLocalOf<((InfoTarget) -> Unit)?> { null }

data class ItemInfoUiState(
    val target: InfoTarget,
    val details: ContentState<ItemDetails> = ContentState.Loading,
)

@HiltViewModel
class ItemInfoViewModel @Inject constructor(
    private val musicRepository: MusicRepository,
) : ViewModel() {

    private val _state = MutableStateFlow<ItemInfoUiState?>(null)

    /** The open sheet, or null when there's none. */
    val state = _state.asStateFlow()

    private var loading: Job? = null

    fun open(target: InfoTarget) {
        loading?.cancel()
        _state.value = ItemInfoUiState(target)
        loading = viewModelScope.launch {
            val details = musicRepository.getItemDetails(target.id, target.kind).toContentState()
            _state.value = ItemInfoUiState(target, details)
        }
    }

    fun retry() {
        _state.value?.let { open(it.target) }
    }

    fun close() {
        loading?.cancel()
        _state.value = null
    }
}

/** Provides [LocalItemInfo] to [content] and shows the info sheet when something asks for it. */
@Composable
fun ItemInfoHost(
    viewModel: ItemInfoViewModel = hiltViewModel(),
    content: @Composable () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val open: (InfoTarget) -> Unit = remember(viewModel) { { viewModel.open(it) } }
    CompositionLocalProvider(LocalItemInfo provides open) { content() }
    state?.let { ItemInfoSheet(it, onDismiss = viewModel::close, onRetry = viewModel::retry) }
}

/** The long-press menu entry shared by cards and search rows. */
@Composable
fun ItemInfoMenuItem(kind: ItemKind, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(kind.infoTitle()) },
        leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
        onClick = onClick,
    )
}

/** Top-bar button opening [target]'s info sheet. */
@Composable
fun ItemInfoButton(target: InfoTarget) {
    val open = LocalItemInfo.current ?: return
    IconButton(onClick = { open(target) }) {
        Icon(Icons.Outlined.Info, contentDescription = target.kind.infoTitle())
    }
}

internal fun ItemKind.infoTitle(): String = when (this) {
    ItemKind.TRACK -> "Track info"
    ItemKind.ALBUM -> "Album info"
    ItemKind.ARTIST -> "Artist info"
    ItemKind.PLAYLIST -> "Playlist info"
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ItemInfoSheet(state: ItemInfoUiState, onDismiss: () -> Unit, onRetry: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Header(state.target)
        HorizontalDivider(Modifier.padding(top = 16.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
        ) {
            when (val details = state.details) {
                is ContentState.Data -> Sections(details.value)

                ContentState.Loading -> state.target.known?.let { Sections(it) } ?: Box(
                    modifier = Modifier.fillMaxWidth().height(180.dp),
                    contentAlignment = Alignment.Center,
                ) { LoadingIndicator() }

                is ContentState.Error -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Couldn't load all the info: ${details.message}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onRetry) { Text("Try again") }
                    }
                    state.target.known?.let { Sections(it) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Header(target: InfoTarget) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArtworkImage(
            url = target.artworkUrl,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            fallbackIcon = when (target.kind) {
                ItemKind.ALBUM -> Icons.Filled.Album
                ItemKind.PLAYLIST -> Icons.AutoMirrored.Filled.QueueMusic
                else -> Icons.Filled.MusicNote
            },
        )
        Column(Modifier.padding(start = 16.dp).weight(1f)) {
            Text(text = target.kind.infoTitle(), style = MaterialTheme.typography.titleLargeEmphasized)
            Text(
                text = target.title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The rows, selectable so a path or name can be copied. */
@Composable
private fun Sections(details: ItemDetails) {
    val sections = remember(details) { infoSections(details) }
    SelectionContainer {
        Column {
            sections.forEach { section ->
                Text(
                    text = section.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 20.dp, bottom = 4.dp),
                )
                section.rows.forEach { (label, value) ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(LABEL_WEIGHT),
                        )
                        Text(
                            text = value,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f - LABEL_WEIGHT),
                        )
                    }
                }
            }
        }
    }
}

private const val LABEL_WEIGHT = 0.32f
