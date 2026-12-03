package pt.aguiarvieira.jellymusic.data.listenbrainz

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import pt.aguiarvieira.jellymusic.core.network.NetworkMonitor
import pt.aguiarvieira.jellymusic.core.util.Logx
import pt.aguiarvieira.jellymusic.data.db.PendingListenDao
import pt.aguiarvieira.jellymusic.data.db.PendingListenEntity
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "ListenBrainz"

/** Listens per request. The API allows far more; this keeps each request small. */
private const val BATCH_SIZE = 100

/**
 * On mobile data, how long a listen may wait for the radio to be up anyway before it's sent on its
 * own (mirrors PlaybackReporter's batching). On Wi-Fi listens are sent straight away.
 */
private const val METERED_DELAY_MINUTES = 4L

/**
 * Records listens to ListenBrainz. Every finished listen goes into a Room queue first and is sent by
 * [ListenSubmitWorker], which waits for a connection, so offline plays aren't lost. ListenBrainz
 * ignores a listen with the same time and track as one it already has, so a resend after an
 * interrupted request is harmless.
 */
@Singleton
class ListenBrainzScrobbler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val account: ListenBrainzAccount,
    private val api: ListenBrainzApi,
    private val dao: PendingListenDao,
    private val networkMonitor: NetworkMonitor,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val submitMutex = Mutex()

    val pendingCount: Flow<Int> = dao.observeCount()

    /** Tells ListenBrainz what's playing now. Best-effort, and skipped on mobile data to save battery. */
    fun playingNow(metadata: ListenMetadata) {
        scope.launch {
            val connection = account.load()?.takeUnless { it.tokenRejected } ?: return@launch
            if (networkMonitor.isActiveNetworkMetered()) return@launch
            if (api.playingNow(connection.token, metadata) == SubmitResult.Unauthorized) {
                account.markTokenRejected()
            }
        }
    }

    /** Queues a finished listen and schedules sending it. Ignored when no account is connected. */
    fun recordListen(listen: Listen) {
        scope.launch {
            if (account.load() == null) return@launch
            val meta = listen.metadata
            dao.insert(
                PendingListenEntity(
                    listenedAt = listen.listenedAt,
                    trackName = meta.trackName,
                    artistName = meta.artistName,
                    releaseName = meta.releaseName,
                    durationMs = meta.durationMs,
                ),
            )
            Logx.d(TAG, "Queued listen: ${meta.artistName} – ${meta.trackName}")
            schedule(immediate = !networkMonitor.isActiveNetworkMetered())
        }
    }

    /** Sends queued listens now, e.g. when the radio is already up for a download, or on pause. */
    fun flush() {
        scope.launch {
            if (account.load() != null && dao.count() > 0) schedule(immediate = true)
        }
    }

    /**
     * Sends everything queued. Called by [ListenSubmitWorker]; returns false when it should retry
     * later (network or server trouble).
     */
    suspend fun submitPending(): Boolean = submitMutex.withLock { submitQueued() }

    private suspend fun submitQueued(): Boolean {
        val connection = account.load()?.takeUnless { it.tokenRejected } ?: return true
        var outcome: SubmitResult = SubmitResult.Ok
        while (outcome == SubmitResult.Ok) {
            val batch = dao.oldest(BATCH_SIZE)
            if (batch.isEmpty()) break
            outcome = when (val result = api.submitListens(connection.token, batch.map { it.toListen() })) {
                SubmitResult.Ok -> {
                    dao.delete(batch.map { it.id })
                    result
                }
                // Something in the batch is malformed: send one at a time and drop only the bad ones.
                SubmitResult.Rejected -> submitOneByOne(connection.token, batch)
                else -> result
            }
        }
        if (outcome == SubmitResult.Unauthorized) account.markTokenRejected()
        return outcome != SubmitResult.Retry
    }

    /** Sends [batch] a listen at a time, dropping any the server refuses. Stops at the first other failure. */
    private suspend fun submitOneByOne(token: String, batch: List<PendingListenEntity>): SubmitResult {
        for (listen in batch) {
            when (val result = api.submitListens(token, listOf(listen.toListen()))) {
                SubmitResult.Ok, SubmitResult.Rejected -> dao.delete(listOf(listen.id))
                else -> return result
            }
        }
        return SubmitResult.Ok
    }

    /** Checks [token] and, if valid, connects that account. Returns the username, or null if invalid. */
    suspend fun connect(token: String): String? {
        val userName = api.validateToken(token) ?: return null
        account.save(userName, token)
        flush()
        return userName
    }

    /** Forgets the account and drops any listens still queued for it. */
    suspend fun disconnect() {
        account.clear()
        WorkManager.getInstance(context).cancelUniqueWork(ListenSubmitWorker.WORK_NAME)
        submitMutex.withLock {
            while (true) {
                val batch = dao.oldest(BATCH_SIZE)
                if (batch.isEmpty()) break
                dao.delete(batch.map { it.id })
            }
        }
    }

    private fun schedule(immediate: Boolean) {
        val request = OneTimeWorkRequestBuilder<ListenSubmitWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .apply { if (!immediate) setInitialDelay(METERED_DELAY_MINUTES, TimeUnit.MINUTES) }
            .build()
        // Immediate replaces a delayed run; a delayed one leaves whatever is already scheduled alone,
        // so listens on mobile data collect into one send.
        val policy = if (immediate) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
        WorkManager.getInstance(context).enqueueUniqueWork(ListenSubmitWorker.WORK_NAME, policy, request)
    }

    private fun PendingListenEntity.toListen() =
        Listen(listenedAt, ListenMetadata(trackName, artistName, releaseName, durationMs))
}
