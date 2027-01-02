package cn.edu.xyc.campus.study

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 一次按上海日期分组。明细保留所有状态，累计、色阶和连续天数只读有效时长。 */
internal class StudyStats(entries: List<StudyEntry>, today: LocalDate) {
    val byDate = entries.groupBy { it.date }
    val dailyMs = byDate.mapValues { (_, rows) -> rows.sumOf { it.countedMs } }.filterValues { it > 0L }
    val todayMs = dailyMs[today] ?: 0L
    val totalMs = dailyMs.values.sum()
    val week = List(7) { today.plusDays(it + 1L - today.dayOfWeek.value) }
    val weekMs = week.sumOf { dailyMs[it] ?: 0L }
    val streak = generateSequence(if (todayMs > 0) today else today.minusDays(1)) { it.minusDays(1) }
        .takeWhile { it in dailyMs }.count()

    fun month(month: YearMonth) = dailyMs.filterKeys { YearMonth.from(it) == month }
}

internal fun studyDuration(ms: Long): String {
    val minutes = ms.coerceAtLeast(0) / 60_000
    val hours = minutes / 60
    return when {
        hours == 0L -> "$minutes 分钟"
        minutes % 60 == 0L -> "$hours 小时"
        else -> "$hours 小时 ${minutes % 60} 分"
    }
}

private val timeFormat = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT).withZone(studyZone)
internal fun studyTime(ms: Long): String = timeFormat.format(Instant.ofEpochMilli(ms))

internal fun studyClock(ms: Long): String {
    val seconds = ms.coerceAtLeast(0) / 1_000
    return String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
}
