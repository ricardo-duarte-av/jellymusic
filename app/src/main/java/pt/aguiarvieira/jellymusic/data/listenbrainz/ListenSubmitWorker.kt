package pt.aguiarvieira.jellymusic.data.listenbrainz

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/**
 * Sends the queued ListenBrainz listens once there's a connection. WorkManager retries with backoff
 * on network or server trouble, and reruns after process death. Dependencies come through a Hilt
 * [EntryPoint], like [pt.aguiarvieira.jellymusic.data.download.DownloadWorker].
 */
class ListenSubmitWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Deps {
        fun scrobbler(): ListenBrainzScrobbler
    }

    override suspend fun doWork(): Result {
        val scrobbler = EntryPointAccessors.fromApplication(applicationContext, Deps::class.java).scrobbler()
        return if (scrobbler.submitPending()) Result.success() else Result.retry()
    }

    companion object {
        const val WORK_NAME = "listenbrainz-submit"
    }
}
