package id.maganghub.reminder.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.Locale

object MagangHubConstants {
    const val DASHBOARD_URL = "https://monev.maganghub.kemnaker.go.id/dashboard"
    const val API_BASE_URL = "https://monev-api.maganghub.kemnaker.go.id"
    const val ORIGIN_URL = "https://monev.maganghub.kemnaker.go.id"
    const val DEADLINE_HOUR = 23
    const val DEADLINE_MINUTE = 59

    val DEFAULT_ACTIVE_DAYS: Set<DayOfWeek> = setOf(
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
        DayOfWeek.FRIDAY
    )

    val DEFAULT_REMINDER_TIMES: List<ReminderTime> = listOf(
        ReminderTime(21, 0),
        ReminderTime(22, 30),
        ReminderTime(23, 30)
    )
}

data class ReminderTime(
    val hour: Int,
    val minute: Int
) : Comparable<ReminderTime> {
    init {
        require(hour in 0..23) { "Hour must be in 0..23, got $hour" }
        require(minute in 0..59) { "Minute must be in 0..59, got $minute" }
    }

    fun toLocalTime(): LocalTime = LocalTime.of(hour, minute)

    fun formatted(): String = String.format(Locale.US, "%02d:%02d", hour, minute)

    override fun compareTo(other: ReminderTime): Int {
        return compareValuesBy(this, other, { it.hour }, { it.minute })
    }

    companion object {
        fun parseOrNull(raw: String): ReminderTime? {
            val parts = raw.trim().split(":")
            if (parts.size != 2) return null
            val h = parts[0].toIntOrNull() ?: return null
            val m = parts[1].toIntOrNull() ?: return null
            if (h !in 0..23 || m !in 0..59) return null
            return ReminderTime(h, m)
        }
    }
}

enum class EscalationLevel {
    PRIMARY,
    FOLLOW_UP,
    URGENT
}

enum class TrackingStatus {
    NOT_CONNECTED,
    NOT_ATTENDED,
    ATTENDED,
    HOLIDAY_OR_OFF,
    SESSION_EXPIRED
}

data class AccountProfile(
    val displayName: String,
    val companyName: String = "",
    val jobRole: String = "",
    val participantId: String = "",
    val activeInternship: Boolean = true,
    val offDays: Set<DayOfWeek> = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY),
    val internshipStartDate: LocalDate? = null,
    val internshipEndDate: LocalDate? = null,
    val provinceCode: String = "",
    val regencyCode: String = ""
)

enum class AttendanceRecordState {
    PRESENT_APPROVED,
    PRESENT_PENDING,
    LEAVE_APPROVED,
    LEAVE_PENDING,
    REJECTED,
    ABSENT
}

data class AttendanceRecord(
    val date: LocalDate,
    val rawStatus: String,
    val approvalStatus: String,
    val state: AttendanceRecordState
)

data class HolidayRecord(
    val date: LocalDate,
    val name: String,
    val scope: String = "NATIONAL",
    val justification: String = ""
)

data class DailyLogEntry(
    val date: LocalDate,
    val activityLog: String,
    val lessonLearned: String,
    val obstacles: String
)

data class DailyDraft(
    val date: LocalDate = LocalDate.now(),
    val activity: String = "",
    val learning: String = "",
    val obstacles: String = ""
) {
    val isActivityReady: Boolean get() = activity.trim().length >= 100
    val isLearningReady: Boolean get() = learning.trim().length >= 100
    val isObstaclesReady: Boolean get() = obstacles.trim().length >= 100
    val isAllReady: Boolean get() = isActivityReady && isLearningReady && isObstaclesReady
    val hasAnyContent: Boolean
        get() = activity.isNotBlank() || learning.isNotBlank() || obstacles.isNotBlank()
}

data class AnnouncementItem(
    val id: Long,
    val title: String,
    val content: String,
    val type: String = "INFO",
    val createdAt: String = ""
)

data class AccountTrackingSnapshot(
    val profile: AccountProfile? = null,
    val status: TrackingStatus = TrackingStatus.NOT_CONNECTED,
    val statusDate: LocalDate? = null,
    val isHoliday: Boolean = false,
    val isScheduledOffDay: Boolean = false,
    val lastSyncedAtMillis: Long = 0L,
    val lastError: String? = null
) {
    val isConnected: Boolean
        get() = profile != null && status != TrackingStatus.NOT_CONNECTED
}

data class ReminderSettings(
    val enabled: Boolean = true,
    val activeDays: Set<DayOfWeek> = MagangHubConstants.DEFAULT_ACTIVE_DAYS,
    val reminderTimes: List<ReminderTime> = MagangHubConstants.DEFAULT_REMINDER_TIMES
)

data class ScheduledAlarm(
    val triggerAt: ZonedDateTime,
    val targetDate: LocalDate,
    val slotIndex: Int,
    val totalSlots: Int,
    val escalationLevel: EscalationLevel
)

data class AppUpdateInfo(
    val versionName: String,
    val title: String,
    val releaseNotes: String,
    val releasePageUrl: String,
    val apkDownloadUrl: String?,
    val apkFileName: String,
    val apkSizeBytes: Long
)

data class ReminderUiState(
    val settings: ReminderSettings = ReminderSettings(),
    val tracking: AccountTrackingSnapshot = AccountTrackingSnapshot(),
    val attendedDates: Set<LocalDate> = emptySet(),
    val skippedDates: Set<LocalDate> = emptySet(),
    val attendanceRecords: Map<LocalDate, AttendanceRecord> = emptyMap(),
    val holidays: Map<LocalDate, HolidayRecord> = emptyMap(),
    val dailyLogs: Map<LocalDate, DailyLogEntry> = emptyMap(),
    val dailyDraft: DailyDraft = DailyDraft(),
    val announcements: List<AnnouncementItem> = emptyList(),
    val readAnnouncementIds: Set<Long> = emptySet(),
    val todayAttendedTime: String? = null,
    val nextAlarm: ScheduledAlarm? = null,
    val isSyncing: Boolean = false,
    val availableUpdate: AppUpdateInfo? = null,
    val isCheckingUpdate: Boolean = false,
    val downloadProgress: Float? = null
)
