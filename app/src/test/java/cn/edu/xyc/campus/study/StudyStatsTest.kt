package cn.edu.xyc.campus.study

import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Test

class StudyStatsTest {
    private val friday = LocalDate.of(2026, 12, 18)

    private fun start(date: LocalDate, hour: Int = 8): Long =
        date.atTime(hour, 0).atZone(studyZone).toInstant().toEpochMilli()

    private fun pair(date: LocalDate, minutes: Int, hour: Int = 8, seconds: Int = 0): StudyEntry {
        val time = start(date, hour)
        return StudyEntry(time).finish(time + minutes * 60_000L + seconds * 1000L)
    }

    @Test fun sampleWeekCountsFinishedSegmentsOnly() {
        val entries = listOf(
            pair(friday.minusDays(5), 60),
            pair(friday.minusDays(4), 150),
            pair(friday.minusDays(3), 240),
            pair(friday.minusDays(2), 105),
            pair(friday.minusDays(1), 225),
            pair(friday, 180), pair(friday, 6, 12), StudyEntry(start(friday, 14)),
        )
        val totals = StudyStats(entries, friday)
        assertEquals(900L * 60000, totals.weekMs)
        assertEquals(180L * 60000, totals.todayMs)
        assertEquals(960L * 60000, totals.totalMs)
        assertEquals(6, totals.streak)
        assertEquals(6, totals.dailyMs.size)
        assertEquals(3, totals.byDate.getValue(friday).size)
        val finished = entries.dropLast(1) + pair(friday, 150, 14)
        assertEquals("17 小时 30 分", studyDuration(StudyStats(finished, friday).weekMs))
    }

    @Test fun newYearWeekStartsOnMondayButMonthsDoNotOverlap() {
        val monday = LocalDate.of(2026, 12, 28)
        val january = LocalDate.of(2027, 1, 1)
        val entries = listOf(pair(monday.minusDays(1), 90), pair(monday, 30),
            pair(january.minusDays(1), 60), pair(january, 120))
        val totals = StudyStats(entries, january)
        assertEquals(monday, totals.week.first())
        assertEquals(january.plusDays(2), totals.week.last())
        assertEquals(210L * 60_000, totals.weekMs)
        assertEquals(120L * 60_000, totals.month(YearMonth.from(january)).values.sum())
        assertEquals(2, totals.streak)
        assertEquals(0L, StudyStats(entries, january.plusDays(3)).weekMs)
    }

    @Test fun streakMayStartYesterdayButNeverEarlier() {
        val entries = listOf(pair(friday.minusDays(2), 30), pair(friday.minusDays(1), 20),
            StudyEntry(start(friday), kind = StudyKind.UNPAIRED))
        val totals = StudyStats(entries, friday)
        assertEquals(2, totals.streak)
        assertEquals(0L, totals.todayMs)
        assertEquals(0, StudyStats(entries, friday.plusDays(1)).streak)
    }

    @Test fun zeroAndInvalidDurationsDoNotCreateStudyDays() {
        val entries = listOf(pair(friday, 0), pair(friday, 721, 9),
            StudyEntry(start(friday, 22), kind = StudyKind.CLOCK_ERROR))
        for (records in listOf(emptyList(), entries)) {
            val totals = StudyStats(records, friday)
            assertEquals(0L, totals.totalMs)
            assertEquals(0, totals.dailyMs.size)
            assertEquals(0, totals.streak)
            assertEquals("0 分钟", studyDuration(totals.weekMs))
        }
    }

    @Test fun truncateOnlyAfterAddingDurationsAndUseShanghaiTime() {
        val entries = listOf(pair(friday, 15, seconds = 30), pair(friday, 15, 9, 30))
        assertEquals("31 分钟", studyDuration(StudyStats(entries, friday).todayMs))
        assertEquals("3 小时", studyDuration(10_859_999L))
        assertEquals("01:23:46", studyClock(5026000L))
        assertEquals("00:00:00", studyClock(-1L))
        assertEquals("08:00", studyTime(0L))
    }
}
