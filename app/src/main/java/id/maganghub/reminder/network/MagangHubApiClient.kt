package id.maganghub.reminder.network

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebSettings
import id.maganghub.reminder.data.AccountProfile
import id.maganghub.reminder.data.AnnouncementItem
import id.maganghub.reminder.data.AttendanceRecord
import id.maganghub.reminder.data.AttendanceRecordState
import id.maganghub.reminder.data.DailyLogEntry
import id.maganghub.reminder.data.HolidayRecord
import id.maganghub.reminder.data.MagangHubConstants
import id.maganghub.reminder.data.ReminderRepository
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.DayOfWeek
import java.time.LocalDate

data class HomeStatusResponse(
    val activeInternship: Boolean,
    val date: LocalDate,
    val hasAttendance: Boolean,
    val isHoliday: Boolean,
    val isScheduledOffDay: Boolean
)

sealed class ApiResult<out T> {
    data class Success<T>(val value: T) : ApiResult<T>()
    data object Unauthorized : ApiResult<Nothing>()
    data class NetworkError(val message: String) : ApiResult<Nothing>()
}

object MagangHubApiClient {

    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 15_000

    private const val PATH_USERS_ME = "/api/v1/users/me"
    private const val PATH_USERS_HOME = "/api/v1/users/me/home"
    private const val PATH_AUTH_REFRESH = "/api/v1/auth/refresh"

    fun hasSessionData(context: Context): Boolean {
        val repository = ReminderRepository(context.applicationContext)
        if (!repository.getAccessToken().isNullOrBlank()) return true

        val cookieManager = CookieManager.getInstance()
        val urlsToCheck = listOf(
            MagangHubConstants.API_BASE_URL + PATH_USERS_ME,
            MagangHubConstants.API_BASE_URL + PATH_AUTH_REFRESH,
            MagangHubConstants.API_BASE_URL,
            MagangHubConstants.ORIGIN_URL
        )
        return urlsToCheck.any { !cookieManager.getCookie(it).isNullOrBlank() }
    }

    fun fetchUserProfile(context: Context): ApiResult<AccountProfile> {
        return when (val result = executeAuthedGet(context, PATH_USERS_ME)) {
            is ApiResult.Success -> {
                runCatching { parseUserProfileJson(result.value) }.fold(
                    onSuccess = { ApiResult.Success(it) },
                    onFailure = { ApiResult.NetworkError("Gagal membaca profil akun: ${it.message}") }
                )
            }
            is ApiResult.Unauthorized -> ApiResult.Unauthorized
            is ApiResult.NetworkError -> result
        }
    }

    fun fetchHomeStatus(context: Context): ApiResult<HomeStatusResponse> {
        return when (val result = executeAuthedGet(context, PATH_USERS_HOME)) {
            is ApiResult.Success -> {
                runCatching { parseHomeStatusJson(result.value) }.fold(
                    onSuccess = { ApiResult.Success(it) },
                    onFailure = { ApiResult.NetworkError("Gagal membaca status absen: ${it.message}") }
                )
            }
            is ApiResult.Unauthorized -> ApiResult.Unauthorized
            is ApiResult.NetworkError -> result
        }
    }

    fun fetchAttendanceRecords(
        context: Context,
        participantId: String,
        startDate: LocalDate,
        endDate: LocalDate
    ): ApiResult<List<AttendanceRecord>> {
        if (participantId.isBlank()) return ApiResult.Success(emptyList())
        val path = "/api/v1/attendances?participant_id=$participantId&start_date=$startDate&end_date=$endDate&limit=500"
        return when (val result = executeAuthedGet(context, path)) {
            is ApiResult.Success -> {
                runCatching {
                    val arr = JSONObject(result.value).optJSONArray("data")
                    val records = mutableListOf<AttendanceRecord>()
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val item = arr.optJSONObject(i) ?: continue
                            val date = parseIsoDatePrefix(item.optString("date", "")) ?: continue
                            val rawStatus = item.optString("status", "PRESENT").uppercase()
                            val approvalStatus = item.optString("approval_status", "SUBMITTED").uppercase()
                            records.add(
                                AttendanceRecord(
                                    date = date,
                                    rawStatus = rawStatus,
                                    approvalStatus = approvalStatus,
                                    state = classifyAttendanceState(rawStatus, approvalStatus)
                                )
                            )
                        }
                    }
                    records.toList()
                }.fold(
                    onSuccess = { ApiResult.Success(it) },
                    onFailure = { ApiResult.Success(emptyList()) }
                )
            }
            is ApiResult.Unauthorized -> ApiResult.Unauthorized
            is ApiResult.NetworkError -> result
        }
    }

    fun fetchDailyLogs(
        context: Context,
        participantId: String,
        monthStarts: List<LocalDate>
    ): ApiResult<List<DailyLogEntry>> {
        if (participantId.isBlank() || monthStarts.isEmpty()) return ApiResult.Success(emptyList())
        val collected = LinkedHashMap<LocalDate, DailyLogEntry>()
        for (monthFirstDay in monthStarts.distinct().take(8)) {
            val path = "/api/v1/daily-logs?participant_id=$participantId&date=$monthFirstDay&limit=100"
            when (val result = executeAuthedGet(context, path)) {
                is ApiResult.Success -> {
                    runCatching {
                        val arr = JSONObject(result.value).optJSONArray("data")
                        if (arr != null) {
                            for (i in 0 until arr.length()) {
                                val item = arr.optJSONObject(i) ?: continue
                                val date = parseIsoDatePrefix(item.optString("date", "")) ?: continue
                                collected[date] = DailyLogEntry(
                                    date = date,
                                    activityLog = if (item.isNull("activity_log")) "" else item.optString("activity_log", ""),
                                    lessonLearned = if (item.isNull("lesson_learned")) "" else item.optString("lesson_learned", ""),
                                    obstacles = if (item.isNull("obstacles")) "" else item.optString("obstacles", "")
                                )
                            }
                        }
                    }
                }
                is ApiResult.Unauthorized -> return ApiResult.Unauthorized
                is ApiResult.NetworkError -> {
                    if (collected.isEmpty()) return result
                }
            }
        }
        return ApiResult.Success(collected.values.toList())
    }

    fun fetchAnnouncements(context: Context): ApiResult<List<AnnouncementItem>> {
        return when (val result = executeAuthedGet(context, "/api/v1/users/announcements?page=1&limit=100")) {
            is ApiResult.Success -> {
                runCatching {
                    val arr = JSONObject(result.value).optJSONArray("data")
                    val list = mutableListOf<AnnouncementItem>()
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val item = arr.optJSONObject(i) ?: continue
                            if (!item.isNull("deleted_by")) continue
                            if (!item.optBoolean("enabled", true)) continue
                            val id = item.optLong("id", 0L)
                            val title = item.optString("title", "").trim()
                            val content = item.optString("content", "").trim()
                            if (title.isBlank() && content.isBlank()) continue
                            list.add(
                                AnnouncementItem(
                                    id = id,
                                    title = title.ifBlank { "Pengumuman MagangHub" },
                                    content = content,
                                    type = item.optString("type", "INFO").uppercase(),
                                    createdAt = item.optString("created_at", "")
                                )
                            )
                        }
                    }
                    list.sortedByDescending { it.createdAt }
                }.fold(
                    onSuccess = { ApiResult.Success(it) },
                    onFailure = { ApiResult.Success(emptyList()) }
                )
            }
            is ApiResult.Unauthorized -> ApiResult.Unauthorized
            is ApiResult.NetworkError -> result
        }
    }

    fun fetchHolidays(
        context: Context,
        userProvinceCode: String?,
        userRegencyCode: String?
    ): ApiResult<List<HolidayRecord>> {
        val collected = mutableListOf<HolidayRecord>()
        for (page in 1..4) {
            val result = executeAuthedGet(context, "/api/v1/holidays?page=$page&limit=100")
            when (result) {
                is ApiResult.Success -> {
                    val pageItems = runCatching {
                        val arr = JSONObject(result.value).optJSONArray("data")
                        val list = mutableListOf<HolidayRecord>()
                        if (arr != null) {
                            for (i in 0 until arr.length()) {
                                val item = arr.optJSONObject(i) ?: continue
                                if (!item.isNull("deleted_by")) continue
                                val date = parseIsoDatePrefix(item.optString("date", "")) ?: continue
                                val scope = item.optString("scope", "")
                                val holidayProv = if (item.isNull("province_code")) null else item.optString("province_code", "")
                                val holidayReg = if (item.isNull("regency_code")) null else item.optString("regency_code", "")

                                if (!isHolidayApplicableToUser(
                                        scope = scope,
                                        holidayProvinceCode = holidayProv,
                                        holidayRegencyCode = holidayReg,
                                        userProvinceCode = userProvinceCode,
                                        userRegencyCode = userRegencyCode
                                    )
                                ) {
                                    continue
                                }

                                val name = item.optString("name", "").ifBlank { "Hari Libur Nasional" }
                                val justification = if (item.isNull("justification")) "" else item.optString("justification", "")
                                list.add(
                                    HolidayRecord(
                                        date = date,
                                        name = name,
                                        scope = scope.ifBlank { "NATIONAL" }.uppercase(),
                                        justification = justification
                                    )
                                )
                            }
                        }
                        Pair(arr?.length() ?: 0, list)
                    }.getOrNull() ?: break

                    collected.addAll(pageItems.second)
                    if (pageItems.first < 100) break
                }
                is ApiResult.Unauthorized -> return ApiResult.Unauthorized
                is ApiResult.NetworkError -> {
                    if (collected.isEmpty()) return result
                    break
                }
            }
        }
        return ApiResult.Success(collected.distinctBy { it.date })
    }

    /**
     * Matches MagangHub Monev's regional holiday scoping rules:
     * - NATIONAL holidays apply to every participant.
     * - REGENCY holidays apply only when regency_code matches internship_location_regency_code.
     * - PROVINCE holidays apply only when province_code matches internship_location_province_code.
     */
    fun isHolidayApplicableToUser(
        scope: String,
        holidayProvinceCode: String?,
        holidayRegencyCode: String?,
        userProvinceCode: String?,
        userRegencyCode: String?
    ): Boolean {
        val normalizedScope = scope.trim().uppercase()
        val hProv = holidayProvinceCode?.trim().orEmpty()
        val hReg = holidayRegencyCode?.trim().orEmpty()
        val uProv = userProvinceCode?.trim().orEmpty()
        val uReg = userRegencyCode?.trim().orEmpty()

        if (normalizedScope == "NATIONAL") {
            return true
        }
        if (normalizedScope.isEmpty() && hProv.isEmpty() && hReg.isEmpty()) {
            return true
        }
        if (hReg.isNotEmpty()) {
            return uReg.isNotEmpty() && hReg.equals(uReg, ignoreCase = true)
        }
        if (hProv.isNotEmpty()) {
            return uProv.isNotEmpty() && hProv.equals(uProv, ignoreCase = true)
        }
        return false
    }

    fun classifyAttendanceState(rawStatus: String, approvalStatus: String): AttendanceRecordState {
        val status = rawStatus.trim().uppercase()
        val approval = approvalStatus.trim().uppercase()

        if (approval.contains("REJECT") || approval.contains("REVIS")) {
            return AttendanceRecordState.REJECTED
        }
        if (status.contains("ABSENT") || status.contains("ALPHA") || status.contains("UNEXCUSED") || status.contains("TANPA")) {
            return AttendanceRecordState.ABSENT
        }
        if (status.contains("EXCUSED") || status.contains("LEAVE") || status.contains("PERMIT") ||
            status.contains("SICK") || status.contains("IZIN") || status.contains("SAKIT")
        ) {
            return if (approval.contains("APPROV")) {
                AttendanceRecordState.LEAVE_APPROVED
            } else {
                AttendanceRecordState.LEAVE_PENDING
            }
        }
        return if (approval.contains("APPROV")) {
            AttendanceRecordState.PRESENT_APPROVED
        } else {
            AttendanceRecordState.PRESENT_PENDING
        }
    }

    fun parseUserProfileJson(rawJson: String): AccountProfile {
        val root = JSONObject(rawJson)
        val data = root.optJSONObject("data") ?: root
        val offDaysArray = data.optJSONArray("off_days")
        val offDays = mutableSetOf<DayOfWeek>()
        if (offDaysArray != null) {
            for (i in 0 until offDaysArray.length()) {
                parseDayOfWeekOrNull(offDaysArray.optString(i))?.let { offDays.add(it) }
            }
        }
        val participantStatus = data.optJSONObject("participant_status")
        val activeInternship = participantStatus?.optBoolean("active_internship", true) ?: true
        val participantId = data.optString("program_participant_id", "")
            .ifBlank { data.optString("id", "") }
        val startDate = parseIsoDatePrefix(data.optString("internship_start_date", ""))
        val endDate = parseIsoDatePrefix(data.optString("internship_end_date", ""))
        val provinceCode = if (data.isNull("internship_location_province_code")) {
            ""
        } else {
            data.optString("internship_location_province_code", "")
        }
        val regencyCode = if (data.isNull("internship_location_regency_code")) {
            ""
        } else {
            data.optString("internship_location_regency_code", "")
        }

        return AccountProfile(
            displayName = data.optString("name", "").ifBlank { "Peserta MagangHub" },
            companyName = data.optString("internship_company", ""),
            jobRole = data.optString("job_role", ""),
            participantId = participantId,
            activeInternship = activeInternship,
            offDays = offDays,
            internshipStartDate = startDate,
            internshipEndDate = endDate,
            provinceCode = provinceCode,
            regencyCode = regencyCode
        )
    }

    private fun parseIsoDatePrefix(raw: String): LocalDate? {
        val trimmed = raw.trim()
        if (trimmed.length < 10) return null
        return runCatching { LocalDate.parse(trimmed.substring(0, 10)) }.getOrNull()
    }

    fun parseHomeStatusJson(rawJson: String): HomeStatusResponse {
        val root = JSONObject(rawJson)
        val data = root.optJSONObject("data") ?: root
        val dateStr = data.optString("date", "")
        val parsedDate = runCatching { LocalDate.parse(dateStr) }
            .getOrDefault(LocalDate.now())

        return HomeStatusResponse(
            activeInternship = data.optBoolean("active_internship", true),
            date = parsedDate,
            hasAttendance = data.optBoolean("has_attendance", false),
            isHoliday = data.optBoolean("is_holiday", false),
            isScheduledOffDay = data.optBoolean("is_scheduled_off_day", false)
        )
    }

    fun extractAccessTokenFromJson(rawJson: String): String? {
        return runCatching {
            val root = JSONObject(rawJson)
            val data = root.optJSONObject("data")
            listOfNotNull(
                data?.optString("access_token")?.takeIf { it.isNotBlank() },
                data?.optString("token")?.takeIf { it.isNotBlank() },
                data?.optString("accessToken")?.takeIf { it.isNotBlank() },
                root.optString("access_token").takeIf { it.isNotBlank() },
                root.optString("token").takeIf { it.isNotBlank() },
                root.optString("accessToken").takeIf { it.isNotBlank() }
            ).firstOrNull()
        }.getOrNull()
    }

    private fun executeAuthedGet(context: Context, path: String): ApiResult<String> {
        val firstAttempt = performRequest(context, "GET", path)
        if (firstAttempt !is ApiResult.Unauthorized) {
            return firstAttempt
        }

        // Access cookie or token may have expired — attempt silent session refresh once
        val refreshAttempt = performRequest(context, "POST", PATH_AUTH_REFRESH)
        return when (refreshAttempt) {
            is ApiResult.Success -> {
                val refreshedToken = extractAccessTokenFromJson(refreshAttempt.value)
                if (!refreshedToken.isNullOrBlank()) {
                    ReminderRepository(context.applicationContext).saveAccessToken(refreshedToken)
                }
                performRequest(context, "GET", path)
            }
            is ApiResult.Unauthorized -> ApiResult.Unauthorized
            is ApiResult.NetworkError -> refreshAttempt
        }
    }

    private fun performRequest(context: Context, method: String, path: String): ApiResult<String> {
        val fullUrl = MagangHubConstants.API_BASE_URL + path
        val cookieHeader = buildCookieHeader(fullUrl)
        val accessToken = ReminderRepository(context.applicationContext).getAccessToken()

        if (cookieHeader.isBlank() && accessToken.isNullOrBlank()) {
            return ApiResult.Unauthorized
        }

        val userAgent = runCatching {
            WebSettings.getDefaultUserAgent(context.applicationContext)
        }.getOrNull()

        val url = URL(fullUrl)
        var connection: HttpURLConnection? = null
        return try {
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                doInput = true
                setRequestProperty("Accept", "application/json, text/plain, */*")
                setRequestProperty("Origin", MagangHubConstants.ORIGIN_URL)
                setRequestProperty("Referer", "${MagangHubConstants.ORIGIN_URL}/")
                if (!userAgent.isNullOrBlank()) {
                    setRequestProperty("User-Agent", userAgent)
                }
                if (cookieHeader.isNotBlank()) {
                    setRequestProperty("Cookie", cookieHeader)
                }
                if (!accessToken.isNullOrBlank() && path != PATH_AUTH_REFRESH) {
                    setRequestProperty("Authorization", "Bearer $accessToken")
                }
                if (method == "POST") {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    val bodyBytes = "{}".toByteArray(Charsets.UTF_8)
                    setFixedLengthStreamingMode(bodyBytes.size)
                    outputStream.use { it.write(bodyBytes) }
                }
            }

            val statusCode = connection.responseCode
            persistResponseCookies(fullUrl, connection)

            val authRequiredHeader = connection.getHeaderField("X-Authentication-Required")
            if (statusCode == 401 || statusCode == 403 || statusCode in 300..399 ||
                authRequiredHeader.equals("true", ignoreCase = true)
            ) {
                return ApiResult.Unauthorized
            }

            if (statusCode in 200..299) {
                val body = connection.inputStream.bufferedReader().use { it.readText() }
                ApiResult.Success(body)
            } else {
                ApiResult.NetworkError("Server mengembalikan kode HTTP $statusCode")
            }
        } catch (e: IOException) {
            ApiResult.NetworkError("Tidak dapat terhubung ke MagangHub (${e.localizedMessage ?: "offline"})")
        } catch (e: Exception) {
            ApiResult.NetworkError("Gagal menyinkronkan data: ${e.localizedMessage ?: "error"}")
        } finally {
            connection?.disconnect()
        }
    }

    private fun buildCookieHeader(fullUrl: String): String {
        val cookieManager = CookieManager.getInstance()
        val sources = listOf(
            cookieManager.getCookie(MagangHubConstants.ORIGIN_URL).orEmpty(),
            cookieManager.getCookie(MagangHubConstants.API_BASE_URL).orEmpty(),
            cookieManager.getCookie(fullUrl).orEmpty()
        )

        val merged = LinkedHashMap<String, String>()
        sources.forEach { raw ->
            raw.split(";").forEach { pair ->
                val trimmed = pair.trim()
                val eqIndex = trimmed.indexOf('=')
                if (eqIndex > 0) {
                    val key = trimmed.substring(0, eqIndex).trim()
                    val value = trimmed.substring(eqIndex + 1).trim()
                    if (key.isNotEmpty()) {
                        merged[key] = value
                    }
                }
            }
        }

        return merged.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    private fun persistResponseCookies(requestUrl: String, connection: HttpURLConnection) {
        val cookieManager = CookieManager.getInstance()
        var updated = false
        connection.headerFields.forEach { (key, values) ->
            if (key != null && key.equals("Set-Cookie", ignoreCase = true)) {
                values.forEach { cookieValue ->
                    cookieManager.setCookie(requestUrl, cookieValue)
                    cookieManager.setCookie(MagangHubConstants.API_BASE_URL, cookieValue)
                    updated = true
                }
            }
        }
        if (updated) {
            cookieManager.flush()
        }
    }

    private fun parseDayOfWeekOrNull(raw: String): DayOfWeek? {
        return runCatching { DayOfWeek.valueOf(raw.trim().uppercase()) }.getOrNull()
    }
}
