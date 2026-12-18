package id.maganghub.reminder.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import id.maganghub.reminder.BuildConfig
import id.maganghub.reminder.data.AppUpdateInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

sealed class UpdateCheckResult {
    data class UpdateAvailable(val info: AppUpdateInfo) : UpdateCheckResult()
    data object UpToDate : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

sealed class DownloadInstallResult {
    data class ReadyToInstall(val apkFile: File) : DownloadInstallResult()
    data class Failed(val message: String) : DownloadInstallResult()
}

object AppUpdateManager {

    private const val GITHUB_LATEST_RELEASE_API =
        "https://api.github.com/repos/assetdesign81-ops/monevreminder/releases/latest"
    private const val PREFS_NAME = "maganghub_update_prefs"
    private const val KEY_LAST_CHECK_MILLIS = "last_update_check_millis"
    private const val KEY_LAST_NOTIFIED_VERSION = "last_notified_version"
    private const val BACKGROUND_CHECK_INTERVAL_MS = 4L * 60L * 60L * 1000L // 4 hours

    fun shouldBackgroundCheck(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastCheck = prefs.getLong(KEY_LAST_CHECK_MILLIS, 0L)
        return System.currentTimeMillis() - lastCheck >= BACKGROUND_CHECK_INTERVAL_MS
    }

    fun shouldNotifyVersion(context: Context, versionName: String): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastNotified = prefs.getString(KEY_LAST_NOTIFIED_VERSION, null)
        return lastNotified != versionName
    }

    fun markVersionNotified(context: Context, versionName: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_LAST_NOTIFIED_VERSION, versionName).apply()
    }

    private fun recordCheckTimestamp(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putLong(KEY_LAST_CHECK_MILLIS, System.currentTimeMillis()).apply()
    }

    suspend fun checkForUpdate(
        context: Context,
        currentVersion: String = BuildConfig.VERSION_NAME
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val url = URL(GITHUB_LATEST_RELEASE_API)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 12_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "MagangHubReminder-Android/$currentVersion")
            }

            val code = connection.responseCode
            recordCheckTimestamp(context)

            if (code == 404) {
                return@withContext UpdateCheckResult.UpToDate
            }
            if (code !in 200..299) {
                return@withContext UpdateCheckResult.Error("Gagal cek update (HTTP $code)")
            }

            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val tagName = json.optString("tag_name", "").trim()
            val cleanRemoteVersion = tagName.removePrefix("v").removePrefix("V").trim()
            if (cleanRemoteVersion.isBlank()) {
                return@withContext UpdateCheckResult.UpToDate
            }

            if (!isNewerVersion(cleanRemoteVersion, currentVersion)) {
                return@withContext UpdateCheckResult.UpToDate
            }

            val releaseName = json.optString("name", "").ifBlank { "Versi $cleanRemoteVersion" }
            val releaseNotes = json.optString("body", "").trim()
                .ifBlank { "Perbaikan dan peningkatan stabilitas aplikasi." }
            val htmlUrl = json.optString("html_url", "https://github.com/assetdesign81-ops/monevreminder/releases")

            var apkUrl: String? = null
            var apkName = "MagangHubReminder-v$cleanRemoteVersion.apk"
            var apkSizeBytes = 0L

            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name", "")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url", "").takeIf { it.isNotBlank() }
                        apkName = name
                        apkSizeBytes = asset.optLong("size", 0L)
                        break
                    }
                }
            }

            UpdateCheckResult.UpdateAvailable(
                AppUpdateInfo(
                    versionName = cleanRemoteVersion,
                    title = releaseName,
                    releaseNotes = releaseNotes,
                    releasePageUrl = htmlUrl,
                    apkDownloadUrl = apkUrl,
                    apkFileName = apkName,
                    apkSizeBytes = apkSizeBytes
                )
            )
        } catch (e: IOException) {
            UpdateCheckResult.Error("Tidak bisa mengecek update (offline)")
        } catch (e: Exception) {
            UpdateCheckResult.Error("Gagal mengecek update: ${e.localizedMessage ?: "error"}")
        } finally {
            connection?.disconnect()
        }
    }

    suspend fun downloadApk(
        context: Context,
        updateInfo: AppUpdateInfo,
        onProgress: (Float) -> Unit
    ): DownloadInstallResult = withContext(Dispatchers.IO) {
        val downloadUrl = updateInfo.apkDownloadUrl
            ?: return@withContext DownloadInstallResult.Failed("Link APK tidak ditemukan di release.")

        var connection: HttpURLConnection? = null
        try {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            // Clean previous cached APKs
            updatesDir.listFiles()?.forEach { it.delete() }

            val safeName = updateInfo.apkFileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val targetFile = File(updatesDir, safeName)

            connection = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "MagangHubReminder-Android/${BuildConfig.VERSION_NAME}")
            }

            val code = connection.responseCode
            if (code !in 200..299) {
                return@withContext DownloadInstallResult.Failed("Gagal mengunduh APK (HTTP $code)")
            }

            val totalBytes = connection.contentLengthLong.takeIf { it > 0L } ?: updateInfo.apkSizeBytes
            var downloaded = 0L

            connection.inputStream.use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (totalBytes > 0L) {
                            onProgress((downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                    output.flush()
                }
            }

            onProgress(1f)
            DownloadInstallResult.ReadyToInstall(targetFile)
        } catch (e: Exception) {
            DownloadInstallResult.Failed("Gagal mengunduh update: ${e.localizedMessage ?: "error"}")
        } finally {
            connection?.disconnect()
        }
    }

    fun canInstallPackages(context: Context): Boolean {
        return context.packageManager.canRequestPackageInstalls()
    }

    fun createInstallPermissionIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        )
    }

    fun launchApkInstaller(context: Context, apkFile: File): Boolean {
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${BuildConfig.APPLICATION_ID}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    /**
     * Compares dotted semantic version strings like "1.1.0" vs "1.0.2".
     * Returns true strictly when [remoteVersion] is higher than [currentVersion].
     */
    fun isNewerVersion(remoteVersion: String, currentVersion: String): Boolean {
        val remoteParts = parseVersionParts(remoteVersion)
        val currentParts = parseVersionParts(currentVersion)
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }

    private fun parseVersionParts(raw: String): List<Int> {
        val core = raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore("-")
            .substringBefore("+")
        return core.split(".").map { segment ->
            segment.filter { it.isDigit() }.toIntOrNull() ?: 0
        }
    }
}
