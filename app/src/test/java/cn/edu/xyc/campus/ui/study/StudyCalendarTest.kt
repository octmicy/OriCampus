package cn.edu.xyc.campus.ui.study

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class StudyCalendarTest {
    private val today = LocalDate.of(2027, 1, 3)
    private val selected = LocalDate.of(2026, 12, 17)

    @Test fun reopeningTheSameCalendarKeepsTheLastSelection() {
        assertEquals(selected, calendarDestination(today, selected, YearMonth.of(2026, 12)))
        assertEquals(selected, calendarDestination(today, selected, null))
        assertEquals(today, calendarDestination(today, null, null))
    }

    @Test fun switchingTheHistoryMonthDoesNotRestoreAnUnrelatedDateOrSelectTheFuture() {
        assertEquals(today, calendarDestination(today, selected, YearMonth.of(2027, 1)))
        assertEquals(LocalDate.of(2026, 11, 1), calendarDestination(today, selected, YearMonth.of(2026, 11)))
        assertEquals(today, calendarDestination(today, today.plusDays(1), null))
    }

    @Test fun smallScreenWeekMenuIncludesBothSidesOfNewYearAndRespectsMonthGridBounds() {
        val monday = LocalDate.of(2026, 12, 28)
        assertEquals(listOf(28, 29, 30, 31, 1, 2, 3), weekDates(monday, today).map { it.dayOfMonth })
        assertEquals(listOf(1, 2, 3), weekDates(today.withDayOfMonth(1), today).map { it.dayOfMonth })
    }
}
