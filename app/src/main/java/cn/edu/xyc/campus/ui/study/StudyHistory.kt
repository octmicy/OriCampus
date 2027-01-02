package cn.edu.xyc.campus.ui.study

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.xyc.campus.study.StudyEntry
import cn.edu.xyc.campus.study.StudyKind
import cn.edu.xyc.campus.study.StudyState
import cn.edu.xyc.campus.study.StudyStats
import cn.edu.xyc.campus.study.studyDuration
import cn.edu.xyc.campus.ui.anim.Motion
import cn.edu.xyc.campus.ui.theme.OrbitPalette
import cn.edu.xyc.campus.ui.theme.OrbitTokens
import cn.edu.xyc.campus.ui.theme.rememberOrbitPalette
import java.time.LocalDate
import java.time.YearMonth

private val YearMonth.label: String get() = "$year 年 $monthValue 月"

/** 月历入口恢复上次选日；历史指定了别的月份时才跳到该月。 */
internal fun calendarDestination(today: LocalDate, previous: LocalDate?, month: YearMonth?): LocalDate = when {
    previous != null && (month == null || YearMonth.from(previous) == month) -> previous.coerceAtMost(today)
    month == null || month >= YearMonth.from(today) -> today
    else -> month.atDay(1)
}

internal fun weekDates(first: LocalDate, last: LocalDate): List<LocalDate> =
    (0L..6L).map { first.plusDays(it) }.takeWhile { it <= last }

@Composable
internal fun StudyCalendar(
    state: StudyState,
    today: LocalDate,
    selection: LocalDate,
    onSelect: (LocalDate) -> Unit,
    onEntry: (StudyEntry) -> Unit,
) {
    val palette = rememberOrbitPalette()
    val totals = remember(state.entries, today) { StudyStats(state.entries, today) }
    val selected = selection.coerceAtMost(today)
    val month = YearMonth.from(selected)
    val days = remember(totals, month) { totals.month(month) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(OrbitTokens.padScreen),
        verticalArrangement = Arrangement.spacedBy(OrbitTokens.gapCard)) {
        StudyCard(palette, horizontal = 10.dp, vertical = 10.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onSelect(selected.minusMonths(1)) }) {
                    Icon(Icons.Rounded.ChevronLeft, "上个月", tint = palette.studyAccent)
                }
                Text(month.label, Modifier.weight(1f), fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    color = palette.textPrimary, textAlign = TextAlign.Center)
                val hasNext = month < YearMonth.from(today)
                IconButton(enabled = hasNext, onClick = { onSelect(selected.plusMonths(1).coerceAtMost(today)) }) {
                    Icon(Icons.Rounded.ChevronRight, "下个月", tint = if (hasNext) palette.studyAccent else palette.studySecondary.copy(alpha = .55f))
                }
            }
            Text("已计入 ${studyDuration(days.values.sum())}   ·   学习 ${days.size} 天",
                Modifier.fillMaxWidth().padding(bottom = 14.dp), color = palette.studySecondary, fontSize = 13.sp, textAlign = TextAlign.Center)
            HorizontalDivider(Modifier.padding(horizontal = 8.dp), color = palette.cardBorder)
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val column = maxWidth / 7
                // 留出描边和两位数字；单格不足 48dp 时整周是一个热区，日期在周菜单里选。
                val weekPicker = column < 48.dp || with(LocalDensity.current) { 20.sp.toDp() + 8.dp > column }
                val labelSize = with(LocalDensity.current) {
                    minOf(13.sp.toDp(), (column - 6.dp).coerceAtLeast(12.dp) / 1.5f).toSp()
                }
                Column {
                    Column(Modifier.studySlide(month)) {
                        MonthGrid(palette, month, days, today, selected, weekPicker, labelSize, onSelect)
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 8.dp, vertical = 12.dp), color = palette.cardBorder)
                    HeatLegend(palette, weekPicker)
                }
            }
        }
        StudyDayCard(palette, "${selected.shortDate}  周${selected.weekday}", days[selected] ?: 0L,
            totals.byDate[selected].orEmpty(), onEntry)
    }
}

private fun OrbitPalette.heatColors(): List<Color> {
    val base = card.compositeOver(bgTop)
    val strong = lerp(studyAccent, if (isDark) Color.White else Color.Black, .17f)
    return listOf(lerp(base, textSecondary, .09f), lerp(base, accentStart, .21f),
        lerp(base, accentStart, .55f), lerp(accentStart, strong, .28f), strong)
}

private fun heatLevel(ms: Long): Int = when {
    ms == 0L -> 0
    ms < 3_600_000L -> 1
    ms < 10_800_000L -> 2
    ms < 18_000_000L -> 3
    else -> 4
}

@Composable
private fun MonthGrid(
    palette: OrbitPalette,
    month: YearMonth,
    days: Map<LocalDate, Long>,
    today: LocalDate,
    selected: LocalDate,
    weekPicker: Boolean,
    labelSize: TextUnit,
    onSelect: (LocalDate) -> Unit,
) {
    val offset = month.atDay(1).dayOfWeek.value - 1
    val colors = palette.heatColors()
    val cell = with(LocalDensity.current) { maxOf(36.dp, labelSize.toDp() * 1.5f + 4.dp) }
    val shape = RoundedCornerShape(11.dp)
    var openWeek by remember(month) { mutableIntStateOf(-1) }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp)) {
        for (label in "一二三四五六日") {
            Text(label.toString(), Modifier.weight(1f), color = palette.studySecondary, fontSize = labelSize, textAlign = TextAlign.Center)
        }
    }
    Column(Modifier.selectableGroup()) {
        for (week in 0 until (month.lengthOfMonth() + offset + 6) / 7) {
            val monday = week * 7 - offset + 1
            val first = month.atDay(monday.coerceAtLeast(1))
            val last = month.atDay((monday + 6).coerceAtMost(month.lengthOfMonth()))
            val weekAction = if (!weekPicker) Modifier else Modifier
                .clickable(enabled = first <= today, role = Role.Button, onClickLabel = "选择这周的日期") { openWeek = week }
                .clearAndSetSemantics {
                    val current = if (selected in first..last) "，已选 ${selected.shortDate}" else ""
                    contentDescription = "${first.shortDate} 至 ${last.dayOfMonth} 日$current"
                }
            Box {
                Row(Modifier.fillMaxWidth().then(weekAction)) {
                    for (column in 0..6) {
                        val day = monday + column
                        if (day !in 1..month.lengthOfMonth()) {
                            Spacer(Modifier.weight(1f))
                            continue
                        }
                        val date = month.atDay(day)
                        val available = date <= today
                        val picked = date == selected
                        val ms = days[date] ?: 0L
                        val color = colors[heatLevel(ms)]
                        val foreground = when {
                            !available -> palette.studySecondary.copy(alpha = .65f)
                            ms == 0L -> palette.textPrimary
                            color.luminance() > .18f -> Color.Black
                            else -> Color.White
                        }
                        val dayAction = if (weekPicker) Modifier else Modifier
                            .selectable(picked, enabled = available, role = Role.RadioButton) { onSelect(date) }
                            .clearAndSetSemantics {
                                val status = if (available) "已计入 ${studyDuration(ms)}" else "未到"
                                contentDescription = "${date.year} 年 ${date.shortDate} 周${date.weekday}，$status"
                            }
                        Box(Modifier.weight(1f).heightIn(min = 48.dp).then(dayAction), contentAlignment = Alignment.Center) {
                            val outline = if (picked) Modifier.border(2.dp, palette.studyAccent, RoundedCornerShape(14.dp)) else Modifier
                            Box(Modifier.size(cell + 6.dp).studySelection(picked).then(outline).padding(3.dp)
                                .background(if (available) color else Color.Transparent, shape), contentAlignment = Alignment.Center) {
                                Text(day.toString(), fontSize = labelSize, lineHeight = labelSize * 1.3f, color = foreground,
                                    maxLines = 1, softWrap = false, fontWeight = if (picked) FontWeight.Bold else FontWeight.Medium)
                            }
                        }
                    }
                }
                if (weekPicker && openWeek == week) {
                    WeekDateMenu(palette, first, last, days, today, selected, onSelect) { openWeek = -1 }
                }
            }
        }
    }
}

@Composable
internal fun WeekDateMenu(
    palette: OrbitPalette,
    first: LocalDate,
    last: LocalDate,
    days: Map<LocalDate, Long>,
    today: LocalDate,
    selected: LocalDate?,
    onSelect: (LocalDate) -> Unit,
    dismiss: () -> Unit,
) {
    DropdownMenu(expanded = true, onDismissRequest = dismiss, containerColor = palette.card.compositeOver(palette.bgTop)) {
        for (date in weekDates(first, last)) {
            val status = if (date > today) "未到" else studyDuration(days[date] ?: 0L)
            val label = if (date == selected) "已选 · " else ""
            val color = when {
                date == selected -> palette.studyAccent
                date > today -> palette.studySecondary
                else -> palette.textPrimary
            }
            DropdownMenuItem(
                modifier = Modifier.heightIn(min = 48.dp),
                enabled = date <= today,
                text = { Text("$label${date.shortDate} 周${date.weekday} · $status", fontSize = 14.sp, color = color) },
                onClick = { dismiss(); onSelect(date) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeatLegend(palette: OrbitPalette, weekPicker: Boolean) {
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(if (weekPicker) "点选一周，再选日期" else "点日期看记录", color = palette.studySecondary, fontSize = 12.sp)
        Row(Modifier.clearAndSetSemantics {
            contentDescription = "色阶从少到多：零、不足 1 小时、1 至不足 3 小时、3 至不足 5 小时、5 小时及以上"
        }, horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("少", color = palette.studySecondary, fontSize = 12.sp)
            palette.heatColors().forEach { Box(Modifier.size(16.dp).background(it, RoundedCornerShape(4.dp))) }
            Text("多", color = palette.studySecondary, fontSize = 12.sp)
        }
    }
}

private enum class RecordFilter(val label: String) {
    ALL("全部"), COUNTED("已计入"), OTHER("未计入");

    fun matches(entry: StudyEntry): Boolean = when (this) {
        ALL -> true
        COUNTED -> entry.kind == StudyKind.COUNTED
        OTHER -> entry.kind != StudyKind.COUNTED
    }
}

@Composable
internal fun StudyHistory(
    state: StudyState,
    today: LocalDate,
    onMonth: (YearMonth) -> Unit,
    onEntry: (StudyEntry) -> Unit,
) {
    val palette = rememberOrbitPalette()
    val totals = remember(state.entries, today) { StudyStats(state.entries, today) }
    val currentMonth = YearMonth.from(today)
    var month by rememberSaveable { mutableStateOf(currentMonth) }
    var filter by rememberSaveable { mutableStateOf(RecordFilter.ALL) }
    val months = remember(totals, month) {
        (totals.byDate.keys.map { YearMonth.from(it) } + currentMonth + month).distinct().sortedDescending()
    }
    val records = remember(totals, month, filter) {
        totals.byDate.filterKeys { YearMonth.from(it) == month }
            .mapValues { (_, entries) -> entries.filter(filter::matches) }.filterValues { it.isNotEmpty() }
    }
    val dates = remember(records) { records.keys.sortedDescending() }
    val scroll = rememberLazyListState()
    val fade = if (Motion.reduce) null else tween<Float>(Motion.FAST, easing = Motion.Ease)
    LazyColumn(Modifier.fillMaxSize(), state = scroll, contentPadding = PaddingValues(OrbitTokens.padScreen),
        verticalArrangement = Arrangement.spacedBy(OrbitTokens.gapCard)) {
        item(key = "filter") {
            HistoryFilter(palette, filter) { filter = it }
            Spacer(Modifier.height(10.dp))
            HistoryMonth(palette, months, month, { month = it }) {
                onMonth(month)
            }
        }
        if (dates.isEmpty()) {
            item(key = "empty") {
                StudyCard(palette, Modifier.animateItem(fade, null, fade), vertical = 28.dp) {
                    StudyIcon(StudyArt.BOOK, Modifier.align(Alignment.CenterHorizontally).size(54.dp))
                    Spacer(Modifier.height(8.dp))
                    val message = if (filter == RecordFilter.ALL) "这个月还没有亮码记录" else "这个月没有「${filter.label}」的记录"
                    Text(message, Modifier.fillMaxWidth(), color = palette.studySecondary, fontSize = 14.sp, textAlign = TextAlign.Center)
                }
            }
        }
        items(dates, key = { it.toEpochDay() }) { date ->
            val label = when (date) {
                today -> "今天"
                today.minusDays(1) -> "昨天"
                else -> "周${date.weekday}"
            }
            Box(Modifier.animateItem(fade, null, fade)) {
                StudyDayCard(palette, "$label  ·  ${date.shortDate}", totals.dailyMs[date] ?: 0L, records.getValue(date), onEntry)
            }
        }
    }
}

@Composable
private fun HistoryFilter(palette: OrbitPalette, filter: RecordFilter, onSelect: (RecordFilter) -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(Modifier.fillMaxWidth().background(palette.ringTrack, shape).padding(3.dp).selectableGroup()) {
        RecordFilter.entries.forEach { option ->
            val active = option == filter
            val target = if (active) palette.card.compositeOver(palette.bgTop) else Color.Transparent
            val fill = if (Motion.reduce) target else animateColorAsState(target, tween(Motion.FAST, easing = Motion.Ease), label = "studyFilter").value
            Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(11.dp)).background(fill)
                .selectable(active, role = Role.Tab) { onSelect(option) }, contentAlignment = Alignment.Center) {
                Text(option.label, fontSize = 14.sp, color = if (active) palette.studyAccent else palette.studySecondary,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun HistoryMonth(
    palette: OrbitPalette,
    months: List<YearMonth>,
    month: YearMonth,
    onSelect: (YearMonth) -> Unit,
    onCalendar: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            Row(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClickLabel = "选择月份") { expanded = true }
                .padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(month.label, Modifier.weight(1f, fill = false), color = palette.textPrimary,
                    fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Icon(Icons.Rounded.ExpandMore, null, Modifier.padding(start = 10.dp).size(20.dp), tint = palette.studySecondary)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false },
                containerColor = palette.card.compositeOver(palette.bgTop)) {
                months.forEach { option ->
                    DropdownMenuItem(text = {
                        Text(option.label, color = if (option == month) palette.studyAccent else palette.textPrimary)
                    }, onClick = { expanded = false; onSelect(option) })
                }
            }
        }
        IconButton(onClick = onCalendar) {
            StudyIcon(StudyArt.CALENDAR, Modifier.size(28.dp), "打开所选月份的月历")
        }
    }
}
