package pt.aguiarvieira.jellymusic.playback

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import pt.aguiarvieira.jellymusic.data.settings.QueueStore
import pt.aguiarvieira.jellymusic.domain.model.PersistedQueue
import pt.aguiarvieira.jellymusic.domain.model.RemoteQueue
import pt.aguiarvieira.jellymusic.domain.repository.MusicRepository
import javax.inject.Inject
import javax.inject.Singleton

private const val MS_PER_SECOND = 1000L

/**
 * Mirrors the play queue to the server (Subsonic `savePlayQueue`) so another device or client can
 * carry on from it, and finds queues other clients saved after ours. A no-op on servers without
 * queue sync.
 */
@Singleton
class RemoteQueueSync @Inject constructor(
    private val musicRepository: MusicRepository,
    private val queueStore: QueueStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private data class Sent(val ids: List<String>, val current: String?, val positionSec: Long)

    @Volatile
    private var lastSent: Sent? = null

    private val enabled: Boolean get() = musicRepository.capabilities.value.queueSync

    /** Saves [queue] on the server, unless it's what we last sent (same tracks, spot and second). */
    fun push(queue: PersistedQueue) {
        if (!enabled) return
        val ids = queue.items.map { it.id }
        val current = ids.getOrNull(queue.index)
        val sent = Sent(ids, current, queue.positionMs / MS_PER_SECOND)
        if (sent == lastSent) return
        lastSent = sent
        scope.launch {
            musicRepository.saveRemoteQueue(ids, current, queue.positionMs).onFailure { lastSent = null }
        }
    }

    /**
     * The server's saved queue, when it's a *different* queue (or another track of it) saved after
     * this device last saved its own — i.e. something worth offering to continue. Null otherwise.
     */
    suspend fun newerRemoteQueue(): RemoteQueue? {
        if (!enabled) return null
        val remote = musicRepository.getRemoteQueue().getOrNull() ?: return null
        return remote.takeIf { isWorthOffering(it, queueStore.load()) }
    }

    private fun isWorthOffering(remote: RemoteQueue, local: PersistedQueue?): Boolean {
        val remoteIds = remote.tracks.map { it.id }
        val currentId = remoteIds.getOrNull(remote.currentIndex)
        // Ours, echoed back (compared by content, so server/device clock skew doesn't matter).
        val echoesOurs = lastSent?.let { it.ids == remoteIds && it.current == currentId } == true
        val sameAsLocal = local != null && local.items.map { it.id } == remoteIds && local.index == remote.currentIndex
        val olderThanLocal = local != null && local.savedAtMs > 0 && remote.changedAtMs <= local.savedAtMs
        return !echoesOurs && !sameAsLocal && !olderThanLocal
    }
}
