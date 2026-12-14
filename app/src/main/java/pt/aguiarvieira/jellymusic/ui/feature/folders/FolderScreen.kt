package pt.aguiarvieira.jellymusic.ui.feature.folders

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import pt.aguiarvieira.jellymusic.domain.model.FolderContents
import pt.aguiarvieira.jellymusic.domain.model.QueueSource
import pt.aguiarvieira.jellymusic.domain.model.QueueSourceType
import pt.aguiarvieira.jellymusic.domain.repository.MusicRepository
import pt.aguiarvieira.jellymusic.ui.common.ContentState
import pt.aguiarvieira.jellymusic.ui.common.toContentState
import pt.aguiarvieira.jellymusic.ui.components.SourcePlayButton
import pt.aguiarvieira.jellymusic.ui.components.TrackRow
import pt.aguiarvieira.jellymusic.ui.components.bottomInset
import pt.aguiarvieira.jellymusic.ui.components.withoutBottom
import pt.aguiarvieira.jellymusic.ui.feature.player.MiniPlayer
import pt.aguiarvieira.jellymusic.ui.feature.player.PlaybackViewModel
import pt.aguiarvieira.jellymusic.ui.navigation.Routes
import javax.inject.Inject

@HiltViewModel
class FolderViewModel @Inject constructor(
    private val musicRepository: MusicRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val args = savedStateHandle.toRoute<Routes.FolderDetail>()
    val title: String = args.folderName
    val folderId: String = args.folderId

    private val _contents = MutableStateFlow<ContentState<FolderContents>>(ContentState.Loading)
    val contents = _contents.asStateFlow()

    init {
        viewModelScope.launch { _contents.value = musicRepository.getFolder(args.folderId).toContentState() }
    }
}

/** One server folder: its subfolders, then its tracks (with Play / Shuffle for the tracks). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderScreen(
    onBack: () -> Unit,
    onOpenFolder: (String, String) -> Unit,
    onAlbumClick: (String, String, String?) -> Unit,
    onArtistClick: (String, String) -> Unit,
    onExpandPlayer: () -> Unit,
    viewModel: FolderViewModel = hiltViewModel(),
    playbackViewModel: PlaybackViewModel = hiltViewModel(),
) {
    val contents by viewModel.contents.collectAsStateWithLifecycle()
    val folderSource = remember(viewModel) {
        QueueSource(QueueSourceType.FOLDER, viewModel.folderId, viewModel.title)
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(viewModel.title, style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        bottomBar = { MiniPlayer(onExpand = onExpandPlayer) },
    ) { padding ->
        val modifier = Modifier.fillMaxSize().padding(padding.withoutBottom())
        when (val state = contents) {
            ContentState.Loading -> Box(modifier, contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            is ContentState.Error -> Box(modifier, contentAlignment = Alignment.Center) {
                Text(state.message, color = MaterialTheme.colorScheme.error)
            }
            is ContentState.Data -> {
                val folder = state.value
                LazyColumn(modifier = modifier, contentPadding = padding.bottomInset()) {
                    if (folder.tracks.isNotEmpty()) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                SourcePlayButton(
                                    type = QueueSourceType.FOLDER,
                                    id = folderSource.id,
                                    onPlay = { playbackViewModel.play(folder.tracks, 0, folderSource) },
                                    onTogglePlayback = playbackViewModel::togglePlayPause,
                                )
                                FilledTonalButton(onClick = { playbackViewModel.playShuffled(folder.tracks, folderSource) }) {
                                    Icon(Icons.Filled.Shuffle, contentDescription = null, Modifier.size(18.dp))
                                    Text("Shuffle", modifier = Modifier.padding(start = 8.dp))
                                }
                            }
                        }
                    }
                    folderItems(folder.folders) { onOpenFolder(it.id, it.name) }
                    itemsIndexed(folder.tracks, key = { _, track -> "track-${track.id}" }) { index, track ->
                        TrackRow(
                            track = track,
                            onClick = { playbackViewModel.play(folder.tracks, index, folderSource) },
                            showArtwork = true,
                            onGoToAlbum = { t -> t.albumId?.let { onAlbumClick(it, t.album.orEmpty(), t.artworkUrl) } },
                            onGoToArtist = { t -> t.artistId?.let { onArtistClick(it, t.artist.orEmpty()) } },
                        )
                    }
                    if (folder.folders.isEmpty() && folder.tracks.isEmpty()) {
                        item {
                            Text(
                                "Empty folder",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(24.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
