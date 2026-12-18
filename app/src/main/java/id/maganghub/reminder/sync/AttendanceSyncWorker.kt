package id.maganghub.reminder.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import id.maganghub.reminder.notification.ReminderNotificationManager
import id.maganghub.reminder.update.AppUpdateManager
import id.maganghub.reminder.update.UpdateCheckResult

class AttendanceSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val syncOutcome = MagangHubSyncManager.syncNow(applicationContext)

        if (AppUpdateManager.shouldBackgroundCheck(applicationContext)) {
            val updateResult = AppUpdateManager.checkForUpdate(applicationContext)
            if (updateResult is UpdateCheckResult.UpdateAvailable) {
                val version = updateResult.info.versionName
                if (AppUpdateManager.shouldNotifyVersion(applicationContext, version)) {
                    ReminderNotificationManager.showUpdateAvailableNotification(
                        context = applicationContext,
                        versionName = version
                    )
                    AppUpdateManager.markVersionNotified(applicationContext, version)
                }
            }
        }

        return when (syncOutcome) {
            is SyncOutcome.Synced,
            is SyncOutcome.NotConnected,
            is SyncOutcome.SessionExpired -> Result.success()
            is SyncOutcome.Failed -> Result.retry()
        }
    }
}
