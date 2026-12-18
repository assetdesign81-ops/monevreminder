package id.maganghub.reminder.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import id.maganghub.reminder.data.ReminderRepository
import id.maganghub.reminder.data.ScheduledAlarm
import java.time.ZonedDateTime

object ReminderScheduler {

    private const val REQUEST_CODE_NEXT_ALARM = 1001

    const val EXTRA_TARGET_DATE = "extra_target_date"
    const val EXTRA_ESCALATION_LEVEL = "extra_escalation_level"
    const val EXTRA_SLOT_INDEX = "extra_slot_index"
    const val EXTRA_TOTAL_SLOTS = "extra_total_slots"
    const val EXTRA_TRIGGER_EPOCH_MILLIS = "extra_trigger_epoch_millis"

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return alarmManager.canScheduleExactAlarms()
    }

    /**
     * Recomputes and registers the single next alarm based on current settings,
     * attendance state, and server-reported holiday/off-day dates.
     */
    fun syncSchedule(
        context: Context,
        referenceNow: ZonedDateTime = ZonedDateTime.now()
    ): ScheduledAlarm? {
        val appContext = context.applicationContext
        val repository = ReminderRepository(appContext)
        val settings = repository.loadSettings()
        val attendedDates = repository.loadAttendedDates()
        val skippedDates = repository.loadSkippedDates()

        val nextAlarm = ReminderScheduleCalculator.computeNextAlarm(
            settings = settings,
            attendedDates = attendedDates,
            skippedDates = skippedDates,
            now = referenceNow
        )

        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (nextAlarm == null) {
            cancelScheduledAlarm(appContext, alarmManager)
            return null
        }

        val triggerMillis = nextAlarm.triggerAt.toInstant().toEpochMilli()
        val pendingIntent = buildAlarmPendingIntent(appContext, nextAlarm, triggerMillis)

        if (canScheduleExactAlarms(appContext)) {
            runCatching {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerMillis,
                    pendingIntent
                )
            }.onFailure {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerMillis,
                    pendingIntent
                )
            }
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerMillis,
                pendingIntent
            )
        }

        return nextAlarm
    }

    fun cancelScheduledAlarm(
        context: Context,
        alarmManager: AlarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    ) {
        val intent = Intent(context.applicationContext, ReminderReceiver::class.java)
        val existing = PendingIntent.getBroadcast(
            context.applicationContext,
            REQUEST_CODE_NEXT_ALARM,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (existing != null) {
            alarmManager.cancel(existing)
            existing.cancel()
        }
    }

    private fun buildAlarmPendingIntent(
        context: Context,
        alarm: ScheduledAlarm,
        triggerMillis: Long
    ): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_TARGET_DATE, alarm.targetDate.toString())
            putExtra(EXTRA_ESCALATION_LEVEL, alarm.escalationLevel.name)
            putExtra(EXTRA_SLOT_INDEX, alarm.slotIndex)
            putExtra(EXTRA_TOTAL_SLOTS, alarm.totalSlots)
            putExtra(EXTRA_TRIGGER_EPOCH_MILLIS, triggerMillis)
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_NEXT_ALARM,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
