package id.maganghub.reminder

import id.maganghub.reminder.data.AttendanceRecord
import id.maganghub.reminder.data.AttendanceRecordState
import id.maganghub.reminder.data.DailyDraft
import id.maganghub.reminder.data.HolidayRecord
import id.maganghub.reminder.data.MagangHubConstants
import id.maganghub.reminder.network.MagangHubApiClient
import id.maganghub.reminder.sync.MagangHubSyncManager
import id.maganghub.reminder.ui.CalendarDayKind
import id.maganghub.reminder.ui.InternshipPeriodCalculator
import id.maganghub.reminder.ui.classifyCalendarDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AttendanceCalendarTest {

    @Test
    fun buildsMonthlyInternshipPeriodsMatchingMonev() {
        val start = LocalDate.of(2026, 12, 14)
        val end = LocalDate.of(2027, 6, 13)
        val today = LocalDate.of(2026, 12, 18)

        val periods = InternshipPeriodCalculator.buildPeriods(start, end, today)
        assertEquals(6, periods.size)
        assertEquals(1, periods[0].number)
        assertEquals(LocalDate.of(2026, 12, 14), periods[0].startDate)
        assertEquals(LocalDate.of(2027, 1, 13), periods[0].endDate)
        assertEquals(LocalDate.of(2027, 6, 13), periods.last().endDate)
        assertEquals(0, InternshipPeriodCalculator.findInitialPeriodIndex(periods, today))
    }

    @Test
    fun alignsCalendarGridToMondayStart() {
        // 2026-12-14 is Monday -> 0 leading nulls; 2027-01-13 is Wednesday -> 4 trailing nulls
        val weeks = InternshipPeriodCalculator.buildCalendarWeeks(
            LocalDate.of(2026, 12, 14),
            LocalDate.of(2027, 1, 13)
        )
        assertEquals(5, weeks.size)
        assertEquals(LocalDate.of(2026, 12, 14), weeks[0][0])
        assertEquals(LocalDate.of(2027, 1, 13), weeks[4][2])
        assertNull(weeks[4][3])
    }

    @Test
    fun classifiesApprovedPendingMissedTodayAndHolidayDays() {
        val today = LocalDate.of(2026, 12, 18)
        val records = mapOf(
            LocalDate.of(2026, 12, 14) to AttendanceRecord(
                date = LocalDate.of(2026, 12, 14),
                rawStatus = "PRESENT",
                approvalStatus = "APPROVED",
                state = AttendanceRecordState.PRESENT_APPROVED
            ),
            LocalDate.of(2026, 12, 16) to AttendanceRecord(
                date = LocalDate.of(2026, 12, 16),
                rawStatus = "PRESENT",
                approvalStatus = "SUBMITTED",
                state = AttendanceRecordState.PRESENT_PENDING
            )
        )
        val holidays = mapOf(
            LocalDate.of(2026, 12, 25) to HolidayRecord(
                date = LocalDate.of(2026, 12, 25),
                name = "Kelahiran Yesus Kristus"
            )
        )

        assertEquals(
            CalendarDayKind.APPROVED,
            classifyCalendarDay(LocalDate.of(2026, 12, 14), today, MagangHubConstants.DEFAULT_ACTIVE_DAYS, emptySet(), records, holidays)
        )
        assertEquals(
            CalendarDayKind.PENDING,
            classifyCalendarDay(LocalDate.of(2026, 12, 16), today, MagangHubConstants.DEFAULT_ACTIVE_DAYS, emptySet(), records, holidays)
        )
        assertEquals(
            CalendarDayKind.MISSED,
            classifyCalendarDay(LocalDate.of(2026, 12, 17), today, MagangHubConstants.DEFAULT_ACTIVE_DAYS, emptySet(), records, holidays)
        )
        assertEquals(
            CalendarDayKind.TODAY_UNFILLED,
            classifyCalendarDay(today, today, MagangHubConstants.DEFAULT_ACTIVE_DAYS, emptySet(), records, holidays)
        )
        assertEquals(
            CalendarDayKind.OFF_DAY,
            classifyCalendarDay(LocalDate.of(2026, 12, 19), today, MagangHubConstants.DEFAULT_ACTIVE_DAYS, emptySet(), records, holidays)
        )
        assertEquals(
            CalendarDayKind.HOLIDAY,
            classifyCalendarDay(LocalDate.of(2026, 12, 25), today, MagangHubConstants.DEFAULT_ACTIVE_DAYS, emptySet(), records, holidays)
        )
    }

    @Test
    fun filtersHolidaysStrictlyByNationalAndInternshipRegion() {
        // National holiday always applies
        assertTrue(
            MagangHubApiClient.isHolidayApplicableToUser(
                scope = "NATIONAL",
                holidayProvinceCode = null,
                holidayRegencyCode = null,
                userProvinceCode = "31",
                userRegencyCode = "3174"
            )
        )
        // Other province holiday (e.g. Bali 51 or Papua 91) must NOT apply to DKI Jakarta (31)
        assertFalse(
            MagangHubApiClient.isHolidayApplicableToUser(
                scope = "PROVINCE",
                holidayProvinceCode = "51",
                holidayRegencyCode = null,
                userProvinceCode = "31",
                userRegencyCode = "3174"
            )
        )
        // Matching province holiday applies
        assertTrue(
            MagangHubApiClient.isHolidayApplicableToUser(
                scope = "PROVINCE",
                holidayProvinceCode = "31",
                holidayRegencyCode = null,
                userProvinceCode = "31",
                userRegencyCode = "3174"
            )
        )
        // Other regency holiday must NOT apply
        assertFalse(
            MagangHubApiClient.isHolidayApplicableToUser(
                scope = "REGENCY",
                holidayProvinceCode = "31",
                holidayRegencyCode = "3171",
                userProvinceCode = "31",
                userRegencyCode = "3174"
            )
        )
        // Matching regency holiday applies
        assertTrue(
            MagangHubApiClient.isHolidayApplicableToUser(
                scope = "REGENCY",
                holidayProvinceCode = "31",
                holidayRegencyCode = "3174",
                userProvinceCode = "31",
                userRegencyCode = "3174"
            )
        )
    }

    @Test
    fun detectsNewlyApprovedAndRejectedMentorStatuses() {
        val d15 = LocalDate.of(2026, 12, 15)
        val d16 = LocalDate.of(2026, 12, 16)
        val d17 = LocalDate.of(2026, 12, 17)

        val previous = mapOf(
            d15 to AttendanceRecord(d15, "PRESENT", "APPROVED", AttendanceRecordState.PRESENT_APPROVED),
            d16 to AttendanceRecord(d16, "PRESENT", "SUBMITTED", AttendanceRecordState.PRESENT_PENDING),
            d17 to AttendanceRecord(d17, "PRESENT", "SUBMITTED", AttendanceRecordState.PRESENT_PENDING)
        )
        val latest = listOf(
            AttendanceRecord(d15, "PRESENT", "APPROVED", AttendanceRecordState.PRESENT_APPROVED),
            AttendanceRecord(d16, "PRESENT", "APPROVED", AttendanceRecordState.PRESENT_APPROVED),
            AttendanceRecord(d17, "PRESENT", "REJECTED", AttendanceRecordState.REJECTED)
        )

        val (approved, rejected) = MagangHubSyncManager.detectMentorStatusChanges(previous, latest)
        assertEquals(listOf(d16), approved)
        assertEquals(listOf(d17), rejected)
    }

    @Test
    fun checksDailyDraftMinimum100CharReadiness() {
        val shortText = "a".repeat(99)
        val validText = "a".repeat(100)

        val incomplete = DailyDraft(activity = validText, learning = shortText, obstacles = validText)
        assertTrue(incomplete.isActivityReady)
        assertFalse(incomplete.isLearningReady)
        assertFalse(incomplete.isAllReady)

        val complete = DailyDraft(activity = validText, learning = validText, obstacles = validText)
        assertTrue(complete.isAllReady)
    }
}
