package id.maganghub.reminder.network

import android.webkit.CookieManager
import id.maganghub.reminder.data.AccountProfile
import id.maganghub.reminder.data.MagangHubConstants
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

    fun hasSessionCookies(): Boolean {
        val cookieManager = CookieManager.getInstance()
        val apiCookies = cookieManager.getCookie(MagangHubConstants.API_BASE_URL)
        val webCookies = cookieManager.getCookie(MagangHubConstants.ORIGIN_URL)
        return !apiCookies.isNullOrBlank() || !webCookies.isNullOrBlank()
    }

    fun fetchUserProfile(): ApiResult<AccountProfile> {
        return when (val result = executeAuthedGet("/api/v1/users/me")) {
            is ApiResult.Success -> {
                runCatching {
                    val data = JSONObject(result.value).getJSONObject("data")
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

                    AccountProfile(
                        displayName = data.optString("name", "").ifBlank { "Peserta MagangHub" },
                        companyName = data.optString("internship_company", ""),
                        jobRole = data.optString("job_role", ""),
                        participantId = participantId,
                        activeInternship = activeInternship,
                        offDays = offDays
                    )
                }.fold(
                    onSuccess = { ApiResult.Success(it) },
                    onFailure = { ApiResult.NetworkError("Gagal membaca profil akun: ${it.message}") }
                )
            }
            is ApiResult.Unauthorized -> ApiResult.Unauthorized
            is ApiResult.NetworkError -> result
        }
    }

    fun fetchHomeStatus(): ApiResult<HomeStatusResponse> {
        return when (val result = executeAuthedGet("/api/v1/users/me/home")) {
            is ApiResult.Success -> {
                runCatching {
                    val data = JSONObject(result.value).getJSONObject("data")
                    val dateStr = data.optString("date", "")
                    val parsedDate = runCatching { LocalDate.parse(dateStr) }
                        .getOrDefault(LocalDate.now())

                    HomeStatusResponse(
                        activeInternship = data.optBoolean("active_internship", true),
                        date = parsedDate,
                        hasAttendance = data.optBoolean("has_attendance", false),
                        isHoliday = data.optBoolean("is_holiday", false),
                        isScheduledOffDay = data.optBoolean("is_scheduled_off_day", false)
                    )
                }.fold(
                    onSuccess = { ApiResult.Success(it) },
                    onFailure = { ApiResult.NetworkError("Gagal membaca status absen: ${it.message}") }
                )
            }
            is ApiResult.Unauthorized -> ApiResult.Unauthorized
            is ApiResult.NetworkError -> result
        }
    }

    fun fetchRecentAttendedDates(
        participantId: String,
        startDate: LocalDate,
        endDate: LocalDate
    ): ApiResult<Set<LocalDate>> {
        if (participantId.isBlank()) return ApiResult.Success(emptySet())
        val path = "/api/v1/attendances?participant_id=$participantId&start_date=$startDate&end_date=$endDate&limit=30"
        return when (val result = executeAuthedGet(path)) {
            is ApiResult.Success -> {
                runCatching {
                    val arr = JSONObject(result.value).optJSONArray("data")
                    val dates = mutableSetOf<LocalDate>()
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val item = arr.optJSONObject(i) ?: continue
                            val rawDate = item.optString("date", "")
                            if (rawDate.isNotBlank()) {
                                runCatching { LocalDate.parse(rawDate) }.getOrNull()?.let { dates.add(it) }
                            }
                        }
                    }
                    dates.toSet()
                }.fold(
                    onSuccess = { ApiResult.Success(it) },
                    onFailure = { ApiResult.Success(emptySet()) }
                )
            }
            is ApiResult.Unauthorized -> ApiResult.Unauthorized
            is ApiResult.NetworkError -> result
        }
    }

    private fun executeAuthedGet(path: String): ApiResult<String> {
        val firstAttempt = performRequest("GET", path)
        if (firstAttempt !is ApiResult.Unauthorized) {
            return firstAttempt
        }

        // Access cookie may have expired — attempt silent session refresh once
        val refreshAttempt = performRequest("POST", "/api/v1/auth/refresh")
        return when (refreshAttempt) {
            is ApiResult.Success -> performRequest("GET", path)
            is ApiResult.Unauthorized -> ApiResult.Unauthorized
            is ApiResult.NetworkError -> refreshAttempt
        }
    }

    private fun performRequest(method: String, path: String): ApiResult<String> {
        val cookieHeader = buildCookieHeader()
        if (cookieHeader.isBlank()) {
            return ApiResult.Unauthorized
        }

        val url = URL(MagangHubConstants.API_BASE_URL + path)
        var connection: HttpURLConnection? = null
        return try {
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                doInput = true
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Origin", MagangHubConstants.ORIGIN_URL)
                setRequestProperty("Referer", "${MagangHubConstants.ORIGIN_URL}/")
                setRequestProperty("Cookie", cookieHeader)
                if (method == "POST") {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    setFixedLengthStreamingMode(0)
                }
            }

            val statusCode = connection.responseCode
            persistResponseCookies(connection)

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

    private fun buildCookieHeader(): String {
        val cookieManager = CookieManager.getInstance()
        val apiCookies = cookieManager.getCookie(MagangHubConstants.API_BASE_URL).orEmpty()
        val webCookies = cookieManager.getCookie(MagangHubConstants.ORIGIN_URL).orEmpty()

        val merged = LinkedHashMap<String, String>()
        listOf(webCookies, apiCookies).forEach { raw ->
            raw.split(";").forEach { pair ->
                val trimmed = pair.trim()
                val eqIndex = trimmed.indexOf('=')
                if (eqIndex > 0) {
                    val key = trimmed.substring(0, eqIndex).trim()
                    val value = trimmed.substring(eqIndex + 1).trim()
                    merged[key] = value
                }
            }
        }

        return merged.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    private fun persistResponseCookies(connection: HttpURLConnection) {
        val cookieManager = CookieManager.getInstance()
        var updated = false
        connection.headerFields.forEach { (key, values) ->
            if (key != null && key.equals("Set-Cookie", ignoreCase = true)) {
                values.forEach { cookieValue ->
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
