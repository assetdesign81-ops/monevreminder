package id.maganghub.reminder.notification

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import id.maganghub.reminder.MainActivity
import id.maganghub.reminder.R
import id.maganghub.reminder.alarm.NotificationActionReceiver
import id.maganghub.reminder.data.EscalationLevel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

object ReminderNotificationManager {

    const val CHANNEL_ID = "maganghub_attendance_reminder"
    const val UPDATE_CHANNEL_ID = "maganghub_app_updates"
    const val MENTOR_CHANNEL_ID = "maganghub_mentor_status"
    const val NOTIFICATION_ID = 2026
    const val SESSION_NOTIFICATION_ID = 2027
    const val UPDATE_NOTIFICATION_ID = 2028
    const val MENTOR_APPROVED_NOTIFICATION_ID = 2029
    const val MENTOR_REJECTED_NOTIFICATION_ID = 2030
    const val ANNOUNCEMENT_NOTIFICATION_ID = 2031

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Pengingat Absen MagangHub",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Pengingat berulang malam hari hingga absen MagangHub terdeteksi selesai."
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 350L, 200L, 350L)
        }
        manager.createNotificationChannel(channel)

        val updateChannel = NotificationChannel(
            UPDATE_CHANNEL_ID,
            "Update Aplikasi",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Notifikasi saat tersedia versi terbaru MagangHub Reminder."
        }
        manager.createNotificationChannel(updateChannel)

        val mentorChannel = NotificationChannel(
            MENTOR_CHANNEL_ID,
            "Persetujuan Mentor & Pengumuman",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Notifikasi saat laporan disetujui/ditolak mentor atau ada pengumuman baru MagangHub."
        }
        manager.createNotificationChannel(mentorChannel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    fun showReminder(
        context: Context,
        targetDate: LocalDate,
        escalationLevel: EscalationLevel,
        displayName: String? = null,
        slotIndex: Int = 0,
        totalSlots: Int = 1,
        isTest: Boolean = false
    ): Boolean {
        ensureChannel(context)
        if (!hasNotificationPermission(context)) return false

        val (title, body) = buildNotificationCopy(
            escalationLevel = escalationLevel,
            displayName = displayName,
            slotIndex = slotIndex,
            totalSlots = totalSlots,
            isTest = isTest
        )

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            context,
            3001,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val openPortalIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_PORTAL, true)
        }
        val openPortalPendingIntent = PendingIntent.getActivity(
            context,
            3002,
            openPortalIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val markDoneIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_MARK_ATTENDED
            putExtra(NotificationActionReceiver.EXTRA_TARGET_DATE, targetDate.toString())
        }
        val markDonePendingIntent = PendingIntent.getBroadcast(
            context,
            3003,
            markDoneIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(openAppPendingIntent)
            .setAutoCancel(false)
            .setOnlyAlertOnce(false)
            .addAction(
                R.drawable.ic_open_web,
                "Isi Absen",
                openPortalPendingIntent
            )
            .addAction(
                R.drawable.ic_check_done,
                "Sudah Absen",
                markDonePendingIntent
            )
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        return true
    }

    @SuppressLint("MissingPermission")
    fun showSessionExpiredNotification(context: Context, displayName: String?) {
        ensureChannel(context)
        if (!hasNotificationPermission(context)) return

        val openLoginIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_PORTAL, true)
        }
        val openLoginPendingIntent = PendingIntent.getActivity(
            context,
            3010,
            openLoginIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val greeting = if (!displayName.isNullOrBlank()) "$displayName, sesi" else "Sesi"
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Login Ulang MagangHub")
            .setContentText("$greeting login SIAPkerja habis. Tap untuk login ulang agar status absen tetap terpantau otomatis.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openLoginPendingIntent)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(SESSION_NOTIFICATION_ID, notification)
    }

    @SuppressLint("MissingPermission")
    fun showUpdateAvailableNotification(context: Context, versionName: String) {
        ensureChannel(context)
        if (!hasNotificationPermission(context)) return

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            context,
            3020,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, UPDATE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Update Tersedia: v$versionName")
            .setContentText("Versi terbaru MagangHub Reminder sudah siap. Tap untuk langsung download & install.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(openAppPendingIntent)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(UPDATE_NOTIFICATION_ID, notification)
    }

    @SuppressLint("MissingPermission")
    fun showMentorApprovalNotification(context: Context, dates: List<LocalDate>) {
        if (dates.isEmpty()) return
        ensureChannel(context)
        if (!hasNotificationPermission(context)) return

        val formattedDates = formatShortDateList(dates)
        val openAppPendingIntent = createOpenAppPendingIntent(context, 3021)
        val title = if (dates.size == 1) "Laporan Disetujui Mentor!" else "${dates.size} Laporan Disetujui Mentor!"
        val body = "Laporan kehadiran tanggal $formattedDates sudah disetujui mentor di MagangHub."

        val notification = NotificationCompat.Builder(context, MENTOR_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_check_done)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(openAppPendingIntent)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(MENTOR_APPROVED_NOTIFICATION_ID, notification)
    }

    @SuppressLint("MissingPermission")
    fun showMentorRejectionNotification(context: Context, dates: List<LocalDate>) {
        if (dates.isEmpty()) return
        ensureChannel(context)
        if (!hasNotificationPermission(context)) return

        val formattedDates = formatShortDateList(dates)
        val openPortalIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_PORTAL, true)
        }
        val openPortalPendingIntent = PendingIntent.getActivity(
            context,
            3022,
            openPortalIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val body = "Laporan tanggal $formattedDates ditolak atau perlu revisi mentor. Tap untuk segera periksa di MagangHub."
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Laporan Perlu Revisi!")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openPortalPendingIntent)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(MENTOR_REJECTED_NOTIFICATION_ID, notification)
    }

    @SuppressLint("MissingPermission")
    fun showNewAnnouncementNotification(context: Context, latestTitle: String, newCount: Int) {
        ensureChannel(context)
        if (!hasNotificationPermission(context)) return

        val openAppPendingIntent = createOpenAppPendingIntent(context, 3023)
        val title = if (newCount == 1) "Pengumuman Baru MagangHub" else "$newCount Pengumuman Baru MagangHub"
        val notification = NotificationCompat.Builder(context, MENTOR_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(latestTitle)
            .setStyle(NotificationCompat.BigTextStyle().bigText(latestTitle))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(openAppPendingIntent)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(ANNOUNCEMENT_NOTIFICATION_ID, notification)
    }

    private fun createOpenAppPendingIntent(context: Context, requestCode: Int): PendingIntent {
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun formatShortDateList(dates: List<LocalDate>): String {
        val fmt = DateTimeFormatter.ofPattern("d MMM", Locale.forLanguageTag("id-ID"))
        return dates.sorted().joinToString(", ") { it.format(fmt) }
    }

    fun dismissReminder(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    private fun buildNotificationCopy(
        escalationLevel: EscalationLevel,
        displayName: String?,
        slotIndex: Int,
        totalSlots: Int,
        isTest: Boolean
    ): Pair<String, String> {
        val namePrefix = if (!displayName.isNullOrBlank()) "$displayName, " else ""
        if (isTest) {
            return "Tes Pengingat MagangHub" to
                "Notifikasi berfungsi! Tap 'Isi Absen' untuk buka MagangHub atau 'Sudah Absen' untuk menandai selesai."
        }

        val stepSuffix = if (totalSlots > 1) " (${slotIndex + 1}/$totalSlots)" else ""
        return when (escalationLevel) {
            EscalationLevel.PRIMARY ->
                "${namePrefix}waktunya absen MagangHub!$stepSuffix".replaceFirstChar { it.uppercase() } to
                    "Akunmu terdeteksi BELUM absen hari ini. Segera isi laporan harian sebelum pukul 23:59 WIB."

            EscalationLevel.FOLLOW_UP ->
                "${namePrefix}belum absen MagangHub!$stepSuffix".replaceFirstChar { it.uppercase() } to
                    "Pengingat susulan: laporan harianmu masih kosong di MagangHub. Jangan sampai lewat 23:59 WIB."

            EscalationLevel.URGENT ->
                "URGENT! ${namePrefix}segera absen!$stepSuffix" to
                    "Batas pengisian laporan MagangHub hari ini (23:59 WIB) sebentar lagi tutup! Tap Isi Absen sekarang."
        }
    }
}
