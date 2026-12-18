package id.maganghub.reminder.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.maganghub.reminder.alarm.ReminderScheduleCalculator
import id.maganghub.reminder.data.AccountTrackingSnapshot
import id.maganghub.reminder.data.AppUpdateInfo
import id.maganghub.reminder.data.EscalationLevel
import id.maganghub.reminder.data.MagangHubConstants
import id.maganghub.reminder.data.ReminderTime
import id.maganghub.reminder.data.ReminderUiState
import id.maganghub.reminder.data.ScheduledAlarm
import id.maganghub.reminder.data.TrackingStatus
import id.maganghub.reminder.ui.theme.AmberContainer
import id.maganghub.reminder.ui.theme.AmberOnContainer
import id.maganghub.reminder.ui.theme.AmberWarning
import id.maganghub.reminder.ui.theme.UrgentContainer
import id.maganghub.reminder.ui.theme.UrgentOnContainer
import id.maganghub.reminder.ui.theme.UrgentRed
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val StatusRedStart = Color(0xFFDC2626)
private val StatusRedEnd = Color(0xFF991B1B)
private val StatusGreenStart = Color(0xFF16A34A)
private val StatusGreenEnd = Color(0xFF15803D)
private val StatusHolidayStart = Color(0xFF0F766E)
private val StatusHolidayEnd = Color(0xFF115E59)
private val StatusNeutralStart = Color(0xFF334155)
private val StatusNeutralEnd = Color(0xFF1E293B)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderScreen(
    uiState: ReminderUiState,
    appVersionName: String,
    hasNotificationPermission: Boolean,
    canScheduleExactAlarms: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onOpenMagangHubPortal: () -> Unit,
    onSyncNow: (Boolean, ((String) -> Unit)?) -> Unit,
    onDisconnectAccount: () -> Unit,
    onPinWidget: () -> Boolean,
    onCheckForUpdate: ((String) -> Unit) -> Unit,
    onDownloadAndInstallUpdate: (AppUpdateInfo, (String) -> Unit) -> Unit,
    onOpenExternalUrl: (String) -> Unit,
    onMarkTodayAttended: () -> Unit,
    onUnmarkTodayAttended: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleDay: (DayOfWeek) -> Unit,
    onAddReminderTime: (ReminderTime) -> Unit,
    onRemoveReminderTime: (ReminderTime) -> Unit,
    onResetDefaultTimes: () -> Unit,
    onSendTestNotification: () -> Boolean
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showAddTimeDialog by remember { mutableStateOf(false) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showUpdateDialog by remember { mutableStateOf(false) }

    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = ZonedDateTime.now()
            delay(30_000L)
        }
    }

    val today = now.toLocalDate()
    val tracking = uiState.tracking

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "MagangHub Reminder",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = formatIndonesianDate(today),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    if (tracking.profile != null) {
                        IconButton(
                            onClick = {
                                onSyncNow(false) { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                }
                            },
                            enabled = !uiState.isSyncing
                        ) {
                            if (uiState.isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Cek status MagangHub"
                                )
                            }
                        }
                        IconButton(onClick = { showLogoutDialog = true }) {
                            Icon(
                                imageVector = Icons.Rounded.Logout,
                                contentDescription = "Keluar akun"
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            uiState.availableUpdate?.let { updateInfo ->
                item {
                    UpdateAvailableBanner(
                        updateInfo = updateInfo,
                        downloadProgress = uiState.downloadProgress,
                        onOpenUpdate = { showUpdateDialog = true }
                    )
                }
            }

            if (!hasNotificationPermission) {
                item {
                    PermissionBanner(
                        title = "Izin Notifikasi Belum Aktif",
                        description = "Aktifkan izin notifikasi supaya alarm malam bisa berbunyi jika kamu belum absen.",
                        actionLabel = "Izinkan",
                        onAction = onRequestNotificationPermission
                    )
                }
            }

            if (!canScheduleExactAlarms) {
                item {
                    PermissionBanner(
                        title = "Izin Alarm Tepat Waktu (Disarankan)",
                        description = "Izinkan 'Alarm & pengingat' agar alarm malam berbunyi tepat di menit yang dijadwalkan.",
                        actionLabel = "Pengaturan",
                        onAction = onOpenExactAlarmSettings
                    )
                }
            }

            item {
                LiveStatusHeroCard(
                    today = today,
                    nowTime = now.toLocalTime(),
                    tracking = tracking,
                    isSyncing = uiState.isSyncing,
                    nextAlarm = uiState.nextAlarm,
                    remindersEnabled = uiState.settings.enabled,
                    onOpenMagangHubPortal = onOpenMagangHubPortal,
                    onSyncNow = {
                        onSyncNow(false) { msg ->
                            scope.launch { snackbarHostState.showSnackbar(msg) }
                        }
                    },
                    onMarkTodayAttended = {
                        onMarkTodayAttended()
                        scope.launch {
                            snackbarHostState.showSnackbar("Ditandai sudah absen. Widget berubah hijau & alarm malam berhenti.")
                        }
                    },
                    onUnmarkTodayAttended = {
                        onUnmarkTodayAttended()
                        scope.launch {
                            snackbarHostState.showSnackbar("Status diubah ke belum absen. Alarm malam aktif kembali.")
                        }
                    }
                )
            }

            item {
                HomeWidgetSetupCard(
                    tracking = tracking,
                    onPinWidget = {
                        val requested = onPinWidget()
                        scope.launch {
                            if (requested) {
                                snackbarHostState.showSnackbar("Ikuti pop-up untuk memasang widget ke Layar Utama.")
                            } else {
                                snackbarHostState.showSnackbar(
                                    "Tekan lama Layar Utama HP → Widget → pilih 'Status Absen MagangHub'."
                                )
                            }
                        }
                    }
                )
            }

            item {
                ScheduleSettingsCard(
                    enabled = uiState.settings.enabled,
                    activeDays = uiState.settings.activeDays,
                    reminderTimes = uiState.settings.reminderTimes,
                    onToggleEnabled = onToggleEnabled,
                    onToggleDay = onToggleDay,
                    onOpenAddTime = { showAddTimeDialog = true },
                    onRemoveTime = { time ->
                        if (uiState.settings.reminderTimes.size <= 1) {
                            scope.launch {
                                snackbarHostState.showSnackbar("Sisakan minimal 1 jam pengingat.")
                            }
                        } else {
                            onRemoveReminderTime(time)
                        }
                    },
                    onResetDefaultTimes = {
                        onResetDefaultTimes()
                        scope.launch {
                            snackbarHostState.showSnackbar("Jam alarm dikembalikan ke default (21:00, 22:30, 23:30).")
                        }
                    }
                )
            }

            item {
                RecentHistoryCard(
                    today = today,
                    activeDays = uiState.settings.activeDays,
                    attendedDates = uiState.attendedDates
                )
            }

            item {
                TestNotificationCard(
                    onSendTest = {
                        val sent = onSendTestNotification()
                        scope.launch {
                            if (sent) {
                                snackbarHostState.showSnackbar("Notifikasi tes dikirim! Cek panel notifikasi HP-mu.")
                            } else {
                                snackbarHostState.showSnackbar("Izin notifikasi belum diberikan.")
                            }
                        }
                    }
                )
            }

            item {
                AppVersionUpdateCard(
                    appVersionName = appVersionName,
                    isCheckingUpdate = uiState.isCheckingUpdate,
                    availableUpdate = uiState.availableUpdate,
                    onCheckOrShowUpdate = {
                        if (uiState.availableUpdate != null) {
                            showUpdateDialog = true
                        } else {
                            onCheckForUpdate { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        }
                    }
                )
            }

            item {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    val pendingUpdate = uiState.availableUpdate
    if (showUpdateDialog && pendingUpdate != null) {
        UpdateReleaseDialog(
            currentVersion = appVersionName,
            updateInfo = pendingUpdate,
            downloadProgress = uiState.downloadProgress,
            onDismiss = {
                if (uiState.downloadProgress == null) {
                    showUpdateDialog = false
                }
            },
            onDownloadAndInstall = {
                onDownloadAndInstallUpdate(pendingUpdate) { msg ->
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                }
            },
            onOpenGitHub = {
                onOpenExternalUrl(pendingUpdate.releasePageUrl)
            }
        )
    }

    if (showAddTimeDialog) {
        AddReminderTimeDialog(
            onDismiss = { showAddTimeDialog = false },
            onConfirm = { newTime ->
                showAddTimeDialog = false
                if (newTime in uiState.settings.reminderTimes) {
                    scope.launch {
                        snackbarHostState.showSnackbar("Jam ${newTime.formatted()} sudah ada di daftar.")
                    }
                } else {
                    onAddReminderTime(newTime)
                    scope.launch {
                        snackbarHostState.showSnackbar("Alarm malam ${newTime.formatted()} ditambahkan.")
                    }
                }
            }
        )
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = { Text("Putuskan Akun MagangHub?", fontWeight = FontWeight.Bold) },
            text = {
                Text("Sesi login di aplikasi ini akan dihapus dan tracking otomatis berhenti sampai kamu login ulang.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLogoutDialog = false
                        onDisconnectAccount()
                        scope.launch {
                            snackbarHostState.showSnackbar("Akun MagangHub diputuskan.")
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = UrgentRed)
                ) {
                    Text("Keluar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun LiveStatusHeroCard(
    today: LocalDate,
    nowTime: LocalTime,
    tracking: AccountTrackingSnapshot,
    isSyncing: Boolean,
    nextAlarm: ScheduledAlarm?,
    remindersEnabled: Boolean,
    onOpenMagangHubPortal: () -> Unit,
    onSyncNow: () -> Unit,
    onMarkTodayAttended: () -> Unit,
    onUnmarkTodayAttended: () -> Unit
) {
    val gradientColors = when (tracking.status) {
        TrackingStatus.NOT_ATTENDED -> listOf(StatusRedStart, StatusRedEnd)
        TrackingStatus.ATTENDED -> listOf(StatusGreenStart, StatusGreenEnd)
        TrackingStatus.HOLIDAY_OR_OFF -> listOf(StatusHolidayStart, StatusHolidayEnd)
        TrackingStatus.NOT_CONNECTED,
        TrackingStatus.SESSION_EXPIRED -> listOf(StatusNeutralStart, StatusNeutralEnd)
    }

    val badgeLabel = when (tracking.status) {
        TrackingStatus.NOT_ATTENDED -> "BELUM ABSEN"
        TrackingStatus.ATTENDED -> "SUDAH ABSEN"
        TrackingStatus.HOLIDAY_OR_OFF -> if (tracking.isHoliday) "TANGGAL MERAH" else "HARI LIBUR"
        TrackingStatus.SESSION_EXPIRED -> "SESI HABIS"
        TrackingStatus.NOT_CONNECTED -> "BELUM TERHUBUNG"
    }

    val badgeIcon = when (tracking.status) {
        TrackingStatus.NOT_ATTENDED -> Icons.Rounded.Close
        TrackingStatus.ATTENDED -> Icons.Rounded.CheckCircle
        TrackingStatus.HOLIDAY_OR_OFF -> Icons.Rounded.CalendarMonth
        TrackingStatus.SESSION_EXPIRED -> Icons.Rounded.WarningAmber
        TrackingStatus.NOT_CONNECTED -> Icons.Rounded.Login
    }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(gradientColors))
                .padding(18.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Black.copy(alpha = 0.24f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = badgeIcon,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                if (tracking.lastSyncedAtMillis > 0L) {
                    Text(
                        text = if (isSyncing) "Menyegarkan..." else "Sync ${formatSyncTime(tracking.lastSyncedAtMillis)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.82f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = tracking.profile?.displayName ?: "Hubungkan Akun MagangHub",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            val subtitleText = when {
                tracking.profile == null ->
                    "Login pakai SIAPkerja ID agar aplikasi & widget otomatis memantau status absen harianmu."
                tracking.profile.companyName.isNotBlank() && tracking.profile.jobRole.isNotBlank() ->
                    "${tracking.profile.companyName} · ${tracking.profile.jobRole}"
                tracking.profile.companyName.isNotBlank() ->
                    tracking.profile.companyName
                else -> "MagangHub Monev Kemnaker"
            }
            Text(
                text = subtitleText,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.86f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Info strip
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.Black.copy(alpha = 0.20f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (remindersEnabled && nextAlarm != null) {
                            Icons.Rounded.Schedule
                        } else {
                            Icons.Rounded.NotificationsOff
                        },
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    val infoLine = when (tracking.status) {
                        TrackingStatus.NOT_ATTENDED ->
                            "${buildDeadlineSubtitle(nowTime)} ${formatShortNextAlarm(today, nextAlarm, remindersEnabled)}"
                        TrackingStatus.ATTENDED ->
                            "Aman! Widget hijau & alarm malam hari ini nonaktif."
                        TrackingStatus.HOLIDAY_OR_OFF ->
                            "Hari libur terdeteksi dari MagangHub · Tidak ada alarm hari ini."
                        TrackingStatus.SESSION_EXPIRED ->
                            "Sesi SIAPkerja habis. Login ulang agar tracking otomatis jalan lagi."
                        TrackingStatus.NOT_CONNECTED ->
                            "Alarm malam aktif otomatis begitu akun terhubung & belum absen."
                    }
                    Text(
                        text = infoLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.94f)
                    )
                }
            }

            if (!tracking.lastError.isNullOrBlank() && tracking.status != TrackingStatus.SESSION_EXPIRED) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = tracking.lastError,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.8f)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            when (tracking.status) {
                TrackingStatus.NOT_CONNECTED,
                TrackingStatus.SESSION_EXPIRED -> {
                    Button(
                        onClick = onOpenMagangHubPortal,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = StatusNeutralEnd
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Login,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (tracking.status == TrackingStatus.SESSION_EXPIRED) {
                                "Login Ulang SIAPkerja ID"
                            } else {
                                "Login Akun MagangHub"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                TrackingStatus.NOT_ATTENDED -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onOpenMagangHubPortal,
                            modifier = Modifier.weight(1.25f),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = StatusRedEnd
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = "Isi Absen", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onSyncNow,
                            enabled = !isSyncing,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.6f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Cek Status",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                TrackingStatus.ATTENDED,
                TrackingStatus.HOLIDAY_OR_OFF -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onOpenMagangHubPortal,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.6f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OpenInNew,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Buka Portal",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        OutlinedButton(
                            onClick = onSyncNow,
                            enabled = !isSyncing,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.6f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Cek Ulang",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // Optional manual override when offline
            if (tracking.status == TrackingStatus.NOT_CONNECTED) {
                Spacer(modifier = Modifier.height(6.dp))
                TextButton(
                    onClick = onMarkTodayAttended,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(
                        text = "Atau tandai manual sudah absen",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                }
            } else if (tracking.status == TrackingStatus.ATTENDED && !tracking.lastError.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                TextButton(
                    onClick = onUnmarkTodayAttended,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(
                        text = "Ubah manual ke belum absen",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeWidgetSetupCard(
    tracking: AccountTrackingSnapshot,
    onPinWidget: () -> Unit
) {
    val previewColor = when (tracking.status) {
        TrackingStatus.NOT_ATTENDED -> StatusRedStart
        TrackingStatus.ATTENDED -> StatusGreenStart
        TrackingStatus.HOLIDAY_OR_OFF -> StatusHolidayStart
        else -> StatusNeutralStart
    }
    val previewStatusText = when (tracking.status) {
        TrackingStatus.NOT_ATTENDED -> "✕ BELUM ABSEN (Merah)"
        TrackingStatus.ATTENDED -> "✓ SUDAH ABSEN (Hijau)"
        TrackingStatus.HOLIDAY_OR_OFF -> "HARI LIBUR"
        else -> "Login untuk aktifkan warna"
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(previewColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Widgets,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Widget Layar Utama",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Merah saat belum absen · Hijau otomatis saat sudah absen.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = previewColor.copy(alpha = 0.12f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tracking.profile?.displayName ?: "Nama Akun",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = previewColor,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = previewStatusText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = previewColor
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            FilledTonalButton(
                onClick = onPinWidget,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Widgets,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = "Pasang Widget ke Layar Utama", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun PermissionBanner(
    title: String,
    description: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = AmberContainer,
        border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = AmberWarning,
                modifier = Modifier.size(26.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = AmberOnContainer
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = AmberOnContainer.copy(alpha = 0.85f)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(onClick = onAction) {
                Text(
                    text = actionLabel,
                    fontWeight = FontWeight.Bold,
                    color = AmberWarning
                )
            }
        }
    }
}

@Composable
private fun ScheduleSettingsCard(
    enabled: Boolean,
    activeDays: Set<DayOfWeek>,
    reminderTimes: List<ReminderTime>,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleDay: (DayOfWeek) -> Unit,
    onOpenAddTime: () -> Unit,
    onRemoveTime: (ReminderTime) -> Unit,
    onResetDefaultTimes: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Alarm Malam Otomatis",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Hanya berbunyi jika akunmu terdeteksi BELUM absen.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggleEnabled
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))
            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Hari Kerja Aktif",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DayOfWeek.entries.forEach { day ->
                    val selected = day in activeDays
                    val bgColor = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    }
                    val txtColor = if (selected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(bgColor)
                            .clickable { onToggleDay(day) }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = shortIndonesianDay(day),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = txtColor,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Jam Alarm (${reminderTimes.size})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = onResetDefaultTimes,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "Reset Default",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                reminderTimes.forEachIndexed { index, reminderTime ->
                    val level = ReminderScheduleCalculator.resolveEscalation(
                        slotIndex = index,
                        totalSlots = reminderTimes.size,
                        hour = reminderTime.hour,
                        minute = reminderTime.minute
                    )
                    ReminderTimeRow(
                        time = reminderTime,
                        level = level,
                        canDelete = reminderTimes.size > 1,
                        onDelete = { onRemoveTime(reminderTime) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = onOpenAddTime,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = "Tambah Jam Alarm", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun ReminderTimeRow(
    time: ReminderTime,
    level: EscalationLevel,
    canDelete: Boolean,
    onDelete: () -> Unit
) {
    val (badgeText, badgeBg, badgeFg) = when (level) {
        EscalationLevel.PRIMARY -> Triple(
            "Utama",
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer
        )
        EscalationLevel.FOLLOW_UP -> Triple(
            "Susulan",
            AmberContainer,
            AmberOnContainer
        )
        EscalationLevel.URGENT -> Triple(
            "Mendesak",
            UrgentContainer,
            UrgentOnContainer
        )
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Schedule,
                contentDescription = null,
                tint = if (level == EscalationLevel.URGENT) UrgentRed else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = time.formatted(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.width(10.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = badgeBg
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = badgeFg,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            IconButton(
                onClick = onDelete,
                enabled = canDelete
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Hapus jam ${time.formatted()}",
                    tint = if (canDelete) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                    }
                )
            }
        }
    }
}

@Composable
private fun RecentHistoryCard(
    today: LocalDate,
    activeDays: Set<DayOfWeek>,
    attendedDates: Set<LocalDate>
) {
    val last7Days = remember(today) {
        (6L downTo 0L).map { today.minusDays(it) }
    }
    val attendedCount = last7Days.count { it in attendedDates }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Riwayat 7 Hari Terakhir",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "$attendedCount hari hadir",
                    style = MaterialTheme.typography.labelMedium,
                    color = StatusGreenStart,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                last7Days.forEach { date ->
                    val attended = date in attendedDates
                    val isActive = date.dayOfWeek in activeDays
                    val isToday = date == today

                    val circleBg: Color = when {
                        attended -> StatusGreenStart
                        isToday && isActive -> StatusRedStart.copy(alpha = 0.16f)
                        isActive -> MaterialTheme.colorScheme.surfaceVariant
                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    }
                    val circleFg: Color = when {
                        attended -> Color.White
                        isToday && isActive -> StatusRedEnd
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = shortIndonesianDay(date.dayOfWeek),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isToday) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(circleBg),
                            contentAlignment = Alignment.Center
                        ) {
                            if (attended) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Sudah absen",
                                    tint = circleFg,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Text(
                                    text = date.dayOfMonth.toString(),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                                    color = circleFg
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateAvailableBanner(
    updateInfo: AppUpdateInfo,
    downloadProgress: Float?,
    onOpenUpdate: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenUpdate)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(26.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Update Tersedia: v${updateInfo.versionName}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
                Text(
                    text = if (downloadProgress != null) {
                        "Mengunduh APK... ${(downloadProgress * 100).toInt()}%"
                    } else {
                        "Tap untuk lihat perubahan & install versi terbaru."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            FilledTonalButton(
                onClick = onOpenUpdate,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(text = "Update", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun AppVersionUpdateCard(
    appVersionName: String,
    isCheckingUpdate: Boolean,
    availableUpdate: AppUpdateInfo?,
    onCheckOrShowUpdate: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Versi Aplikasi v$appVersionName",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (availableUpdate != null) {
                        "Versi baru v${availableUpdate.versionName} tersedia di GitHub."
                    } else {
                        "Cek update otomatis dari GitHub Releases."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            OutlinedButton(
                onClick = onCheckOrShowUpdate,
                enabled = !isCheckingUpdate,
                shape = RoundedCornerShape(12.dp)
            ) {
                if (isCheckingUpdate) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        text = if (availableUpdate != null) "Update" else "Cek Update",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun UpdateReleaseDialog(
    currentVersion: String,
    updateInfo: AppUpdateInfo,
    downloadProgress: Float?,
    onDismiss: () -> Unit,
    onDownloadAndInstall: () -> Unit,
    onOpenGitHub: () -> Unit
) {
    val sizeLabel = if (updateInfo.apkSizeBytes > 0L) {
        val mb = updateInfo.apkSizeBytes / (1024.0 * 1024.0)
        String.format(Locale.US, " (%.1f MB)", mb)
    } else {
        ""
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Update v${updateInfo.versionName}$sizeLabel",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Versi terpasang: v$currentVersion → Terbaru: v${updateInfo.versionName}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = updateInfo.releaseNotes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (downloadProgress != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { downloadProgress },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Mengunduh APK... ${(downloadProgress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDownloadAndInstall,
                enabled = downloadProgress == null
            ) {
                Text(
                    text = if (downloadProgress != null) "Mengunduh..." else "Download & Install",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            Row {
                TextButton(
                    onClick = onOpenGitHub,
                    enabled = downloadProgress == null
                ) {
                    Text("GitHub")
                }
                TextButton(
                    onClick = onDismiss,
                    enabled = downloadProgress == null
                ) {
                    Text("Nanti")
                }
            }
        }
    )
}

@Composable
private fun TestNotificationCard(
    onSendTest: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Uji Notifikasi",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Pastikan notifikasi alarm & tombol 'Isi Absen' muncul di HP-mu.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            FilledTonalButton(
                onClick = onSendTest,
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(text = "Tes", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddReminderTimeDialog(
    onDismiss: () -> Unit,
    onConfirm: (ReminderTime) -> Unit
) {
    val pickerState = rememberTimePickerState(
        initialHour = 21,
        initialMinute = 0,
        is24Hour = true
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Tambah Jam Alarm Malam",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                TimePicker(state = pickerState)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(ReminderTime(pickerState.hour, pickerState.minute))
                }
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

private fun shortIndonesianDay(day: DayOfWeek): String = when (day) {
    DayOfWeek.MONDAY -> "Sen"
    DayOfWeek.TUESDAY -> "Sel"
    DayOfWeek.WEDNESDAY -> "Rab"
    DayOfWeek.THURSDAY -> "Kam"
    DayOfWeek.FRIDAY -> "Jum"
    DayOfWeek.SATURDAY -> "Sab"
    DayOfWeek.SUNDAY -> "Min"
}

private fun formatIndonesianDate(date: LocalDate): String {
    val locale = Locale.forLanguageTag("id-ID")
    val formatter = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", locale)
    val raw = date.format(formatter)
    return raw.replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
}

private fun formatSyncTime(epochMillis: Long): String {
    val formatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    return Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(formatter)
}

private fun buildDeadlineSubtitle(nowTime: LocalTime): String {
    val deadline = LocalTime.of(MagangHubConstants.DEADLINE_HOUR, MagangHubConstants.DEADLINE_MINUTE)
    if (!nowTime.isBefore(deadline)) {
        return "Batas pengisian 23:59."
    }
    val remaining = Duration.between(nowTime, deadline)
    val hours = remaining.toHours()
    val minutes = remaining.toMinutes() % 60
    return if (hours > 0) {
        "Sisa ${hours}j ${minutes}m sebelum 23:59."
    } else {
        "Sisa $minutes menit lagi sebelum 23:59!"
    }
}

private fun formatShortNextAlarm(
    today: LocalDate,
    nextAlarm: ScheduledAlarm?,
    enabled: Boolean
): String {
    if (!enabled || nextAlarm == null) return "Alarm nonaktif."
    val timeText = String.format(
        Locale.US,
        "%02d:%02d",
        nextAlarm.triggerAt.hour,
        nextAlarm.triggerAt.minute
    )
    return if (nextAlarm.targetDate == today) {
        "Alarm berikutnya pukul $timeText."
    } else {
        "Alarm berikutnya ${shortIndonesianDay(nextAlarm.targetDate.dayOfWeek)} $timeText."
    }
}
