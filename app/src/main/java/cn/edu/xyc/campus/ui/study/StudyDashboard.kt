package cn.edu.xyc.campus.ui.study

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import cn.edu.xyc.campus.study.*
import cn.edu.xyc.campus.ui.anim.Motion
import cn.edu.xyc.campus.ui.theme.OrbitPalette
import cn.edu.xyc.campus.ui.theme.OrbitTokens
import cn.edu.xyc.campus.ui.theme.rememberOrbitPalette
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
internal fun StudyDashboard(
    state: StudyState,
    today: LocalDate,
    pendingGoal: Boolean,
    takeGoal: (LocalDate) -> Boolean,
    onDay: (LocalDate?) -> Unit,
    onHistory: () -> Unit,
    onEntry: (StudyEntry) -> Unit,
) {
    val palette = rememberOrbitPalette()
    val totals = remember(state.entries, today) { StudyStats(state.entries, today) }
    val records = remember(totals) { totals.byDate[today].orEmpty().filterNot { it.kind == StudyKind.ACTIVE } }
    // 只把“已看过”存进此弹窗的页面状态；重进页面时不从零重画。
    var appeared by rememberSaveable { mutableStateOf(false) }
    val first = remember(Motion.reduce) { !appeared && !Motion.reduce }
    SideEffect { appeared = true }
    val goalMs = state.goalMinutes * 60_000L
    val ring = studyFill(if (goalMs > 0L) (totals.todayMs.toFloat() / goalMs).coerceIn(0f, 1f) else 0f, first)
    val phase by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    var celebrate by remember(today, goalMs) { mutableStateOf(false) }
    LaunchedEffect(pendingGoal, today, phase) {
        if (pendingGoal && phase == Lifecycle.State.RESUMED && takeGoal(today) && !Motion.reduce) celebrate = true
    }
    LaunchedEffect(celebrate) {
        if (celebrate) {
            delay(Motion.ORBIT.toLong())
            celebrate = false
        }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(OrbitTokens.padScreen),
        verticalArrangement = Arrangement.spacedBy(OrbitTokens.gapCard),
    ) {
        StudyCard(palette, Modifier.studyEnter(first, 0), horizontal = 20.dp, vertical = if (state.pending != null) 6.dp else 20.dp) {
            val count = records.count { it.kind == StudyKind.COUNTED }
            val pending = state.pending
            val numbers: @Composable () -> Unit = {
                TodayNumbers(palette, totals.todayMs, count, goalMs, celebrate && totals.todayMs >= goalMs)
            }
            BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = if (pending == null) 4.dp else 14.dp)) {
                val stacked = maxWidth < 312.dp * LocalDensity.current.fontScale
                when {
                    goalMs <= 0L -> numbers()
                    stacked -> Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        numbers()
                        GoalRing(palette, totals.todayMs, goalMs, ring)
                    }
                    else -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { numbers() }
                        GoalRing(palette, totals.todayMs, goalMs, ring)
                    }
                }
            }
            if (pending != null) {
                HorizontalDivider(color = palette.cardBorder)
                ActiveRow(palette, pending) { onEntry(pending) }
            }
        }
        StudyWeek(palette, totals, today, first, onDay)
        StudyCard(palette, Modifier.studyEnter(first, 2), vertical = 4.dp) {
            StudySection("今日记录", StudyArt.HISTORY, palette) {
                Row(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onHistory),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("全部记录", color = palette.studyAccent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Icon(Icons.Rounded.ChevronRight, null, Modifier.size(18.dp), tint = palette.studyAccent)
                }
            }
            StudyRows(palette, records, onEntry) {
                EmptyToday(palette, state.pending != null, state.enabled)
            }
        }
        StudySummary(palette, totals, Modifier.studyEnter(first, 3))
        Text("时长根据电子证亮码时间估算", Modifier.fillMaxWidth().padding(top = 6.dp),
            textAlign = TextAlign.Center, color = palette.studySecondary, fontSize = 12.sp)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TodayNumbers(palette: OrbitPalette, ms: Long, count: Int, goalMs: Long, celebrate: Boolean) {
    val minutes = ms / 60_000L
    val caption = when {
        count == 0 -> "还没有完成的记录"
        goalMs <= 0 -> "共 $count 段"
        ms >= goalMs -> "共 $count 段  ·  已达目标"
        else -> "共 $count 段  ·  还差 ${studyDuration(goalMs - minutes * 60_000L)}"
    }
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (Motion.reduce) StudyIcon(StudyArt.BOOK, Modifier.size(28.dp))
            else Crossfade(celebrate, animationSpec = tween(Motion.FAST, easing = Motion.Ease), label = "goalReached") {
                StudyIcon(if (it) StudyArt.DONE else StudyArt.BOOK, Modifier.size(28.dp))
            }
            Text("今日已计入", fontSize = 14.sp, lineHeight = 20.sp, color = palette.textPrimary, fontWeight = FontWeight.Bold)
        }
        FlowRow(Modifier.clearAndSetSemantics { contentDescription = studyDuration(ms) },
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (minutes >= 60) {
                TodayAmount(palette, (minutes / 60).toString(), "小时")
                TodayAmount(palette, (minutes % 60).toString().padStart(2, '0'), "分")
            } else {
                TodayAmount(palette, minutes.toString(), "分钟")
            }
        }
        Text(caption, fontSize = 13.sp, lineHeight = 20.sp, color = palette.studySecondary)
    }
}

@Composable
private fun TodayAmount(palette: OrbitPalette, number: String, unit: String) {
    Text(buildAnnotatedString {
        append(number)
        withStyle(SpanStyle(fontSize = 14.sp, color = palette.studySecondary, fontWeight = FontWeight.Medium)) {
            append("  $unit")
        }
    }, color = palette.textPrimary, fontSize = 44.sp, lineHeight = 54.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun GoalRing(palette: OrbitPalette, ms: Long, goalMs: Long, ring: State<Float>) {
    val percentage = (ms.coerceAtMost(goalMs) * 100 / goalMs).toInt()
    val goal = studyDuration(goalMs)
    Box(Modifier.size(110.dp * LocalDensity.current.fontScale.coerceAtLeast(1f))
        .clearAndSetSemantics { contentDescription = "每日目标 $goal，已完成 $percentage%" },
        contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val stroke = 10.dp.toPx()
            drawCircle(palette.ringTrack, size.minDimension / 2 - stroke / 2, style = Stroke(stroke))
            val progress = ring.value
            if (progress > 0) rotate(-90f) {
                drawArc(Brush.sweepGradient(listOf(palette.accentStart, palette.accentEnd, palette.accentStart)),
                    0f, progress * 360f, false, Offset(stroke / 2, stroke / 2),
                    Size(size.width - stroke, size.height - stroke), style = Stroke(stroke, cap = StrokeCap.Round))
            }
        }
        Column(Modifier.padding(horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$percentage%", fontSize = 22.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            Text("目标 $goal", fontSize = 11.sp, lineHeight = 14.sp, color = palette.studySecondary, textAlign = TextAlign.Center)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveRow(palette: OrbitPalette, entry: StudyEntry, onClick: () -> Unit) {
    val green = palette.studyGreen
    Row(Modifier.fillMaxWidth().heightIn(min = 68.dp).clickable(role = Role.Button, onClickLabel = "查看或取消本段", onClick = onClick)
        .padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        StudyTimerIcon(green)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("计时中", color = green, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                RunningClock(green, entry.startMs)
            }
            Text("${studyTime(entry.startMs)} 开始，本段暂未计入", color = palette.studySecondary, fontSize = 12.sp)
            if (entry.quickReopen) Text("已合并重复亮码。已离馆？取消本段", color = green, fontSize = 12.sp)
        }
        Icon(Icons.Rounded.ChevronRight, null, Modifier.size(18.dp), tint = palette.studySecondary)
    }
}

/** 只在前台按起点对齐秒边界。计时读数不进入父行的读屏描述。 */
@Composable
private fun RunningClock(color: Color, start: Long) {
    val owner = LocalLifecycleOwner.current
    var elapsed by remember(start) { mutableLongStateOf(System.currentTimeMillis() - start) }
    LaunchedEffect(owner, start) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (isActive) {
                elapsed = (System.currentTimeMillis() - start).coerceAtLeast(0L)
                delay(1_000 - elapsed % 1_000)
            }
        }
    }
    Text(studyClock(elapsed), Modifier.clearAndSetSemantics {}, color = color,
        fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
}

@Composable
private fun EmptyToday(palette: OrbitPalette, pending: Boolean, enabled: Boolean) {
    val message = when {
        pending -> "下次亮码后，在这里查看本段记录"
        enabled -> "今天还没有记录，进出馆时照常亮码即可"
        else -> "自动记录已关闭，历史记录仍可查看"
    }
    Column(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        StudyIcon(StudyArt.BOOK, Modifier.size(64.dp))
        Text(message, Modifier.padding(vertical = 10.dp), color = palette.textPrimary, fontSize = 14.sp, textAlign = TextAlign.Center)
        Text(if (enabled) "不用保持应用运行" else "可在设置中开启", color = palette.studySecondary, fontSize = 12.sp)
    }
}

@Composable
private fun StudySummary(palette: OrbitPalette, totals: StudyStats, modifier: Modifier) {
    val values = listOf(
        Triple(StudyArt.ELAPSED, "累计学习", studyDuration(totals.totalMs)),
        Triple(StudyArt.CALENDAR, "学习天数", "${totals.dailyMs.size} 天"),
        Triple(StudyArt.STREAK, "连续学习", "${totals.streak} 天"),
    )
    StudyCard(palette, modifier, horizontal = 8.dp, vertical = 14.dp) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth < 302.dp * LocalDensity.current.fontScale) {
                Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((art, label, value) in values) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StudyIcon(art, Modifier.size(26.dp))
                            Text("$label  $value", fontSize = 14.sp, color = palette.textPrimary, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    values.forEachIndexed { index, (art, label, value) ->
                        if (index > 0) VerticalDivider(Modifier.height(52.dp), color = palette.cardBorder)
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            StudyIcon(art, Modifier.size(26.dp))
                            Spacer(Modifier.height(4.dp))
                            Text(value, fontSize = if (value.length > 7) 14.sp else 19.sp, lineHeight = 24.sp,
                                fontWeight = FontWeight.Bold, color = palette.textPrimary, textAlign = TextAlign.Center)
                            Text(label, fontSize = 12.sp, color = palette.studySecondary)
                        }
                    }
                }
            }
        }
    }
}
