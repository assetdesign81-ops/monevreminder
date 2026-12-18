package id.maganghub.reminder.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import id.maganghub.reminder.MainActivity
import id.maganghub.reminder.R
import id.maganghub.reminder.alarm.ReminderScheduleCalculator
import id.maganghub.reminder.data.ReminderRepository
import id.maganghub.reminder.data.TrackingStatus
import id.maganghub.reminder.sync.MagangHubSyncManager
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class MagangHubWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetIds.forEach { widgetId ->
            updateSingleWidget(context, appWidgetManager, widgetId, isRefreshing = false)
        }
        MagangHubSyncManager.enqueueImmediateSync(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH_WIDGET) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, MagangHubWidgetProvider::class.java)
            )
            ids.forEach { widgetId ->
                updateSingleWidget(context, manager, widgetId, isRefreshing = true)
            }
            MagangHubSyncManager.enqueueImmediateSync(context)
        }
    }

    companion object {
        const val ACTION_REFRESH_WIDGET = "id.maganghub.reminder.widget.ACTION_REFRESH_WIDGET"
        private val TIME_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("HH:mm", Locale.US)

        fun updateAllWidgets(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val component = ComponentName(appContext, MagangHubWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return

            ids.forEach { widgetId ->
                updateSingleWidget(appContext, manager, widgetId, isRefreshing = false)
            }
        }

        fun requestPinWidget(context: Context): Boolean {
            val manager = AppWidgetManager.getInstance(context)
            if (!manager.isRequestPinAppWidgetSupported) return false
            val provider = ComponentName(context, MagangHubWidgetProvider::class.java)
            return manager.requestPinAppWidget(provider, null, null)
        }

        private fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            isRefreshing: Boolean
        ) {
            val repository = ReminderRepository(context)
            val tracking = repository.loadTrackingSnapshot()
            val settings = repository.loadSettings()
            val nextAlarm = ReminderScheduleCalculator.computeNextAlarm(
                settings = settings,
                attendedDates = repository.loadAttendedDates(),
                skippedDates = repository.loadSkippedDates(),
                now = ZonedDateTime.now()
            )

            val views = RemoteViews(context.packageName, R.layout.widget_maganghub)

            val backgroundRes = when (tracking.status) {
                TrackingStatus.NOT_ATTENDED -> R.drawable.widget_bg_red
                TrackingStatus.ATTENDED -> R.drawable.widget_bg_green
                TrackingStatus.HOLIDAY_OR_OFF -> R.drawable.widget_bg_holiday
                TrackingStatus.NOT_CONNECTED,
                TrackingStatus.SESSION_EXPIRED -> R.drawable.widget_bg_neutral
            }
            views.setInt(R.id.widget_root, "setBackgroundResource", backgroundRes)

            val displayName = tracking.profile?.displayName ?: "Akun Belum Terhubung"
            val companyText = when {
                tracking.profile != null && tracking.profile.companyName.isNotBlank() ->
                    tracking.profile.companyName
                tracking.profile != null -> "MagangHub Monev"
                else -> "Tap untuk login SIAPkerja ID"
            }

            val badgeText = when (tracking.status) {
                TrackingStatus.NOT_ATTENDED -> "✕  BELUM ABSEN"
                TrackingStatus.ATTENDED -> "✓  SUDAH ABSEN"
                TrackingStatus.HOLIDAY_OR_OFF -> if (tracking.isHoliday) "TANGGAL MERAH" else "HARI LIBUR"
                TrackingStatus.SESSION_EXPIRED -> "SESI HABIS · LOGIN ULANG"
                TrackingStatus.NOT_CONNECTED -> "HUBUNGKAN AKUN"
            }

            val syncSuffix = if (isRefreshing) {
                "Menyegarkan..."
            } else if (tracking.lastSyncedAtMillis > 0L) {
                val syncTime = Instant.ofEpochMilli(tracking.lastSyncedAtMillis)
                    .atZone(ZoneId.systemDefault())
                    .format(TIME_FORMATTER)
                "Update $syncTime"
            } else {
                ""
            }

            val footerText = when {
                isRefreshing -> "Mengecek status absen ke MagangHub..."
                tracking.status == TrackingStatus.NOT_ATTENDED -> {
                    val alarmPart = if (settings.enabled && nextAlarm != null && nextAlarm.targetDate == LocalDate.now()) {
                        val t = String.format(
                            Locale.US,
                            "%02d:%02d",
                            nextAlarm.triggerAt.hour,
                            nextAlarm.triggerAt.minute
                        )
                        "Alarm $t · Batas 23:59"
                    } else {
                        "Tap untuk isi absen sebelum 23:59"
                    }
                    joinWithDot(alarmPart, syncSuffix)
                }
                tracking.status == TrackingStatus.ATTENDED ->
                    joinWithDot("Aman! Alarm malam nonaktif", syncSuffix)
                tracking.status == TrackingStatus.HOLIDAY_OR_OFF ->
                    joinWithDot("Tidak ada jadwal absen hari ini", syncSuffix)
                tracking.status == TrackingStatus.SESSION_EXPIRED ->
                    "Tap untuk login ulang agar tracking aktif"
                else -> "Tap untuk mulai pantau akun MagangHub"
            }

            views.setTextViewText(R.id.widget_user_name, displayName)
            views.setTextViewText(R.id.widget_company, companyText)
            views.setTextViewText(R.id.widget_status_badge, badgeText)
            views.setTextViewText(R.id.widget_footer, footerText)

            val shouldOpenPortalDirectly = tracking.status == TrackingStatus.NOT_ATTENDED ||
                tracking.status == TrackingStatus.SESSION_EXPIRED
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_PORTAL, shouldOpenPortalDirectly)
            }
            val openPendingIntent = PendingIntent.getActivity(
                context,
                4001 + appWidgetId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openPendingIntent)

            val refreshIntent = Intent(context, MagangHubWidgetProvider::class.java).apply {
                action = ACTION_REFRESH_WIDGET
            }
            val refreshPendingIntent = PendingIntent.getBroadcast(
                context,
                4501,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_refresh_button, refreshPendingIntent)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        private fun joinWithDot(left: String, right: String): String {
            return if (right.isBlank()) left else "$left · $right"
        }
    }
}
