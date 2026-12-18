package id.maganghub.reminder

import id.maganghub.reminder.alarm.ReminderScheduleCalculator
import id.maganghub.reminder.data.EscalationLevel
import id.maganghub.reminder.data.MagangHubConstants
import id.maganghub.reminder.data.ReminderSettings
import id.maganghub.reminder.data.ReminderTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class ReminderScheduleCalculatorTest {

    private val jakarta = ZoneId.of("Asia/Jakarta")

    private val defaultSettings = ReminderSettings(
        enabled = true,
        activeDays = MagangHubConstants.DEFAULT_ACTIVE_DAYS,
        reminderTimes = listOf(
            ReminderTime(21, 0),
            ReminderTime(22, 30),
            ReminderTime(23, 30)
        )
    )

    @Test
    fun picksFirstReminderOfTodayWhenNotYetAttended() {
        val now = ZonedDateTime.of(2026, 12, 18, 18, 0, 0, 0, jakarta)
        val next = ReminderScheduleCalculator.computeNextAlarm(
            settings = defaultSettings,
            attendedDates = emptySet(),
            now = now
        )

        assertNotNull(next)
        assertEquals(LocalDate.of(2026, 12, 18), next!!.targetDate)
        assertEquals(21, next.triggerAt.hour)
        assertEquals(0, next.triggerAt.minute)
        assertEquals(EscalationLevel.PRIMARY, next.escalationLevel)
    }

    @Test
    fun advancesToFollowUpAfterPrimaryTimePasses() {
        val now = ZonedDateTime.of(2026, 12, 18, 21, 0, 30, 0, jakarta)
        val next = ReminderScheduleCalculator.computeNextAlarm(
            settings = defaultSettings,
            attendedDates = emptySet(),
            now = now
        )

        assertNotNull(next)
        assertEquals(LocalDate.of(2026, 12, 18), next!!.targetDate)
        assertEquals(22, next.triggerAt.hour)
        assertEquals(30, next.triggerAt.minute)
        assertEquals(EscalationLevel.FOLLOW_UP, next.escalationLevel)
    }

    @Test
    fun escalatesToUrgentAtFinalSlot() {
        val now = ZonedDateTime.of(2026, 12, 18, 22, 31, 0, 0, jakarta)
        val next = ReminderScheduleCalculator.computeNextAlarm(
            settings = defaultSettings,
            attendedDates = emptySet(),
            now = now
        )

        assertNotNull(next)
        assertEquals(23, next!!.triggerAt.hour)
        assertEquals(30, next.triggerAt.minute)
        assertEquals(EscalationLevel.URGENT, next.escalationLevel)
    }

    @Test
    fun skipsRemainingTodayAlarmsAndWeekendOnceMarkedAttended() {
        val friday = LocalDate.of(2026, 12, 18)
        val now = ZonedDateTime.of(2026, 12, 18, 21, 15, 0, 0, jakarta)
        val next = ReminderScheduleCalculator.computeNextAlarm(
            settings = defaultSettings,
            attendedDates = setOf(friday),
            now = now
        )

        assertNotNull(next)
        assertEquals(LocalDate.of(2026, 12, 21), next!!.targetDate)
        assertEquals(DayOfWeek.MONDAY, next.targetDate.dayOfWeek)
        assertEquals(21, next.triggerAt.hour)
        assertEquals(0, next.triggerAt.minute)
        assertEquals(EscalationLevel.PRIMARY, next.escalationLevel)
    }

    @Test
    fun skipsServerReportedHolidayDates() {
        // Friday 2026-12-25 is a holiday -> jump to Monday 2026-12-28 21:00
        val holiday = LocalDate.of(2026, 12, 25)
        val now = ZonedDateTime.of(2026, 12, 25, 10, 0, 0, 0, jakarta)
        val next = ReminderScheduleCalculator.computeNextAlarm(
            settings = defaultSettings,
            attendedDates = emptySet(),
            skippedDates = setOf(holiday),
            now = now
        )

        assertNotNull(next)
        assertEquals(LocalDate.of(2026, 12, 28), next!!.targetDate)
        assertEquals(DayOfWeek.MONDAY, next.targetDate.dayOfWeek)
    }

    @Test
    fun returnsNullWhenDisabled() {
        val now = ZonedDateTime.of(2026, 12, 18, 18, 0, 0, 0, jakarta)
        val next = ReminderScheduleCalculator.computeNextAlarm(
            settings = defaultSettings.copy(enabled = false),
            attendedDates = emptySet(),
            now = now
        )
        assertNull(next)
    }
}
