package id.maganghub.reminder

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import id.maganghub.reminder.alarm.ReminderScheduler
import id.maganghub.reminder.data.AppUpdateInfo
import id.maganghub.reminder.data.DailyDraft
import id.maganghub.reminder.data.EscalationLevel
import id.maganghub.reminder.data.MagangHubConstants
import id.maganghub.reminder.data.ReminderRepository
import id.maganghub.reminder.data.ReminderTime
import id.maganghub.reminder.data.ReminderUiState
import id.maganghub.reminder.data.TrackingStatus
import id.maganghub.reminder.network.MagangHubApiClient
import id.maganghub.reminder.notification.ReminderNotificationManager
import id.maganghub.reminder.sync.MagangHubSyncManager
import id.maganghub.reminder.sync.SyncOutcome
import id.maganghub.reminder.ui.ReminderScreen
import id.maganghub.reminder.ui.theme.MagangHubReminderTheme
import id.maganghub.reminder.update.AppUpdateManager
import id.maganghub.reminder.update.DownloadInstallResult
import id.maganghub.reminder.update.UpdateCheckResult
import id.maganghub.reminder.widget.MagangHubWidgetProvider
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate

class MainActivity : ComponentActivity() {

    private lateinit var repository: ReminderRepository

    private var uiState by mutableStateOf(ReminderUiState())
    private var hasNotificationPermission by mutableStateOf(true)
    private var canScheduleExactAlarms by mutableStateOf(true)

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        refreshPermissions()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        repository = ReminderRepository(this)
        ReminderNotificationManager.ensureChannel(this)
        MagangHubSyncManager.schedulePeriodicSync(this)
        refreshLocalState()

        if (intent?.getBooleanExtra(EXTRA_OPEN_PORTAL, false) == true) {
            intent.removeExtra(EXTRA_OPEN_PORTAL)
            openMagangHubPortal()
        }

        // Always check for a new GitHub Release on launch so the update dialog pops up automatically
        checkForAppUpdate(silent = true)

        setContent {
            MagangHubReminderTheme {
                ReminderScreen(
                    uiState = uiState,
                    appVersionName = BuildConfig.VERSION_NAME,
                    hasNotificationPermission = hasNotificationPermission,
                    canScheduleExactAlarms = canScheduleExactAlarms,
                    onRequestNotificationPermission = ::requestNotificationPermission,
                    onOpenExactAlarmSettings = ::openExactAlarmSettings,
                    onOpenMagangHubPortal = ::openMagangHubPortal,
                    onAutoFillDraftToMagangHub = ::openMagangHubWithDraftAutoFill,
                    onDraftChange = ::updateDailyDraft,
                    onClearDraft = ::clearDailyDraft,
                    onMarkAnnouncementsRead = ::markAnnouncementsRead,
                    onSyncNow = ::triggerLiveSync,
                    onDisconnectAccount = ::disconnectAccount,
                    onPinWidget = ::pinHomeScreenWidget,
                    onCheckForUpdate = { onMsg -> checkForAppUpdate(silent = false, onMessage = onMsg) },
                    onDownloadAndInstallUpdate = ::downloadAndInstallUpdate,
                    onOpenExternalUrl = ::openExternalUrl,
                    onMarkTodayAttended = ::markTodayAttended,
                    onUnmarkTodayAttended = ::unmarkTodayAttended,
                    onToggleEnabled = ::updateEnabled,
                    onToggleDay = ::toggleActiveDay,
                    onAddReminderTime = ::addReminderTime,
                    onRemoveReminderTime = ::removeReminderTime,
                    onResetDefaultTimes = ::resetDefaultTimes,
                    onSendTestNotification = ::sendTestNotification
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_PORTAL, false)) {
            intent.removeExtra(EXTRA_OPEN_PORTAL)
            openMagangHubPortal()
        }
    }

    override fun onResume() {
        super.onResume()
        refreshLocalState()
        if (MagangHubApiClient.hasSessionData(this)) {
            triggerLiveSync(silent = true)
        }
    }

    private fun refreshLocalState() {
        refreshPermissions()
        val settings = repository.loadSettings()
        val tracking = repository.loadTrackingSnapshot()
        val attendedDates = repository.loadAttendedDates()
        val skippedDates = repository.loadSkippedDates()
        val attendanceRecords = repository.loadAttendanceRecords()
        val holidays = repository.loadHolidays()
        val dailyLogs = repository.loadDailyLogs()
        val dailyDraft = repository.loadDailyDraft()
        val announcements = repository.loadAnnouncements()
        val readAnnouncementIds = repository.loadReadAnnouncementIds()
        val today = LocalDate.now()
        val nextAlarm = ReminderScheduler.syncSchedule(this)

        uiState = uiState.copy(
            settings = settings,
            tracking = tracking,
            attendedDates = attendedDates,
            skippedDates = skippedDates,
            attendanceRecords = attendanceRecords,
            holidays = holidays,
            dailyLogs = dailyLogs,
            dailyDraft = dailyDraft,
            announcements = announcements,
            readAnnouncementIds = readAnnouncementIds,
            todayAttendedTime = repository.getAttendedTime(today),
            nextAlarm = nextAlarm
        )
        MagangHubWidgetProvider.updateAllWidgets(this)
    }

    private fun refreshPermissions() {
        hasNotificationPermission = ReminderNotificationManager.hasNotificationPermission(this)
        canScheduleExactAlarms = ReminderScheduler.canScheduleExactAlarms(this)
    }

    private fun triggerLiveSync(silent: Boolean = false, onMessage: ((String) -> Unit)? = null) {
        if (uiState.isSyncing) return
        uiState = uiState.copy(isSyncing = true)

        lifecycleScope.launch {
            val outcome = MagangHubSyncManager.syncNow(this@MainActivity)
            uiState = uiState.copy(isSyncing = false)
            refreshLocalState()

            if (!silent && onMessage != null) {
                val msg = when (outcome) {
                    is SyncOutcome.Synced -> when (outcome.status) {
                        TrackingStatus.ATTENDED -> "Terkonfirmasi: ${outcome.displayName} SUDAH absen hari ini!"
                        TrackingStatus.HOLIDAY_OR_OFF -> "Hari ini terdeteksi libur / tidak ada absen."
                        else -> "Status terbaru: ${outcome.displayName} BELUM absen hari ini."
                    }
                    is SyncOutcome.NotConnected -> "Akun MagangHub belum terhubung. Silakan login dulu."
                    is SyncOutcome.SessionExpired -> "Sesi login habis. Silakan login ulang ke SIAPkerja ID."
                    is SyncOutcome.Failed -> outcome.message
                }
                onMessage(msg)
            }
        }
    }

    private fun openMagangHubPortal() {
        startActivity(WebViewActivity.createIntent(this, MagangHubConstants.DASHBOARD_URL))
    }

    private fun openMagangHubWithDraftAutoFill() {
        val reportUrl = WebViewActivity.createTodayReportUrl(LocalDate.now())
        startActivity(
            WebViewActivity.createIntent(
                context = this,
                url = reportUrl,
                autoFillDraft = true
            )
        )
    }

    private fun updateDailyDraft(updated: DailyDraft) {
        val withDate = updated.copy(date = LocalDate.now())
        repository.saveDailyDraft(withDate)
        uiState = uiState.copy(dailyDraft = withDate)
    }

    private fun clearDailyDraft() {
        repository.clearDailyDraft()
        uiState = uiState.copy(dailyDraft = DailyDraft(date = LocalDate.now()))
    }

    private fun markAnnouncementsRead(ids: Set<Long>) {
        repository.markAnnouncementsRead(ids)
        uiState = uiState.copy(readAnnouncementIds = repository.loadReadAnnouncementIds())
    }

    private fun disconnectAccount() {
        MagangHubSyncManager.disconnectAccount(this)
        refreshLocalState()
    }

    private fun pinHomeScreenWidget(): Boolean {
        return MagangHubWidgetProvider.requestPinWidget(this)
    }

    private fun openExternalUrl(url: String) {
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    private fun checkForAppUpdate(silent: Boolean, onMessage: ((String) -> Unit)? = null) {
        if (uiState.isCheckingUpdate) return
        uiState = uiState.copy(isCheckingUpdate = true)

        lifecycleScope.launch {
            val result = AppUpdateManager.checkForUpdate(this@MainActivity)
            uiState = uiState.copy(isCheckingUpdate = false)

            when (result) {
                is UpdateCheckResult.UpdateAvailable -> {
                    uiState = uiState.copy(availableUpdate = result.info)
                    if (!silent) {
                        onMessage?.invoke("Update tersedia: v${result.info.versionName}!")
                    }
                }
                is UpdateCheckResult.UpToDate -> {
                    uiState = uiState.copy(availableUpdate = null)
                    if (!silent) {
                        onMessage?.invoke("Aplikasi sudah versi terbaru (v${BuildConfig.VERSION_NAME}).")
                    }
                }
                is UpdateCheckResult.Error -> {
                    if (!silent) {
                        onMessage?.invoke(result.message)
                    }
                }
            }
        }
    }

    private fun downloadAndInstallUpdate(
        updateInfo: AppUpdateInfo,
        onMessage: (String) -> Unit
    ) {
        if (uiState.downloadProgress != null) return

        if (updateInfo.apkDownloadUrl.isNullOrBlank()) {
            openExternalUrl(updateInfo.releasePageUrl)
            return
        }

        if (!AppUpdateManager.canInstallPackages(this)) {
            onMessage("Izinkan 'Install aplikasi tidak dikenal' dulu, lalu tap Download & Install lagi.")
            runCatching { startActivity(AppUpdateManager.createInstallPermissionIntent(this)) }
            return
        }

        uiState = uiState.copy(downloadProgress = 0f)
        lifecycleScope.launch {
            val result = AppUpdateManager.downloadApk(
                context = this@MainActivity,
                updateInfo = updateInfo,
                onProgress = { progress ->
                    runOnUiThread {
                        uiState = uiState.copy(downloadProgress = progress)
                    }
                }
            )
            uiState = uiState.copy(downloadProgress = null)

            when (result) {
                is DownloadInstallResult.ReadyToInstall -> {
                    val launched = AppUpdateManager.launchApkInstaller(this@MainActivity, result.apkFile)
                    if (!launched) {
                        onMessage("Gagal membuka installer Android. Coba unduh lewat GitHub.")
                    }
                }
                is DownloadInstallResult.Failed -> {
                    onMessage(result.message)
                }
            }
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(
                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Uri.parse("package:$packageName")
            )
            runCatching { startActivity(intent) }
        }
    }

    private fun markTodayAttended() {
        val today = LocalDate.now()
        repository.markAttended(today)
        if (repository.loadTrackingSnapshot().profile != null) {
            repository.saveTrackingResult(
                status = TrackingStatus.ATTENDED,
                statusDate = today,
                isHoliday = false,
                isScheduledOffDay = false,
                errorMessage = null
            )
        }
        ReminderNotificationManager.dismissReminder(this)
        refreshLocalState()
    }

    private fun unmarkTodayAttended() {
        val today = LocalDate.now()
        repository.unmarkAttended(today)
        if (repository.loadTrackingSnapshot().profile != null) {
            repository.saveTrackingResult(
                status = TrackingStatus.NOT_ATTENDED,
                statusDate = today,
                isHoliday = false,
                isScheduledOffDay = false,
                errorMessage = null
            )
        }
        refreshLocalState()
    }

    private fun updateEnabled(enabled: Boolean) {
        val updated = uiState.settings.copy(enabled = enabled)
        repository.saveSettings(updated)
        if (!enabled) {
            ReminderNotificationManager.dismissReminder(this)
        }
        refreshLocalState()
    }

    private fun toggleActiveDay(day: DayOfWeek) {
        val current = uiState.settings.activeDays.toMutableSet()
        if (day in current) {
            current.remove(day)
        } else {
            current.add(day)
        }
        repository.saveSettings(
            uiState.settings.copy(activeDays = current),
            markDaysCustomized = true
        )
        refreshLocalState()
    }

    private fun addReminderTime(time: ReminderTime) {
        val updatedTimes = (uiState.settings.reminderTimes + time).distinct().sorted()
        repository.saveSettings(uiState.settings.copy(reminderTimes = updatedTimes))
        refreshLocalState()
    }

    private fun removeReminderTime(time: ReminderTime) {
        val updatedTimes = uiState.settings.reminderTimes.filterNot { it == time }
        if (updatedTimes.isEmpty()) return
        repository.saveSettings(uiState.settings.copy(reminderTimes = updatedTimes))
        refreshLocalState()
    }

    private fun resetDefaultTimes() {
        repository.saveSettings(
            uiState.settings.copy(reminderTimes = MagangHubConstants.DEFAULT_REMINDER_TIMES)
        )
        refreshLocalState()
    }

    private fun sendTestNotification(): Boolean {
        if (!ReminderNotificationManager.hasNotificationPermission(this)) {
            requestNotificationPermission()
            return false
        }
        return ReminderNotificationManager.showReminder(
            context = this,
            targetDate = LocalDate.now(),
            escalationLevel = EscalationLevel.PRIMARY,
            displayName = uiState.tracking.profile?.displayName,
            isTest = true
        )
    }

    companion object {
        const val EXTRA_OPEN_PORTAL = "extra_open_portal"
    }
}
