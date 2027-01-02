package pt.aguiarvieira.jellymusic.data.download

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/**
 * Runs [DownloadRepairer] in the background. Scheduled once per app start with a network
 * constraint, so when the app starts offline the pass simply waits until a connection appears.
 */
class DownloadRepairWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Deps {
        fun downloadRepairer(): DownloadRepairer
    }

    override suspend fun doWork(): Result {
        EntryPointAccessors.fromApplication(applicationContext, Deps::class.java)
            .downloadRepairer()
            .repair()
        return Result.success()
    }

    companion object {
        const val WORK_NAME = "music_download_repair"
    }
}
