package id.maganghub.reminder.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.maganghub.reminder.data.AttendanceRecord
import id.maganghub.reminder.data.AttendanceRecordState
import id.maganghub.reminder.data.DailyLogEntry
import id.maganghub.reminder.data.HolidayRecord
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

data class InternshipPeriod(
    val number: Int,
    val startDate: LocalDate,
    val endDate: LocalDate
)

enum class CalendarDayKind {
    APPROVED,
    PENDING,
    LEAVE,
    REJECTED,
    TODAY_UNFILLED,
    MISSED,
    HOLIDAY,
    OFF_DAY,
    UPCOMING
}

object InternshipPeriodCalculator {

    fun buildPeriods(
        startDate: LocalDate?,
        endDate: LocalDate?,
        today: LocalDate
    ): List<InternshipPeriod> {
        if (startDate == null || endDate == null || endDate.isBefore(startDate)) {
            val prevMonth = YearMonth.from(today).minusMonths(1)
            val currMonth = YearMonth.from(today)
            val nextMonth = YearMonth.from(today).plusMonths(1)
            return listOf(
                InternshipPeriod(1, prevMonth.atDay(1), prevMonth.atEndOfMonth()),
                InternshipPeriod(2, currMonth.atDay(1), currMonth.atEndOfMonth()),
                InternshipPeriod(3, nextMonth.atDay(1), nextMonth.atEndOfMonth())
            )
        }

        val periods = mutableListOf<InternshipPeriod>()
        var index = 0
        while (index < 24) {
            val pStart = startDate.plusMonths(index.toLong())
            if (pStart.isAfter(endDate)) break
            val theoreticalEnd = startDate.plusMonths((index + 1).toLong()).minusDays(1)
            val pEnd = if (theoreticalEnd.isAfter(endDate)) endDate else theoreticalEnd
            periods.add(
                InternshipPeriod(
                    number = index + 1,
                    startDate = pStart,
                    endDate = pEnd
                )
            )
            index++
        }
        return periods
    }

    fun findInitialPeriodIndex(periods: List<InternshipPeriod>, today: LocalDate): Int {
        val exact = periods.indexOfFirst { !today.isBefore(it.startDate) && !today.isAfter(it.endDate) }
        if (exact >= 0) return exact
        return if (today.isBefore(periods.first().startDate)) 0 else periods.lastIndex
    }

    fun buildCalendarWeeks(startDate: LocalDate, endDate: LocalDate): List<List<LocalDate?>> {
        val cells = mutableListOf<LocalDate?>()
        // DayOfWeek.MONDAY.value == 1 -> 0 leading empty cells
        val leadingEmpty = startDate.dayOfWeek.value - 1
        repeat(leadingEmpty) { cells.add(null) }

        var cursor = startDate
        while (!cursor.isAfter(endDate)) {
            cells.add(cursor)
            cursor = cursor.plusDays(1)
        }

        val remainder = cells.size % 7
        if (remainder != 0) {
            repeat(7 - remainder) { cells.add(null) }
        }
        return cells.chunked(7)
    }
}

private val ColorApproved = Color(0xFF22C55E)
private val ColorPending = Color(0xFF38BDF8)
private val ColorLeave = Color(0xFFA78BFA)
private val ColorRejected = Color(0xFFF97316)
private val ColorMissed = Color(0xFFEF4444)
private val ColorHoliday = Color(0xFF14B8A6)
private val ColorOffDay = Color(0xFF64748B)

@Composable
fun AttendanceCalendarCard(
    today: LocalDate,
    activeDays: Set<DayOfWeek>,
    attendedDates: Set<LocalDate>,
    attendanceRecords: Map<LocalDate, AttendanceRecord>,
    holidays: Map<LocalDate, HolidayRecord>,
    dailyLogs: Map<LocalDate, DailyLogEntry>,
    internshipStartDate: LocalDate?,
    internshipEndDate: LocalDate?,
    onOpenMagangHubPortal: () -> Unit
) {
    val hasInternshipRange = internshipStartDate != null && internshipEndDate != null
    val periods = remember(internshipStartDate, internshipEndDate, today) {
        InternshipPeriodCalculator.buildPeriods(internshipStartDate, internshipEndDate, today)
    }
    val initialIndex = remember(periods, today) {
        InternshipPeriodCalculator.findInitialPeriodIndex(periods, today)
    }

    var isExpanded by remember { mutableStateOf(false) }
    var selectedPeriodIndex by remember(initialIndex) { mutableIntStateOf(initialIndex) }
    var selectedDate by remember(today) { mutableStateOf(today) }

    val safePeriodIndex = selectedPeriodIndex.coerceIn(0, periods.lastIndex)
    val currentPeriod = periods[safePeriodIndex]

    val last7Days = remember(today) {
        (6L downTo 0L).map { today.minusDays(it) }
    }
    val recentAttendedCount = last7Days.count { date ->
        val kind = classifyCalendarDay(date, today, activeDays, attendedDates, attendanceRecords, holidays)
        kind == CalendarDayKind.APPROVED || kind == CalendarDayKind.PENDING || kind == CalendarDayKind.LEAVE
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Clickable header to expand/collapse calendar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { isExpanded = !isExpanded }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isExpanded) "Kalender Kehadiran" else "Riwayat 7 Hari Terakhir",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isExpanded) {
                            if (hasInternshipRange) {
                                "Periode ${currentPeriod.number} · ${formatShortRange(currentPeriod.startDate, currentPeriod.endDate)}"
                            } else {
                                formatMonthHeader(currentPeriod.startDate)
                            }
                        } else {
                            "$recentAttendedCount hari tercatat · Tap untuk perluas kalender"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isExpanded) "Ringkas" else "Perluas",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Icon(
                            imageVector = if (isExpanded) {
                                Icons.Rounded.KeyboardArrowUp
                            } else {
                                Icons.Rounded.KeyboardArrowDown
                            },
                            contentDescription = if (isExpanded) "Ringkas kalender" else "Perluas kalender",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Compact 7-day strip when collapsed
            AnimatedVisibility(
                visible = !isExpanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column {
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        last7Days.forEach { date ->
                            val kind = classifyCalendarDay(
                                date = date,
                                today = today,
                                activeDays = activeDays,
                                attendedDates = attendedDates,
                                attendanceRecords = attendanceRecords,
                                holidays = holidays
                            )
                            CompactDayPill(
                                date = date,
                                isToday = date == today,
                                kind = kind,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    selectedDate = date
                                    val matchingPeriod = periods.indexOfFirst {
                                        !date.isBefore(it.startDate) && !date.isAfter(it.endDate)
                                    }
                                    if (matchingPeriod >= 0) selectedPeriodIndex = matchingPeriod
                                    isExpanded = true
                                }
                            )
                        }
                    }
                }
            }

            // Expanded full period calendar
            AnimatedVisibility(
                visible = isExpanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                val weeks = remember(currentPeriod) {
                    InternshipPeriodCalculator.buildCalendarWeeks(
                        currentPeriod.startDate,
                        currentPeriod.endDate
                    )
                }

                // Period summary counts
                var approvedCount = 0
                var pendingCount = 0
                var missedCount = 0
                var cursor = currentPeriod.startDate
                while (!cursor.isAfter(currentPeriod.endDate)) {
                    when (
                        classifyCalendarDay(
                            date = cursor,
                            today = today,
                            activeDays = activeDays,
                            attendedDates = attendedDates,
                            attendanceRecords = attendanceRecords,
                            holidays = holidays
                        )
                    ) {
                        CalendarDayKind.APPROVED -> approvedCount++
                        CalendarDayKind.PENDING -> pendingCount++
                        CalendarDayKind.MISSED -> missedCount++
                        else -> Unit
                    }
                    cursor = cursor.plusDays(1)
                }

                Column {
                    Spacer(modifier = Modifier.height(14.dp))

                    // Period navigation bar
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    if (safePeriodIndex > 0) selectedPeriodIndex = safePeriodIndex - 1
                                },
                                enabled = safePeriodIndex > 0
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ChevronLeft,
                                    contentDescription = "Periode sebelumnya"
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = if (hasInternshipRange) {
                                        "Periode ${currentPeriod.number}"
                                    } else {
                                        formatMonthHeader(currentPeriod.startDate)
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = formatShortRange(currentPeriod.startDate, currentPeriod.endDate),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            IconButton(
                                onClick = {
                                    if (safePeriodIndex < periods.lastIndex) {
                                        selectedPeriodIndex = safePeriodIndex + 1
                                    }
                                },
                                enabled = safePeriodIndex < periods.lastIndex
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = "Periode berikutnya"
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Quick period summary chips
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SummaryStatChip(
                            label = "$approvedCount Disetujui",
                            color = ColorApproved,
                            modifier = Modifier.weight(1f)
                        )
                        SummaryStatChip(
                            label = "$pendingCount Menunggu",
                            color = ColorPending,
                            modifier = Modifier.weight(1f)
                        )
                        SummaryStatChip(
                            label = "$missedCount Terlewat",
                            color = ColorMissed,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Weekday headers
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min").forEachIndexed { idx, dayName ->
                            Text(
                                text = dayName,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (idx >= 5) {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Calendar weeks grid
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        weeks.forEach { week ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                week.forEach { date ->
                                    if (date == null) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    } else {
                                        val kind = classifyCalendarDay(
                                            date = date,
                                            today = today,
                                            activeDays = activeDays,
                                            attendedDates = attendedDates,
                                            attendanceRecords = attendanceRecords,
                                            holidays = holidays
                                        )
                                        CalendarDayCell(
                                            date = date,
                                            isToday = date == today,
                                            isSelected = date == selectedDate,
                                            kind = kind,
                                            modifier = Modifier.weight(1f),
                                            onClick = { selectedDate = date }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Selected date detail card
                    val selectedKind = classifyCalendarDay(
                        date = selectedDate,
                        today = today,
                        activeDays = activeDays,
                        attendedDates = attendedDates,
                        attendanceRecords = attendanceRecords,
                        holidays = holidays
                    )
                    SelectedDateInfoPanel(
                        date = selectedDate,
                        isToday = selectedDate == today,
                        kind = selectedKind,
                        record = attendanceRecords[selectedDate],
                        holiday = holidays[selectedDate],
                        dailyLog = dailyLogs[selectedDate],
                        onOpenMagangHubPortal = onOpenMagangHubPortal
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))
                    Spacer(modifier = Modifier.height(10.dp))

                    // Distinct icon legend (2 neat rows)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            LegendItem(Icons.Rounded.CheckCircle, ColorApproved, "Disetujui")
                            LegendItem(Icons.Rounded.HourglassTop, ColorPending, "Menunggu")
                            LegendItem(Icons.Rounded.EventNote, ColorLeave, "Izin")
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            LegendItem(Icons.Rounded.Cancel, ColorMissed, "Belum/Absen")
                            LegendItem(Icons.Rounded.ErrorOutline, ColorRejected, "Revisi/Tolak")
                            LegendItem(Icons.Rounded.EventBusy, ColorHoliday, "Tgl Merah")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactDayPill(
    date: LocalDate,
    isToday: Boolean,
    kind: CalendarDayKind,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val accent = kindAccentColor(kind)
    val bgColor = when (kind) {
        CalendarDayKind.APPROVED -> ColorApproved.copy(alpha = 0.22f)
        CalendarDayKind.PENDING -> ColorPending.copy(alpha = 0.22f)
        CalendarDayKind.LEAVE -> ColorLeave.copy(alpha = 0.22f)
        CalendarDayKind.REJECTED -> ColorRejected.copy(alpha = 0.22f)
        CalendarDayKind.TODAY_UNFILLED -> ColorMissed.copy(alpha = 0.22f)
        CalendarDayKind.MISSED -> ColorMissed.copy(alpha = 0.12f)
        CalendarDayKind.HOLIDAY -> ColorHoliday.copy(alpha = 0.20f)
        CalendarDayKind.OFF_DAY -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        CalendarDayKind.UPCOMING -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = shortDayName(date.dayOfWeek),
            style = MaterialTheme.typography.labelSmall,
            color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal
        )
        Spacer(modifier = Modifier.height(5.dp))
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(bgColor)
                .then(
                    if (isToday) {
                        Modifier.border(1.5.dp, accent, RoundedCornerShape(12.dp))
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = date.dayOfMonth.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (kind == CalendarDayKind.OFF_DAY) {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                DayStatusMiniIcon(kind = kind, sizeDp = 12)
            }
        }
    }
}

@Composable
private fun CalendarDayCell(
    date: LocalDate,
    isToday: Boolean,
    isSelected: Boolean,
    kind: CalendarDayKind,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val accent = kindAccentColor(kind)
    val cellBg = when (kind) {
        CalendarDayKind.APPROVED -> ColorApproved.copy(alpha = 0.14f)
        CalendarDayKind.PENDING -> ColorPending.copy(alpha = 0.15f)
        CalendarDayKind.LEAVE -> ColorLeave.copy(alpha = 0.15f)
        CalendarDayKind.REJECTED -> ColorRejected.copy(alpha = 0.16f)
        CalendarDayKind.TODAY_UNFILLED -> ColorMissed.copy(alpha = 0.18f)
        CalendarDayKind.MISSED -> ColorMissed.copy(alpha = 0.08f)
        CalendarDayKind.HOLIDAY -> ColorHoliday.copy(alpha = 0.15f)
        CalendarDayKind.OFF_DAY -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
        CalendarDayKind.UPCOMING -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    }

    val borderStroke = when {
        isSelected -> BorderStroke(1.8.dp, MaterialTheme.colorScheme.primary)
        isToday -> BorderStroke(1.4.dp, accent)
        else -> null
    }

    Surface(
        shape = RoundedCornerShape(11.dp),
        color = cellBg,
        border = borderStroke,
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(11.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = date.dayOfMonth.toString(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isToday || isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                color = when {
                    isToday -> accent
                    kind == CalendarDayKind.OFF_DAY || kind == CalendarDayKind.UPCOMING ->
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                    else -> MaterialTheme.colorScheme.onSurface
                }
            )
            Spacer(modifier = Modifier.height(2.dp))
            DayStatusMiniIcon(kind = kind, sizeDp = 13)
        }
    }
}

@Composable
private fun DayStatusMiniIcon(kind: CalendarDayKind, sizeDp: Int) {
    when (kind) {
        CalendarDayKind.APPROVED -> Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = "Disetujui",
            tint = ColorApproved,
            modifier = Modifier.size(sizeDp.dp)
        )
        CalendarDayKind.PENDING -> Icon(
            imageVector = Icons.Rounded.HourglassTop,
            contentDescription = "Menunggu persetujuan",
            tint = ColorPending,
            modifier = Modifier.size(sizeDp.dp)
        )
        CalendarDayKind.LEAVE -> Icon(
            imageVector = Icons.Rounded.EventNote,
            contentDescription = "Izin",
            tint = ColorLeave,
            modifier = Modifier.size(sizeDp.dp)
        )
        CalendarDayKind.REJECTED -> Icon(
            imageVector = Icons.Rounded.ErrorOutline,
            contentDescription = "Perlu tindakan",
            tint = ColorRejected,
            modifier = Modifier.size(sizeDp.dp)
        )
        CalendarDayKind.TODAY_UNFILLED -> Icon(
            imageVector = Icons.Rounded.RadioButtonChecked,
            contentDescription = "Hari ini belum diisi",
            tint = ColorMissed,
            modifier = Modifier.size(sizeDp.dp)
        )
        CalendarDayKind.MISSED -> Icon(
            imageVector = Icons.Rounded.Cancel,
            contentDescription = "Belum diisi",
            tint = ColorMissed.copy(alpha = 0.85f),
            modifier = Modifier.size(sizeDp.dp)
        )
        CalendarDayKind.HOLIDAY -> Icon(
            imageVector = Icons.Rounded.EventBusy,
            contentDescription = "Tanggal merah",
            tint = ColorHoliday,
            modifier = Modifier.size(sizeDp.dp)
        )
        CalendarDayKind.OFF_DAY -> Box(
            modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(ColorOffDay.copy(alpha = 0.65f))
        )
        CalendarDayKind.UPCOMING -> Box(
            modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), CircleShape)
        )
    }
}

@Composable
private fun SelectedDateInfoPanel(
    date: LocalDate,
    isToday: Boolean,
    kind: CalendarDayKind,
    record: AttendanceRecord?,
    holiday: HolidayRecord?,
    dailyLog: DailyLogEntry?,
    onOpenMagangHubPortal: () -> Unit
) {
    val accent = kindAccentColor(kind)
    val (statusTitle, statusDesc) = when (kind) {
        CalendarDayKind.APPROVED ->
            "Hadir · Disetujui" to "Laporan kehadiran tanggal ini sudah disetujui mentor."
        CalendarDayKind.PENDING ->
            "Hadir · Menunggu Persetujuan" to "Laporan sudah dikirim ke MagangHub, menunggu review mentor."
        CalendarDayKind.LEAVE -> {
            val suffix = if (record?.state == AttendanceRecordState.LEAVE_APPROVED) "Disetujui" else "Menunggu"
            "Izin / Keterangan · $suffix" to "Kehadiran tercatat dengan keterangan izin."
        }
        CalendarDayKind.REJECTED ->
            "Perlu Tindakan / Ditolak" to "Laporan kehadiran perlu ditinjau atau diperbaiki di MagangHub."
        CalendarDayKind.TODAY_UNFILLED ->
            "Hari Ini · Belum Absen" to "Segera isi laporan harian MagangHub sebelum pukul 23:59 WIB."
        CalendarDayKind.MISSED ->
            "Tidak Hadir / Belum Diisi" to "Tidak ditemukan catatan kehadiran untuk hari kerja ini."
        CalendarDayKind.HOLIDAY -> {
            val scopeText = when (holiday?.scope?.uppercase()) {
                "PROVINCE" -> "Libur Provinsi"
                "REGENCY" -> "Libur Kab/Kota"
                else -> "Libur Nasional"
            }
            val desc = buildString {
                append(holiday?.name ?: "Hari libur nasional · tidak wajib absen.")
                if (!holiday?.justification.isNullOrBlank()) {
                    append("\n")
                    append(holiday!!.justification)
                }
            }
            "Tanggal Merah · $scopeText" to desc
        }
        CalendarDayKind.OFF_DAY ->
            "Hari Libur Posisi" to "Jadwal libur rutin (${shortDayName(date.dayOfWeek)}) · tidak ada absen."
        CalendarDayKind.UPCOMING ->
            "Hari Kerja Mendatang" to "Jadwal absen aktif di hari kerja ini."
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.11f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.30f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DayStatusMiniIcon(kind = kind, sizeDp = 18)
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = formatFullIndonesianDate(date) + if (isToday) " (Hari Ini)" else "",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = statusTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = statusDesc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (dailyLog != null && (
                dailyLog.activityLog.isNotBlank() ||
                    dailyLog.lessonLearned.isNotBlank() ||
                    dailyLog.obstacles.isNotBlank()
                )
            ) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = accent.copy(alpha = 0.22f))
                Spacer(modifier = Modifier.height(10.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (dailyLog.activityLog.isNotBlank()) {
                        DailyLogDetailBlock("Uraian Aktivitas", dailyLog.activityLog)
                    }
                    if (dailyLog.lessonLearned.isNotBlank()) {
                        DailyLogDetailBlock("Pembelajaran yang Diperoleh", dailyLog.lessonLearned)
                    }
                    if (dailyLog.obstacles.isNotBlank()) {
                        DailyLogDetailBlock("Kendala yang Dialami", dailyLog.obstacles)
                    }
                }
            }

            if (kind == CalendarDayKind.TODAY_UNFILLED || kind == CalendarDayKind.REJECTED) {
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onOpenMagangHubPortal,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accent)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (kind == CalendarDayKind.REJECTED) "Buka di MagangHub" else "Isi Absen Sekarang",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun DailyLogDetailBlock(
    title: String,
    body: String
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = body.trim(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun SummaryStatChip(
    label: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = color.copy(alpha = 0.12f),
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = color,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun LegendItem(
    icon: ImageVector,
    tint: Color,
    label: String
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(14.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

fun classifyCalendarDay(
    date: LocalDate,
    today: LocalDate,
    activeDays: Set<DayOfWeek>,
    attendedDates: Set<LocalDate>,
    attendanceRecords: Map<LocalDate, AttendanceRecord>,
    holidays: Map<LocalDate, HolidayRecord>
): CalendarDayKind {
    val record = attendanceRecords[date]
    if (record != null) {
        return when (record.state) {
            AttendanceRecordState.PRESENT_APPROVED -> CalendarDayKind.APPROVED
            AttendanceRecordState.PRESENT_PENDING -> CalendarDayKind.PENDING
            AttendanceRecordState.LEAVE_APPROVED,
            AttendanceRecordState.LEAVE_PENDING -> CalendarDayKind.LEAVE
            AttendanceRecordState.REJECTED -> CalendarDayKind.REJECTED
            AttendanceRecordState.ABSENT -> CalendarDayKind.MISSED
        }
    }

    if (date in attendedDates) {
        return CalendarDayKind.PENDING
    }
    if (date in holidays) {
        return CalendarDayKind.HOLIDAY
    }
    if (date.dayOfWeek !in activeDays) {
        return CalendarDayKind.OFF_DAY
    }
    return when {
        date == today -> CalendarDayKind.TODAY_UNFILLED
        date.isBefore(today) -> CalendarDayKind.MISSED
        else -> CalendarDayKind.UPCOMING
    }
}

private fun kindAccentColor(kind: CalendarDayKind): Color = when (kind) {
    CalendarDayKind.APPROVED -> ColorApproved
    CalendarDayKind.PENDING -> ColorPending
    CalendarDayKind.LEAVE -> ColorLeave
    CalendarDayKind.REJECTED -> ColorRejected
    CalendarDayKind.TODAY_UNFILLED,
    CalendarDayKind.MISSED -> ColorMissed
    CalendarDayKind.HOLIDAY -> ColorHoliday
    CalendarDayKind.OFF_DAY,
    CalendarDayKind.UPCOMING -> ColorOffDay
}

private fun shortDayName(day: DayOfWeek): String = when (day) {
    DayOfWeek.MONDAY -> "Sen"
    DayOfWeek.TUESDAY -> "Sel"
    DayOfWeek.WEDNESDAY -> "Rab"
    DayOfWeek.THURSDAY -> "Kam"
    DayOfWeek.FRIDAY -> "Jum"
    DayOfWeek.SATURDAY -> "Sab"
    DayOfWeek.SUNDAY -> "Min"
}

private fun formatShortRange(start: LocalDate, end: LocalDate): String {
    val locale = Locale.forLanguageTag("id-ID")
    val fmt = DateTimeFormatter.ofPattern("d MMM yyyy", locale)
    return "${start.format(fmt)} – ${end.format(fmt)}"
}

private fun formatMonthHeader(date: LocalDate): String {
    val locale = Locale.forLanguageTag("id-ID")
    val fmt = DateTimeFormatter.ofPattern("MMMM yyyy", locale)
    return date.format(fmt).replaceFirstChar {
        if (it.isLowerCase()) it.titlecase(locale) else it.toString()
    }
}

private fun formatFullIndonesianDate(date: LocalDate): String {
    val locale = Locale.forLanguageTag("id-ID")
    val fmt = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", locale)
    return date.format(fmt).replaceFirstChar {
        if (it.isLowerCase()) it.titlecase(locale) else it.toString()
    }
}
