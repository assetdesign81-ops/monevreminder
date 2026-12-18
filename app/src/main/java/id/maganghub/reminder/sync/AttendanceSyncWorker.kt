package id.maganghub.reminder.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class AttendanceSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return when (MagangHubSyncManager.syncNow(applicationContext)) {
            is SyncOutcome.Synced,
            is SyncOutcome.NotConnected,
            is SyncOutcome.SessionExpired -> Result.success()
            is SyncOutcome.Failed -> Result.retry()
        }
    }
}
