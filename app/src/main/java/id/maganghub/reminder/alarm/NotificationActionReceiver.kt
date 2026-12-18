package id.maganghub.reminder.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import id.maganghub.reminder.data.ReminderRepository
import id.maganghub.reminder.data.TrackingStatus
import id.maganghub.reminder.notification.ReminderNotificationManager
import id.maganghub.reminder.widget.MagangHubWidgetProvider
import java.time.LocalDate

class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_MARK_ATTENDED) return

        val appContext = context.applicationContext
        val targetDate = intent.getStringExtra(EXTRA_TARGET_DATE)
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: LocalDate.now()

        val repository = ReminderRepository(appContext)
        repository.markAttended(targetDate)
        if (repository.loadTrackingSnapshot().profile != null) {
            repository.saveTrackingResult(
                status = TrackingStatus.ATTENDED,
                statusDate = targetDate,
                isHoliday = false,
                isScheduledOffDay = false,
                errorMessage = null
            )
        }

        ReminderNotificationManager.dismissReminder(appContext)
        ReminderScheduler.syncSchedule(appContext)
        MagangHubWidgetProvider.updateAllWidgets(appContext)
    }

    companion object {
        const val ACTION_MARK_ATTENDED = "id.maganghub.reminder.ACTION_MARK_ATTENDED"
        const val EXTRA_TARGET_DATE = "extra_target_date"
    }
}
