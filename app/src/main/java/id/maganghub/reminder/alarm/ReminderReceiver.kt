package id.maganghub.reminder.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import id.maganghub.reminder.data.EscalationLevel
import id.maganghub.reminder.data.ReminderRepository
import id.maganghub.reminder.data.TrackingStatus
import id.maganghub.reminder.notification.ReminderNotificationManager
import id.maganghub.reminder.sync.MagangHubSyncManager
import id.maganghub.reminder.sync.SyncOutcome
import id.maganghub.reminder.widget.MagangHubWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val pendingResult = goAsync()

        val targetDate = intent.getStringExtra(ReminderScheduler.EXTRA_TARGET_DATE)
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: LocalDate.now()

        val escalationLevel = intent.getStringExtra(ReminderScheduler.EXTRA_ESCALATION_LEVEL)
            ?.let { runCatching { EscalationLevel.valueOf(it) }.getOrNull() }
            ?: EscalationLevel.PRIMARY

        val slotIndex = intent.getIntExtra(ReminderScheduler.EXTRA_SLOT_INDEX, 0)
        val totalSlots = intent.getIntExtra(ReminderScheduler.EXTRA_TOTAL_SLOTS, 1)
        val triggerMillis = intent.getLongExtra(ReminderScheduler.EXTRA_TRIGGER_EPOCH_MILLIS, -1L)

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val repository = ReminderRepository(appContext)
                val settings = repository.loadSettings()
                if (!settings.enabled) {
                    ReminderScheduler.cancelScheduledAlarm(appContext)
                    return@launch
                }

                // Live check against MagangHub Monev right before ringing the evening alarm
                val outcome = MagangHubSyncManager.syncNow(appContext)
                val profileName = repository.loadTrackingSnapshot().profile?.displayName

                when (outcome) {
                    is SyncOutcome.Synced -> {
                        if (outcome.status == TrackingStatus.NOT_ATTENDED) {
                            ReminderNotificationManager.showReminder(
                                context = appContext,
                                targetDate = outcome.date,
                                escalationLevel = escalationLevel,
                                displayName = outcome.displayName,
                                slotIndex = slotIndex,
                                totalSlots = totalSlots
                            )
                        }
                        // If ATTENDED or HOLIDAY_OR_OFF, syncNow already updated widget & dismissed alarm
                    }

                    is SyncOutcome.SessionExpired -> {
                        ReminderNotificationManager.showSessionExpiredNotification(
                            context = appContext,
                            displayName = profileName
                        )
                        if (!repository.isAttended(targetDate)) {
                            ReminderNotificationManager.showReminder(
                                context = appContext,
                                targetDate = targetDate,
                                escalationLevel = escalationLevel,
                                displayName = profileName,
                                slotIndex = slotIndex,
                                totalSlots = totalSlots
                            )
                        }
                    }

                    is SyncOutcome.NotConnected,
                    is SyncOutcome.Failed -> {
                        // Offline or not connected fallback: use local tracking state
                        if (!repository.isAttended(targetDate) && targetDate !in repository.loadSkippedDates()) {
                            ReminderNotificationManager.showReminder(
                                context = appContext,
                                targetDate = targetDate,
                                escalationLevel = escalationLevel,
                                displayName = profileName,
                                slotIndex = slotIndex,
                                totalSlots = totalSlots
                            )
                        }
                    }
                }

                // Advance reference slightly past trigger time so early wake-ups never double-fire
                val now = ZonedDateTime.now()
                val safeNextReference = if (triggerMillis > 0L) {
                    val triggerTime = ZonedDateTime.ofInstant(
                        Instant.ofEpochMilli(triggerMillis),
                        ZoneId.systemDefault()
                    ).plusSeconds(30)
                    if (triggerTime.isAfter(now)) triggerTime else now
                } else {
                    now.plusMinutes(1)
                }

                ReminderScheduler.syncSchedule(appContext, referenceNow = safeNextReference)
                MagangHubWidgetProvider.updateAllWidgets(appContext)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
