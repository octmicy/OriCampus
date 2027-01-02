package cn.edu.xyc.campus.ui.study

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.xyc.campus.study.StudyStats
import cn.edu.xyc.campus.study.studyDuration
import cn.edu.xyc.campus.ui.theme.OrbitPalette
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StudyWeek(palette: OrbitPalette, totals: StudyStats, today: LocalDate, firstVisit: Boolean, onDay: (LocalDate?) -> Unit) {
    var asList by rememberSaveable { mutableStateOf(false) }
    var grow by remember { mutableStateOf(firstVisit && !asList) }
    val first = totals.week.first()
    val last = totals.week.last()
    val range = if (first.month == last.month) "${first.shortDate} 至 ${last.dayOfMonth} 日" else "${first.shortDate} 至 ${last.shortDate}"
    StudyCard(palette, Modifier.studyEnter(firstVisit, 1), vertical = 8.dp) {
        StudySection("本周学习", StudyArt.WEEK, palette) {
            IconButton(onClick = { grow = false; asList = !asList }) {
                if (asList) StudyIcon(StudyArt.WEEK, Modifier.size(26.dp), "显示本周柱状图")
                else Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, "按列表显示本周每天时长", Modifier.size(20.dp), tint = palette.studyAccent)
            }
            Row(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) { onDay(null) },
                verticalAlignment = Alignment.CenterVertically) {
                StudyIcon(StudyArt.CALENDAR, Modifier.size(24.dp))
                Text(" 月历", color = palette.studyAccent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Icon(Icons.Rounded.ChevronRight, null, Modifier.size(16.dp), tint = palette.studyAccent)
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(studyDuration(totals.weekMs), fontSize = 19.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            Text(range, color = palette.studySecondary, fontSize = 12.sp)
        }
        Spacer(Modifier.height(8.dp))
        if (asList) {
            totals.week.forEach { date ->
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .clickable(enabled = date <= today, role = Role.Button) { onDay(date) },
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("周${date.weekday} · ${date.shortDate}", Modifier.weight(1f), fontSize = 14.sp,
                        color = if (date == today) palette.studyAccent else palette.textPrimary)
                    Text(if (date > today) "未到" else studyDuration(totals.dailyMs[date] ?: 0L),
                        Modifier.weight(.8f, fill = false), color = palette.studySecondary, fontSize = 13.sp)
                }
            }
        } else {
            WeekBars(palette, totals, today, grow, onDay)
        }
    }
}

@Composable
private fun WeekBars(palette: OrbitPalette, totals: StudyStats, today: LocalDate, grow: Boolean, onDay: (LocalDate) -> Unit) {
    val peak = totals.week.maxOf { totals.dailyMs[it] ?: 0L }
    // 向上取偶数整小时，三条刻度线都用整点；空周也有明确的零基线。
    val topHours = ((peak + 7_199_999L) / 7_200_000L * 2).coerceAtLeast(4L)
    val height = 88.dp
    val tickSpace = 10.dp * LocalDensity.current.fontScale
    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        Column(Modifier.height(height + tickSpace * 2).padding(end = 10.dp), verticalArrangement = Arrangement.SpaceBetween) {
            listOf(topHours, topHours / 2, 0L).forEach {
                Text("${it}h", color = palette.studySecondary, fontSize = 11.sp, lineHeight = 20.sp)
            }
        }
        BoxWithConstraints(Modifier.weight(1f)) {
            // 窄屏七柱的热区不能重叠；与月历共用整周选日菜单，跨月也用完整日期。
            val compact = maxWidth / 7 < 48.dp
            var picking by remember(totals.week) { mutableStateOf(false) }
            val chartAction = if (!compact) Modifier else Modifier
                .clickable(role = Role.Button, onClickLabel = "选择本周日期") { picking = true }
                .clearAndSetSemantics { contentDescription = "本周学习柱状图，点按查看每日时长" }
            if (compact && picking) {
                WeekDateMenu(palette, totals.week.first(), totals.week.last(), totals.dailyMs, today, null, onDay) { picking = false }
            }
            Canvas(Modifier.fillMaxWidth().padding(top = tickSpace).height(height)) {
                val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
                for (i in 0..2) {
                    val y = size.height * i / 2
                    drawLine(palette.cardBorder, Offset(0f, y), Offset(size.width, y), 1.dp.toPx(), pathEffect = dash)
                }
            }
            Row(Modifier.fillMaxWidth().then(chartAction)) {
                totals.week.forEach { date ->
                    val ms = totals.dailyMs[date] ?: 0L
                    val fraction by studyFill(ms.toFloat() / (topHours * 3_600_000L), grow)
                    val current = date == today
                    val dayAction = if (compact) Modifier else Modifier
                        .clickable(enabled = date <= today, role = Role.Button, onClickLabel = "查看当天记录") { onDay(date) }
                        .clearAndSetSemantics {
                            val description = if (date > today) "未到" else "已计入 ${studyDuration(ms)}"
                            contentDescription = "${date.shortDate} 周${date.weekday}，$description"
                        }
                    Column(Modifier.weight(1f).then(dayAction).padding(top = tickSpace), horizontalAlignment = Alignment.CenterHorizontally) {
                        Canvas(Modifier.width(18.dp).height(height)) {
                            if (fraction > 0f) {
                                val bar = Size(size.width, size.height * fraction)
                                val origin = Offset(0f, size.height - bar.height)
                                val radius = CornerRadius(6.dp.toPx())
                                if (current) {
                                    drawRoundRect(Brush.verticalGradient(listOf(palette.accentEnd, palette.accentStart),
                                        startY = origin.y, endY = size.height), origin, bar, radius)
                                } else {
                                    drawRoundRect(palette.accentStart.copy(alpha = .46f), origin, bar, radius)
                                }
                            }
                        }
                        Text(date.weekday.toString(), Modifier.padding(top = 8.dp), fontSize = 12.sp, lineHeight = 18.sp,
                            color = if (current) palette.studyAccent else palette.studySecondary,
                            fontWeight = if (current) FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
        }
    }
}
