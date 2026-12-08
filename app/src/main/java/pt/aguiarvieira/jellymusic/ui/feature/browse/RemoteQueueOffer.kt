package pt.aguiarvieira.jellymusic.ui.feature.browse

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import pt.aguiarvieira.jellymusic.domain.model.RemoteQueue
import pt.aguiarvieira.jellymusic.playback.PlaybackConnection
import pt.aguiarvieira.jellymusic.playback.RemoteQueueSync
import javax.inject.Inject

/** Offers to continue a queue another client saved on the server (Subsonic play-queue sync). */
@HiltViewModel
class RemoteQueueViewModel @Inject constructor(
    private val remoteQueueSync: RemoteQueueSync,
    private val playbackConnection: PlaybackConnection,
) : ViewModel() {

    private val _offer = MutableStateFlow<RemoteQueue?>(null)
    val offer = _offer.asStateFlow()

    private var dismissed: Long? = null

    /** Looks for a newer server-side queue; skipped while something is playing here. */
    fun check() {
        if (playbackConnection.state.value.isPlaying) return
        viewModelScope.launch {
            val remote = remoteQueueSync.newerRemoteQueue()
            _offer.value = remote?.takeIf { it.changedAtMs != dismissed }
        }
    }

    fun accept() {
        val remote = _offer.value ?: return
        _offer.value = null
        playbackConnection.playTracks(remote.tracks, remote.currentIndex, remote.positionMs)
    }

    fun dismiss() {
        dismissed = _offer.value?.changedAtMs
        _offer.value = null
    }
}

/** Checks on every resume and shows the offer as a snackbar on [hostState]. */
@Composable
fun RemoteQueueOffer(hostState: SnackbarHostState, viewModel: RemoteQueueViewModel = hiltViewModel()) {
    LifecycleResumeEffect(Unit) {
        viewModel.check()
        onPauseOrDispose { }
    }
    val offer by viewModel.offer.collectAsStateWithLifecycle()
    LaunchedEffect(offer) {
        val remote = offer ?: return@LaunchedEffect
        val track = remote.tracks.getOrNull(remote.currentIndex)?.name
        val from = remote.changedBy?.takeIf { it.isNotBlank() }?.let { " from $it" }.orEmpty()
        val result = hostState.showSnackbar(
            message = "Continue your queue$from?" + (track?.let { " ($it)" } ?: ""),
            actionLabel = "Continue",
            withDismissAction = true,
            duration = SnackbarDuration.Long,
        )
        if (result == SnackbarResult.ActionPerformed) viewModel.accept() else viewModel.dismiss()
    }
}
