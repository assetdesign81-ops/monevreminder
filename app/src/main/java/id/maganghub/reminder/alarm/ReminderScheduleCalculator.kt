package id.maganghub.reminder.alarm

import id.maganghub.reminder.data.EscalationLevel
import id.maganghub.reminder.data.ReminderSettings
import id.maganghub.reminder.data.ScheduledAlarm
import java.time.LocalDate
import java.time.ZonedDateTime

object ReminderScheduleCalculator {

    /**
     * Computes the next reminder trigger after [now].
     * Skips dates already in [attendedDates], dates in [skippedDates] (holidays / off-days),
     * and days of week not present in [ReminderSettings.activeDays].
     */
    fun computeNextAlarm(
        settings: ReminderSettings,
        attendedDates: Set<LocalDate>,
        now: ZonedDateTime,
        skippedDates: Set<LocalDate> = emptySet()
    ): ScheduledAlarm? {
        if (!settings.enabled || settings.activeDays.isEmpty() || settings.reminderTimes.isEmpty()) {
            return null
        }

        val sortedTimes = settings.reminderTimes.distinct().sorted()
        val zone = now.zone
        val today = now.toLocalDate()

        for (dayOffset in 0L..14L) {
            val candidateDate = today.plusDays(dayOffset)
            if (candidateDate.dayOfWeek !in settings.activeDays) continue
            if (candidateDate in attendedDates) continue
            if (candidateDate in skippedDates) continue

            sortedTimes.forEachIndexed { index, reminderTime ->
                val candidateTrigger = ZonedDateTime.of(
                    candidateDate,
                    reminderTime.toLocalTime(),
                    zone
                )
                if (candidateTrigger.isAfter(now)) {
                    return ScheduledAlarm(
                        triggerAt = candidateTrigger,
                        targetDate = candidateDate,
                        slotIndex = index,
                        totalSlots = sortedTimes.size,
                        escalationLevel = resolveEscalation(
                            slotIndex = index,
                            totalSlots = sortedTimes.size,
                            hour = reminderTime.hour,
                            minute = reminderTime.minute
                        )
                    )
                }
            }
        }

        return null
    }

    fun resolveEscalation(
        slotIndex: Int,
        totalSlots: Int,
        hour: Int,
        minute: Int
    ): EscalationLevel {
        val totalMinutes = hour * 60 + minute
        if (totalMinutes >= 23 * 60 + 15) {
            return EscalationLevel.URGENT
        }
        return when {
            totalSlots <= 1 -> EscalationLevel.PRIMARY
            slotIndex == 0 -> EscalationLevel.PRIMARY
            slotIndex == totalSlots - 1 && totalSlots >= 3 -> EscalationLevel.URGENT
            else -> EscalationLevel.FOLLOW_UP
        }
    }
}
