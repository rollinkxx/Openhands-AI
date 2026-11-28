package dev.rollink.chat.service

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.rollink.chat.App
import java.util.concurrent.TimeUnit

/** A transient failure must be retried, not waited out for another 15 minutes. */
internal suspend fun syncResult(sync: suspend () -> Unit): ListenableWorker.Result = runCatching { sync() }
    .fold(
        onSuccess = { ListenableWorker.Result.success() },
        onFailure = { ListenableWorker.Result.retry() },
    )

/** Safety net when the system kills the foreground service: catch up every 15 minutes. */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as App
        app.container.repo.start()
        if (!app.container.repo.isSignedIn()) return Result.success()
        return syncResult { app.container.repo.syncNow() }
    }

    companion object {
        private const val UNIQUE_NAME = "rollink.catchup"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
