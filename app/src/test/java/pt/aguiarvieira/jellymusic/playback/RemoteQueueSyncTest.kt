package pt.aguiarvieira.jellymusic.playback

import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import pt.aguiarvieira.jellymusic.data.settings.QueueStore
import pt.aguiarvieira.jellymusic.domain.model.BackendCapabilities
import pt.aguiarvieira.jellymusic.domain.model.PersistedQueue
import pt.aguiarvieira.jellymusic.domain.model.QueueTrack
import pt.aguiarvieira.jellymusic.domain.model.RemoteQueue
import pt.aguiarvieira.jellymusic.domain.model.Track
import pt.aguiarvieira.jellymusic.domain.repository.MusicRepository

class RemoteQueueSyncTest {

    private val repository = mockk<MusicRepository>()
    private val queueStore = mockk<QueueStore>()

    private fun track(id: String) = Track(id, id, null, null, null, null, null, null, null, null)

    private fun remote(vararg ids: String, index: Int = 0, changedAt: Long = 2_000) =
        RemoteQueue(ids.map(::track), index, positionMs = 0, changedAtMs = changedAt, changedBy = "other")

    private fun local(vararg ids: String, index: Int = 0, savedAt: Long = 1_000) =
        PersistedQueue(ids.map { QueueTrack(it, it, "") }, index, positionMs = 0, savedAtMs = savedAt)

    private fun sync(queueSync: Boolean = true, remote: RemoteQueue?, local: PersistedQueue?): RemoteQueueSync {
        every { repository.capabilities } returns MutableStateFlow(BackendCapabilities(queueSync = queueSync))
        coEvery { repository.getRemoteQueue() } returns Result.success(remote)
        coEvery { queueStore.load() } returns local
        return RemoteQueueSync(repository, queueStore)
    }

    @Test
    fun `offers a different newer queue`() = runTest {
        assertNotNull(sync(remote = remote("a", "b"), local = local("x")).newerRemoteQueue())
    }

    @Test
    fun `offers when nothing is saved locally`() = runTest {
        assertNotNull(sync(remote = remote("a"), local = null).newerRemoteQueue())
    }

    @Test
    fun `ignores the same queue at the same track`() = runTest {
        assertNull(sync(remote = remote("a", "b", index = 1), local = local("a", "b", index = 1)).newerRemoteQueue())
    }

    @Test
    fun `ignores an older remote queue`() = runTest {
        assertNull(sync(remote = remote("a", changedAt = 500), local = local("x", savedAt = 1_000)).newerRemoteQueue())
    }

    @Test
    fun `does nothing without queue sync`() = runTest {
        assertNull(sync(queueSync = false, remote = remote("a"), local = null).newerRemoteQueue())
    }
}
