package id.maganghub.reminder.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class ReminderRepository(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSettings(): ReminderSettings {
        val enabled = prefs.getBoolean(KEY_ENABLED, true)

        val rawDays = prefs.getString(KEY_ACTIVE_DAYS, null)
        val activeDays = if (rawDays == null) {
            MagangHubConstants.DEFAULT_ACTIVE_DAYS
        } else {
            rawDays.split(",")
                .mapNotNull { it.trim().toIntOrNull() }
                .filter { it in 1..7 }
                .map { DayOfWeek.of(it) }
                .toSet()
        }

        val rawTimes = prefs.getString(KEY_REMINDER_TIMES, null)
        val reminderTimes = if (rawTimes == null) {
            MagangHubConstants.DEFAULT_REMINDER_TIMES
        } else {
            rawTimes.split(",")
                .mapNotNull { ReminderTime.parseOrNull(it) }
                .distinct()
                .sorted()
        }

        return ReminderSettings(
            enabled = enabled,
            activeDays = activeDays,
            reminderTimes = reminderTimes
        )
    }

    fun hasCustomActiveDays(): Boolean {
        return prefs.getBoolean(KEY_CUSTOM_ACTIVE_DAYS, false)
    }

    fun saveSettings(settings: ReminderSettings, markDaysCustomized: Boolean = false) {
        val sortedTimes = settings.reminderTimes.distinct().sorted()
        val encodedDays = settings.activeDays
            .sortedBy { it.value }
            .joinToString(",") { it.value.toString() }
        val encodedTimes = sortedTimes.joinToString(",") { it.formatted() }

        prefs.edit().apply {
            putBoolean(KEY_ENABLED, settings.enabled)
            putString(KEY_ACTIVE_DAYS, encodedDays)
            putString(KEY_REMINDER_TIMES, encodedTimes)
            if (markDaysCustomized) {
                putBoolean(KEY_CUSTOM_ACTIVE_DAYS, true)
            }
            apply()
        }
    }

    fun loadTrackingSnapshot(): AccountTrackingSnapshot {
        val name = prefs.getString(KEY_PROFILE_NAME, null)?.takeIf { it.isNotBlank() }
        val profile = if (name != null) {
            val rawOffDays = prefs.getString(KEY_PROFILE_OFF_DAYS, "") ?: ""
            val offDays = rawOffDays.split(",")
                .mapNotNull { it.trim().toIntOrNull() }
                .filter { it in 1..7 }
                .map { DayOfWeek.of(it) }
                .toSet()
            AccountProfile(
                displayName = name,
                companyName = prefs.getString(KEY_PROFILE_COMPANY, "") ?: "",
                jobRole = prefs.getString(KEY_PROFILE_ROLE, "") ?: "",
                participantId = prefs.getString(KEY_PROFILE_PARTICIPANT_ID, "") ?: "",
                activeInternship = prefs.getBoolean(KEY_PROFILE_ACTIVE, true),
                offDays = offDays,
                internshipStartDate = prefs.getString(KEY_PROFILE_START_DATE, null)
                    ?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
                internshipEndDate = prefs.getString(KEY_PROFILE_END_DATE, null)
                    ?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
                provinceCode = prefs.getString(KEY_PROFILE_PROVINCE_CODE, "") ?: "",
                regencyCode = prefs.getString(KEY_PROFILE_REGENCY_CODE, "") ?: ""
            )
        } else {
            null
        }

        val rawStatus = prefs.getString(KEY_TRACKING_STATUS, TrackingStatus.NOT_CONNECTED.name)
        val storedStatus = runCatching {
            TrackingStatus.valueOf(rawStatus ?: TrackingStatus.NOT_CONNECTED.name)
        }.getOrDefault(TrackingStatus.NOT_CONNECTED)

        val statusDate = prefs.getString(KEY_TRACKING_DATE, null)
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

        val today = LocalDate.now()
        // If cached status belongs to a previous calendar day, treat today as pending until synced
        val effectiveStatus = when {
            profile == null -> TrackingStatus.NOT_CONNECTED
            storedStatus == TrackingStatus.SESSION_EXPIRED -> TrackingStatus.SESSION_EXPIRED
            statusDate != null && statusDate == today -> storedStatus
            today in loadAttendedDates() -> TrackingStatus.ATTENDED
            today in loadSkippedDates() -> TrackingStatus.HOLIDAY_OR_OFF
            today.dayOfWeek !in loadSettings().activeDays -> TrackingStatus.HOLIDAY_OR_OFF
            else -> TrackingStatus.NOT_ATTENDED
        }

        return AccountTrackingSnapshot(
            profile = profile,
            status = effectiveStatus,
            statusDate = statusDate,
            isHoliday = statusDate == today && prefs.getBoolean(KEY_TRACKING_IS_HOLIDAY, false),
            isScheduledOffDay = statusDate == today && prefs.getBoolean(KEY_TRACKING_IS_OFF_DAY, false),
            lastSyncedAtMillis = prefs.getLong(KEY_LAST_SYNC_MILLIS, 0L),
            lastError = prefs.getString(KEY_LAST_SYNC_ERROR, null)
        )
    }

    fun saveProfile(profile: AccountProfile) {
        val encodedOffDays = profile.offDays
            .sortedBy { it.value }
            .joinToString(",") { it.value.toString() }

        prefs.edit()
            .putString(KEY_PROFILE_NAME, profile.displayName)
            .putString(KEY_PROFILE_COMPANY, profile.companyName)
            .putString(KEY_PROFILE_ROLE, profile.jobRole)
            .putString(KEY_PROFILE_PARTICIPANT_ID, profile.participantId)
            .putBoolean(KEY_PROFILE_ACTIVE, profile.activeInternship)
            .putString(KEY_PROFILE_OFF_DAYS, encodedOffDays)
            .apply {
                if (profile.internshipStartDate != null) {
                    putString(KEY_PROFILE_START_DATE, profile.internshipStartDate.toString())
                }
                if (profile.internshipEndDate != null) {
                    putString(KEY_PROFILE_END_DATE, profile.internshipEndDate.toString())
                }
                putString(KEY_PROFILE_PROVINCE_CODE, profile.provinceCode)
                putString(KEY_PROFILE_REGENCY_CODE, profile.regencyCode)
            }
            .apply()
    }

    fun saveTrackingResult(
        status: TrackingStatus,
        statusDate: LocalDate,
        isHoliday: Boolean,
        isScheduledOffDay: Boolean,
        syncedAtMillis: Long = System.currentTimeMillis(),
        errorMessage: String? = null
    ) {
        prefs.edit()
            .putString(KEY_TRACKING_STATUS, status.name)
            .putString(KEY_TRACKING_DATE, statusDate.toString())
            .putBoolean(KEY_TRACKING_IS_HOLIDAY, isHoliday)
            .putBoolean(KEY_TRACKING_IS_OFF_DAY, isScheduledOffDay)
            .putLong(KEY_LAST_SYNC_MILLIS, syncedAtMillis)
            .putString(KEY_LAST_SYNC_ERROR, errorMessage)
            .apply()
    }

    fun saveSyncError(errorMessage: String) {
        prefs.edit()
            .putString(KEY_LAST_SYNC_ERROR, errorMessage)
            .apply()
    }

    fun markSessionExpired() {
        prefs.edit()
            .putString(KEY_TRACKING_STATUS, TrackingStatus.SESSION_EXPIRED.name)
            .putString(KEY_LAST_SYNC_ERROR, "Sesi login MagangHub habis. Silakan login ulang.")
            .apply()
    }

    fun saveAccessToken(token: String?) {
        val cleaned = token?.trim()?.removePrefix("Bearer ")?.removePrefix("bearer ")?.trim()
        prefs.edit().apply {
            if (cleaned.isNullOrBlank()) {
                remove(KEY_ACCESS_TOKEN)
            } else {
                putString(KEY_ACCESS_TOKEN, cleaned)
            }
            apply()
        }
    }

    fun getAccessToken(): String? {
        return prefs.getString(KEY_ACCESS_TOKEN, null)?.takeIf { it.isNotBlank() }
    }

    fun clearAccountData() {
        prefs.edit()
            .remove(KEY_ACCESS_TOKEN)
            .remove(KEY_PROFILE_NAME)
            .remove(KEY_PROFILE_COMPANY)
            .remove(KEY_PROFILE_ROLE)
            .remove(KEY_PROFILE_PARTICIPANT_ID)
            .remove(KEY_PROFILE_ACTIVE)
            .remove(KEY_PROFILE_OFF_DAYS)
            .remove(KEY_PROFILE_START_DATE)
            .remove(KEY_PROFILE_END_DATE)
            .remove(KEY_PROFILE_PROVINCE_CODE)
            .remove(KEY_PROFILE_REGENCY_CODE)
            .remove(KEY_ATTENDANCE_RECORDS_JSON)
            .remove(KEY_HOLIDAYS_JSON)
            .remove(KEY_DAILY_LOGS_JSON)
            .remove(KEY_ANNOUNCEMENTS_JSON)
            .remove(KEY_READ_ANNOUNCEMENT_IDS)
            .remove(KEY_KNOWN_ANNOUNCEMENT_IDS)
            .remove(KEY_SKIPPED_DATES)
            .putString(KEY_TRACKING_STATUS, TrackingStatus.NOT_CONNECTED.name)
            .remove(KEY_TRACKING_DATE)
            .remove(KEY_TRACKING_IS_HOLIDAY)
            .remove(KEY_TRACKING_IS_OFF_DAY)
            .remove(KEY_LAST_SYNC_MILLIS)
            .remove(KEY_LAST_SYNC_ERROR)
            .apply()
    }

    fun loadAttendedDates(): Set<LocalDate> {
        val stored = prefs.getStringSet(KEY_ATTENDED_DATES, emptySet()) ?: emptySet()
        return stored.mapNotNull { raw ->
            runCatching { LocalDate.parse(raw) }.getOrNull()
        }.toSet()
    }

    fun mergeAttendedDates(dates: Set<LocalDate>) {
        if (dates.isEmpty()) return
        val merged = loadAttendedDates().toMutableSet()
        merged.addAll(dates)
        val cutoff = LocalDate.now().minusDays(90)
        val pruned = merged.filter { !it.isBefore(cutoff) }.map { it.toString() }.toSet()
        prefs.edit()
            .putStringSet(KEY_ATTENDED_DATES, pruned)
            .apply()
    }

    fun isAttended(date: LocalDate): Boolean {
        return date in loadAttendedDates()
    }

    fun markAttended(date: LocalDate, markedAt: LocalTime = LocalTime.now()) {
        val updated = loadAttendedDates().toMutableSet()
        updated.add(date)

        val cutoff = LocalDate.now().minusDays(90)
        val pruned = updated.filter { !it.isBefore(cutoff) }.map { it.toString() }.toSet()

        val timeFormatted = markedAt.format(TIME_FORMATTER)
        prefs.edit()
            .putStringSet(KEY_ATTENDED_DATES, pruned)
            .putString(KEY_TIME_PREFIX + date.toString(), timeFormatted)
            .apply()
    }

    fun unmarkAttended(date: LocalDate) {
        val updated = loadAttendedDates().toMutableSet()
        updated.remove(date)

        prefs.edit()
            .putStringSet(KEY_ATTENDED_DATES, updated.map { it.toString() }.toSet())
            .remove(KEY_TIME_PREFIX + date.toString())
            .apply()
    }

    fun loadSkippedDates(): Set<LocalDate> {
        val stored = prefs.getStringSet(KEY_SKIPPED_DATES, emptySet()) ?: emptySet()
        return stored.mapNotNull { raw ->
            runCatching { LocalDate.parse(raw) }.getOrNull()
        }.toSet()
    }

    fun replaceSkippedDates(dates: Set<LocalDate>) {
        val cutoff = LocalDate.now().minusDays(30)
        val pruned = dates.filter { !it.isBefore(cutoff) }.map { it.toString() }.toSet()
        prefs.edit()
            .putStringSet(KEY_SKIPPED_DATES, pruned)
            .apply()
    }

    fun markSkippedDate(date: LocalDate) {
        val updated = loadSkippedDates().toMutableSet()
        updated.add(date)
        val cutoff = LocalDate.now().minusDays(30)
        val pruned = updated.filter { !it.isBefore(cutoff) }.map { it.toString() }.toSet()
        prefs.edit()
            .putStringSet(KEY_SKIPPED_DATES, pruned)
            .apply()
    }

    fun unmarkSkippedDate(date: LocalDate) {
        val updated = loadSkippedDates().toMutableSet()
        if (updated.remove(date)) {
            prefs.edit()
                .putStringSet(KEY_SKIPPED_DATES, updated.map { it.toString() }.toSet())
                .apply()
        }
    }

    fun saveAttendanceRecords(records: List<AttendanceRecord>) {
        val arr = JSONArray()
        records.forEach { rec ->
            arr.put(
                JSONObject().apply {
                    put("d", rec.date.toString())
                    put("s", rec.rawStatus)
                    put("a", rec.approvalStatus)
                    put("st", rec.state.name)
                }
            )
        }
        prefs.edit().putString(KEY_ATTENDANCE_RECORDS_JSON, arr.toString()).apply()
    }

    fun loadAttendanceRecords(): Map<LocalDate, AttendanceRecord> {
        val raw = prefs.getString(KEY_ATTENDANCE_RECORDS_JSON, null) ?: return emptyMap()
        return runCatching {
            val arr = JSONArray(raw)
            val map = LinkedHashMap<LocalDate, AttendanceRecord>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val date = runCatching { LocalDate.parse(obj.optString("d")) }.getOrNull() ?: continue
                val state = runCatching {
                    AttendanceRecordState.valueOf(obj.optString("st"))
                }.getOrDefault(AttendanceRecordState.PRESENT_PENDING)
                map[date] = AttendanceRecord(
                    date = date,
                    rawStatus = obj.optString("s"),
                    approvalStatus = obj.optString("a"),
                    state = state
                )
            }
            map.toMap()
        }.getOrDefault(emptyMap())
    }

    fun saveHolidays(holidays: List<HolidayRecord>) {
        val arr = JSONArray()
        holidays.forEach { hol ->
            arr.put(
                JSONObject().apply {
                    put("d", hol.date.toString())
                    put("n", hol.name)
                    put("sc", hol.scope)
                    put("j", hol.justification)
                }
            )
        }
        prefs.edit().putString(KEY_HOLIDAYS_JSON, arr.toString()).apply()
    }

    fun loadHolidays(): Map<LocalDate, HolidayRecord> {
        val raw = prefs.getString(KEY_HOLIDAYS_JSON, null) ?: return emptyMap()
        return runCatching {
            val arr = JSONArray(raw)
            val map = LinkedHashMap<LocalDate, HolidayRecord>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val date = runCatching { LocalDate.parse(obj.optString("d")) }.getOrNull() ?: continue
                val name = obj.optString("n").ifBlank { "Hari Libur Nasional" }
                val scope = obj.optString("sc", "NATIONAL").ifBlank { "NATIONAL" }
                val justification = obj.optString("j", "")
                map[date] = HolidayRecord(
                    date = date,
                    name = name,
                    scope = scope,
                    justification = justification
                )
            }
            map.toMap()
        }.getOrDefault(emptyMap())
    }

    fun saveDailyLogs(logs: List<DailyLogEntry>) {
        val arr = JSONArray()
        logs.forEach { log ->
            arr.put(
                JSONObject().apply {
                    put("d", log.date.toString())
                    put("a", log.activityLog)
                    put("l", log.lessonLearned)
                    put("o", log.obstacles)
                }
            )
        }
        prefs.edit().putString(KEY_DAILY_LOGS_JSON, arr.toString()).apply()
    }

    fun loadDailyLogs(): Map<LocalDate, DailyLogEntry> {
        val raw = prefs.getString(KEY_DAILY_LOGS_JSON, null) ?: return emptyMap()
        return runCatching {
            val arr = JSONArray(raw)
            val map = LinkedHashMap<LocalDate, DailyLogEntry>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val date = runCatching { LocalDate.parse(obj.optString("d")) }.getOrNull() ?: continue
                map[date] = DailyLogEntry(
                    date = date,
                    activityLog = obj.optString("a", ""),
                    lessonLearned = obj.optString("l", ""),
                    obstacles = obj.optString("o", "")
                )
            }
            map.toMap()
        }.getOrDefault(emptyMap())
    }

    fun saveDailyDraft(draft: DailyDraft) {
        prefs.edit()
            .putString(KEY_DRAFT_DATE, draft.date.toString())
            .putString(KEY_DRAFT_ACTIVITY, draft.activity)
            .putString(KEY_DRAFT_LEARNING, draft.learning)
            .putString(KEY_DRAFT_OBSTACLES, draft.obstacles)
            .apply()
    }

    fun loadDailyDraft(today: LocalDate = LocalDate.now()): DailyDraft {
        val savedDate = prefs.getString(KEY_DRAFT_DATE, null)
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        // Keep draft if it's from today (or keep previous day's unsent draft only if non-empty? Reset cleanly on new day if today is already different & attended)
        val activity = prefs.getString(KEY_DRAFT_ACTIVITY, "") ?: ""
        val learning = prefs.getString(KEY_DRAFT_LEARNING, "") ?: ""
        val obstacles = prefs.getString(KEY_DRAFT_OBSTACLES, "") ?: ""
        return DailyDraft(
            date = savedDate ?: today,
            activity = activity,
            learning = learning,
            obstacles = obstacles
        )
    }

    fun clearDailyDraft() {
        prefs.edit()
            .remove(KEY_DRAFT_DATE)
            .remove(KEY_DRAFT_ACTIVITY)
            .remove(KEY_DRAFT_LEARNING)
            .remove(KEY_DRAFT_OBSTACLES)
            .apply()
    }

    fun saveAnnouncements(items: List<AnnouncementItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("t", item.title)
                    put("c", item.content)
                    put("ty", item.type)
                    put("cr", item.createdAt)
                }
            )
        }
        prefs.edit().putString(KEY_ANNOUNCEMENTS_JSON, arr.toString()).apply()
    }

    fun loadAnnouncements(): List<AnnouncementItem> {
        val raw = prefs.getString(KEY_ANNOUNCEMENTS_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<AnnouncementItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                list.add(
                    AnnouncementItem(
                        id = obj.optLong("id", 0L),
                        title = obj.optString("t", ""),
                        content = obj.optString("c", ""),
                        type = obj.optString("ty", "INFO"),
                        createdAt = obj.optString("cr", "")
                    )
                )
            }
            list.toList()
        }.getOrDefault(emptyList())
    }

    fun loadReadAnnouncementIds(): Set<Long> {
        val raw = prefs.getStringSet(KEY_READ_ANNOUNCEMENT_IDS, emptySet()) ?: emptySet()
        return raw.mapNotNull { it.toLongOrNull() }.toSet()
    }

    fun markAnnouncementsRead(ids: Set<Long>) {
        val merged = loadReadAnnouncementIds() + ids
        prefs.edit()
            .putStringSet(KEY_READ_ANNOUNCEMENT_IDS, merged.map { it.toString() }.toSet())
            .apply()
    }

    fun loadKnownAnnouncementIds(): Set<Long> {
        val raw = prefs.getStringSet(KEY_KNOWN_ANNOUNCEMENT_IDS, emptySet()) ?: emptySet()
        return raw.mapNotNull { it.toLongOrNull() }.toSet()
    }

    fun saveKnownAnnouncementIds(ids: Set<Long>) {
        prefs.edit()
            .putStringSet(KEY_KNOWN_ANNOUNCEMENT_IDS, ids.map { it.toString() }.toSet())
            .apply()
    }

    fun getAttendedTime(date: LocalDate): String? {
        return prefs.getString(KEY_TIME_PREFIX + date.toString(), null)
    }

    companion object {
        private const val PREFS_NAME = "maganghub_reminder_prefs"
        private const val KEY_ENABLED = "reminders_enabled"
        private const val KEY_ACTIVE_DAYS = "active_days"
        private const val KEY_CUSTOM_ACTIVE_DAYS = "custom_active_days"
        private const val KEY_REMINDER_TIMES = "reminder_times"
        private const val KEY_ATTENDED_DATES = "attended_dates"
        private const val KEY_SKIPPED_DATES = "skipped_dates"
        private const val KEY_TIME_PREFIX = "attended_time_"

        private const val KEY_ACCESS_TOKEN = "auth_access_token"
        private const val KEY_PROFILE_NAME = "profile_display_name"
        private const val KEY_PROFILE_COMPANY = "profile_company_name"
        private const val KEY_PROFILE_ROLE = "profile_job_role"
        private const val KEY_PROFILE_PARTICIPANT_ID = "profile_participant_id"
        private const val KEY_PROFILE_ACTIVE = "profile_active_internship"
        private const val KEY_PROFILE_OFF_DAYS = "profile_off_days"
        private const val KEY_PROFILE_START_DATE = "profile_internship_start_date"
        private const val KEY_PROFILE_END_DATE = "profile_internship_end_date"
        private const val KEY_PROFILE_PROVINCE_CODE = "profile_province_code"
        private const val KEY_PROFILE_REGENCY_CODE = "profile_regency_code"
        private const val KEY_ATTENDANCE_RECORDS_JSON = "attendance_records_json"
        private const val KEY_HOLIDAYS_JSON = "holidays_json"
        private const val KEY_DAILY_LOGS_JSON = "daily_logs_json"
        private const val KEY_DRAFT_DATE = "draft_date"
        private const val KEY_DRAFT_ACTIVITY = "draft_activity"
        private const val KEY_DRAFT_LEARNING = "draft_learning"
        private const val KEY_DRAFT_OBSTACLES = "draft_obstacles"
        private const val KEY_ANNOUNCEMENTS_JSON = "announcements_json"
        private const val KEY_READ_ANNOUNCEMENT_IDS = "read_announcement_ids"
        private const val KEY_KNOWN_ANNOUNCEMENT_IDS = "known_announcement_ids"

        private const val KEY_TRACKING_STATUS = "tracking_status"
        private const val KEY_TRACKING_DATE = "tracking_date"
        private const val KEY_TRACKING_IS_HOLIDAY = "tracking_is_holiday"
        private const val KEY_TRACKING_IS_OFF_DAY = "tracking_is_off_day"
        private const val KEY_LAST_SYNC_MILLIS = "tracking_last_sync_millis"
        private const val KEY_LAST_SYNC_ERROR = "tracking_last_sync_error"

        private val TIME_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    }
}
