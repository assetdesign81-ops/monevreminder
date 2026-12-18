package id.maganghub.reminder.sync

import android.content.Context
import android.webkit.CookieManager
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import id.maganghub.reminder.alarm.ReminderScheduler
import id.maganghub.reminder.data.ReminderRepository
import id.maganghub.reminder.data.TrackingStatus
import id.maganghub.reminder.network.ApiResult
import id.maganghub.reminder.network.MagangHubApiClient
import id.maganghub.reminder.notification.ReminderNotificationManager
import id.maganghub.reminder.widget.MagangHubWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.concurrent.TimeUnit

sealed class SyncOutcome {
    data class Synced(
        val status: TrackingStatus,
        val displayName: String,
        val date: LocalDate
    ) : SyncOutcome()

    data object NotConnected : SyncOutcome()
    data object SessionExpired : SyncOutcome()
    data class Failed(val message: String) : SyncOutcome()
}

object MagangHubSyncManager {

    private const val PERIODIC_WORK_NAME = "maganghub_attendance_periodic_sync"
    private const val IMMEDIATE_WORK_NAME = "maganghub_attendance_immediate_sync"

    suspend fun syncNow(context: Context): SyncOutcome = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val repository = ReminderRepository(appContext)

        if (!MagangHubApiClient.hasSessionCookies()) {
            val snapshot = repository.loadTrackingSnapshot()
            if (snapshot.profile != null) {
                repository.markSessionExpired()
                MagangHubWidgetProvider.updateAllWidgets(appContext)
                return@withContext SyncOutcome.SessionExpired
            }
            MagangHubWidgetProvider.updateAllWidgets(appContext)
            return@withContext SyncOutcome.NotConnected
        }

        val profileResult = MagangHubApiClient.fetchUserProfile()
        val profile = when (profileResult) {
            is ApiResult.Success -> profileResult.value
            is ApiResult.Unauthorized -> {
                repository.markSessionExpired()
                MagangHubWidgetProvider.updateAllWidgets(appContext)
                return@withContext SyncOutcome.SessionExpired
            }
            is ApiResult.NetworkError -> {
                repository.saveSyncError(profileResult.message)
                MagangHubWidgetProvider.updateAllWidgets(appContext)
                return@withContext SyncOutcome.Failed(profileResult.message)
            }
        }

        val homeResult = MagangHubApiClient.fetchHomeStatus()
        val home = when (homeResult) {
            is ApiResult.Success -> homeResult.value
            is ApiResult.Unauthorized -> {
                repository.markSessionExpired()
                MagangHubWidgetProvider.updateAllWidgets(appContext)
                return@withContext SyncOutcome.SessionExpired
            }
            is ApiResult.NetworkError -> {
                repository.saveSyncError(homeResult.message)
                MagangHubWidgetProvider.updateAllWidgets(appContext)
                return@withContext SyncOutcome.Failed(homeResult.message)
            }
        }

        repository.saveProfile(profile)

        // Apply server off_days automatically if user hasn't manually customized active days
        if (!repository.hasCustomActiveDays() && profile.offDays.isNotEmpty()) {
            val activeFromServer = DayOfWeek.entries.filterNot { it in profile.offDays }.toSet()
            if (activeFromServer.isNotEmpty()) {
                val currentSettings = repository.loadSettings()
                repository.saveSettings(currentSettings.copy(activeDays = activeFromServer))
            }
        }

        val status = when {
            home.hasAttendance -> {
                repository.markAttended(home.date)
                repository.unmarkSkippedDate(home.date)
                ReminderNotificationManager.dismissReminder(appContext)
                TrackingStatus.ATTENDED
            }
            home.isHoliday || home.isScheduledOffDay -> {
                repository.markSkippedDate(home.date)
                ReminderNotificationManager.dismissReminder(appContext)
                TrackingStatus.HOLIDAY_OR_OFF
            }
            else -> {
                repository.unmarkAttended(home.date)
                repository.unmarkSkippedDate(home.date)
                TrackingStatus.NOT_ATTENDED
            }
        }

        repository.saveTrackingResult(
            status = status,
            statusDate = home.date,
            isHoliday = home.isHoliday,
            isScheduledOffDay = home.isScheduledOffDay,
            errorMessage = null
        )

        // Best-effort fetch of last 7 days so the mini tracker reflects real MagangHub history
        if (profile.participantId.isNotBlank()) {
            val recentResult = MagangHubApiClient.fetchRecentAttendedDates(
                participantId = profile.participantId,
                startDate = home.date.minusDays(7),
                endDate = home.date
            )
            if (recentResult is ApiResult.Success) {
                repository.mergeAttendedDates(recentResult.value)
            }
        }

        // Re-evaluate alarm schedule: arm evening alarms if NOT_ATTENDED, cancel today's if ATTENDED
        ReminderScheduler.syncSchedule(appContext)
        MagangHubWidgetProvider.updateAllWidgets(appContext)

        SyncOutcome.Synced(
            status = status,
            displayName = profile.displayName,
            date = home.date
        )
    }

    fun disconnectAccount(context: Context) {
        val appContext = context.applicationContext
        val repository = ReminderRepository(appContext)
        repository.clearAccountData()
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
        ReminderNotificationManager.dismissReminder(appContext)
        ReminderScheduler.syncSchedule(appContext)
        MagangHubWidgetProvider.updateAllWidgets(appContext)
    }

    fun schedulePeriodicSync(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<AttendanceSyncWorker>(
            30L,
            TimeUnit.MINUTES
        )
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun enqueueImmediateSync(context: Context) {
        val request = OneTimeWorkRequestBuilder<AttendanceSyncWorker>().build()
        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            IMMEDIATE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }
}
