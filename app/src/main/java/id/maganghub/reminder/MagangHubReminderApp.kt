package id.maganghub.reminder

import android.app.Application
import id.maganghub.reminder.alarm.ReminderScheduler
import id.maganghub.reminder.notification.ReminderNotificationManager
import id.maganghub.reminder.sync.MagangHubSyncManager

class MagangHubReminderApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ReminderNotificationManager.ensureChannel(this)
        ReminderScheduler.syncSchedule(this)
        MagangHubSyncManager.schedulePeriodicSync(this)
    }
}
