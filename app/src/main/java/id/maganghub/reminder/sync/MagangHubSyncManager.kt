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
import id.maganghub.reminder.data.AccountProfile
import id.maganghub.reminder.data.AttendanceRecord
import id.maganghub.reminder.data.AttendanceRecordState
import id.maganghub.reminder.data.ReminderRepository
import id.maganghub.reminder.data.TrackingStatus
import id.maganghub.reminder.network.ApiResult
import id.maganghub.reminder.network.HomeStatusResponse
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

        if (!MagangHubApiClient.hasSessionData(appContext)) {
            val snapshot = repository.loadTrackingSnapshot()
            if (snapshot.profile != null) {
                repository.markSessionExpired()
                MagangHubWidgetProvider.updateAllWidgets(appContext)
                return@withContext SyncOutcome.SessionExpired
            }
            MagangHubWidgetProvider.updateAllWidgets(appContext)
            return@withContext SyncOutcome.NotConnected
        }

        val profileResult = MagangHubApiClient.fetchUserProfile(appContext)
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

        val homeResult = MagangHubApiClient.fetchHomeStatus(appContext)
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

        val outcome = applyVerifiedState(appContext, profile, home)

        // Fetch full internship attendance history so the expandable period calendar matches Monev
        if (profile.participantId.isNotBlank()) {
            val rangeStart = profile.internshipStartDate ?: home.date.minusDays(35)
            val rangeEnd = profile.internshipEndDate ?: home.date.plusDays(35)
            val previousRecords = repository.loadAttendanceRecords()
            val recordsResult = MagangHubApiClient.fetchAttendanceRecords(
                context = appContext,
                participantId = profile.participantId,
                startDate = rangeStart,
                endDate = rangeEnd
            )
            if (recordsResult is ApiResult.Success) {
                if (previousRecords.isNotEmpty()) {
                    val (newlyApproved, newlyRejected) = detectMentorStatusChanges(
                        previousRecords = previousRecords,
                        latestRecords = recordsResult.value
                    )
                    if (newlyApproved.isNotEmpty()) {
                        ReminderNotificationManager.showMentorApprovalNotification(appContext, newlyApproved)
                    }
                    if (newlyRejected.isNotEmpty()) {
                        ReminderNotificationManager.showMentorRejectionNotification(appContext, newlyRejected)
                    }
                }
                repository.saveAttendanceRecords(recordsResult.value)
                repository.mergeAttendedDates(
                    recordsResult.value
                        .filter { it.state != AttendanceRecordState.ABSENT }
                        .map { it.date }
                        .toSet()
                )
            }

            // Fetch submitted daily logs across months from internship start up to current month
            val logMonths = buildMonthsToFetch(
                startDate = profile.internshipStartDate ?: home.date.minusMonths(1),
                upToDate = home.date
            )
            val logsResult = MagangHubApiClient.fetchDailyLogs(
                context = appContext,
                participantId = profile.participantId,
                monthStarts = logMonths
            )
            if (logsResult is ApiResult.Success) {
                repository.saveDailyLogs(logsResult.value)
            }
        }

        // Fetch Kemnaker/MagangHub announcements and notify if brand-new ones arrive
        val announcementsResult = MagangHubApiClient.fetchAnnouncements(appContext)
        if (announcementsResult is ApiResult.Success) {
            val knownIds = repository.loadKnownAnnouncementIds()
            val latest = announcementsResult.value
            if (knownIds.isNotEmpty()) {
                val brandNew = latest.filter { it.id !in knownIds }
                if (brandNew.isNotEmpty()) {
                    ReminderNotificationManager.showNewAnnouncementNotification(
                        context = appContext,
                        latestTitle = brandNew.first().title,
                        newCount = brandNew.size
                    )
                }
            }
            repository.saveAnnouncements(latest)
            if (latest.isNotEmpty()) {
                repository.saveKnownAnnouncementIds(knownIds + latest.map { it.id })
            }
        }

        // Fetch holidays filtered strictly to NATIONAL + user's internship province/regency
        val holidaysResult = MagangHubApiClient.fetchHolidays(
            context = appContext,
            userProvinceCode = profile.provinceCode,
            userRegencyCode = profile.regencyCode
        )
        if (holidaysResult is ApiResult.Success) {
            repository.saveHolidays(holidaysResult.value)
            val windowEnd = home.date.plusDays(14)
            val validSkipped = mutableSetOf<LocalDate>()
            if (home.isHoliday || home.isScheduledOffDay) {
                validSkipped.add(home.date)
            }
            holidaysResult.value
                .filter { !it.date.isBefore(home.date) && !it.date.isAfter(windowEnd) }
                .forEach { validSkipped.add(it.date) }
            // Replace skippedDates cleanly so previously cached non-local regional holidays are purged
            repository.replaceSkippedDates(validSkipped)
            ReminderScheduler.syncSchedule(appContext)
        }

        outcome
    }

    /**
     * Applies profile and/or home JSON captured directly inside WebViewActivity
     * so login and attendance submissions reflect instantly on the app and Home Screen widget.
     */
    fun applyCapturedWebPayloads(
        context: Context,
        profileJson: String?,
        homeJson: String?
    ): SyncOutcome.Synced? {
        val appContext = context.applicationContext
        val repository = ReminderRepository(appContext)

        val parsedProfile = profileJson?.let {
            runCatching { MagangHubApiClient.parseUserProfileJson(it) }.getOrNull()
        }
        if (parsedProfile != null) {
            repository.saveProfile(parsedProfile)
            if (!repository.hasCustomActiveDays() && parsedProfile.offDays.isNotEmpty()) {
                val activeFromServer = DayOfWeek.entries.filterNot { it in parsedProfile.offDays }.toSet()
                if (activeFromServer.isNotEmpty()) {
                    val currentSettings = repository.loadSettings()
                    repository.saveSettings(currentSettings.copy(activeDays = activeFromServer))
                }
            }
        }

        val parsedHome = homeJson?.let {
            runCatching { MagangHubApiClient.parseHomeStatusJson(it) }.getOrNull()
        }

        val effectiveProfile = parsedProfile ?: repository.loadTrackingSnapshot().profile
        return if (effectiveProfile != null && parsedHome != null) {
            applyVerifiedState(appContext, effectiveProfile, parsedHome)
        } else if (parsedProfile != null) {
            MagangHubWidgetProvider.updateAllWidgets(appContext)
            null
        } else {
            null
        }
    }

    private fun applyVerifiedState(
        appContext: Context,
        profile: AccountProfile,
        home: HomeStatusResponse
    ): SyncOutcome.Synced {
        val repository = ReminderRepository(appContext)
        repository.saveProfile(profile)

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

        ReminderScheduler.syncSchedule(appContext)
        MagangHubWidgetProvider.updateAllWidgets(appContext)

        return SyncOutcome.Synced(
            status = status,
            displayName = profile.displayName,
            date = home.date
        )
    }

    fun detectMentorStatusChanges(
        previousRecords: Map<LocalDate, AttendanceRecord>,
        latestRecords: List<AttendanceRecord>
    ): Pair<List<LocalDate>, List<LocalDate>> {
        val newlyApproved = mutableListOf<LocalDate>()
        val newlyRejected = mutableListOf<LocalDate>()

        latestRecords.forEach { current ->
            val previous = previousRecords[current.date]
            val wasPending = previous == null ||
                previous.state == AttendanceRecordState.PRESENT_PENDING ||
                previous.state == AttendanceRecordState.LEAVE_PENDING
            val isNowApproved = current.state == AttendanceRecordState.PRESENT_APPROVED ||
                current.state == AttendanceRecordState.LEAVE_APPROVED

            if (previous != null && wasPending && isNowApproved) {
                newlyApproved.add(current.date)
            }
            if (current.state == AttendanceRecordState.REJECTED &&
                previous?.state != AttendanceRecordState.REJECTED
            ) {
                newlyRejected.add(current.date)
            }
        }

        return Pair(newlyApproved.sorted(), newlyRejected.sorted())
    }

    private fun buildMonthsToFetch(startDate: LocalDate, upToDate: LocalDate): List<LocalDate> {
        val months = mutableListOf<LocalDate>()
        var cursor = startDate.withDayOfMonth(1)
        val limit = upToDate.withDayOfMonth(1)
        while (!cursor.isAfter(limit) && months.size < 8) {
            months.add(cursor)
            cursor = cursor.plusMonths(1)
        }
        if (months.isEmpty()) {
            months.add(limit)
        }
        return months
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
