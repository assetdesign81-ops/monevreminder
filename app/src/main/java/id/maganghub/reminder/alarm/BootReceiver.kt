package id.maganghub.reminder.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import id.maganghub.reminder.sync.MagangHubSyncManager
import id.maganghub.reminder.widget.MagangHubWidgetProvider

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        runCatching {
            ReminderScheduler.syncSchedule(appContext)
            MagangHubSyncManager.schedulePeriodicSync(appContext)
            MagangHubWidgetProvider.updateAllWidgets(appContext)
        }
    }
}
