package cn.edu.xyc.campus.ui.study

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.xyc.campus.study.StudyEntry
import cn.edu.xyc.campus.study.StudyKind
import cn.edu.xyc.campus.study.studyDuration
import cn.edu.xyc.campus.study.studyTime
import cn.edu.xyc.campus.ui.anim.Motion
import cn.edu.xyc.campus.ui.theme.OrbitPalette
import cn.edu.xyc.campus.ui.theme.OrbitTokens
import cn.edu.xyc.campus.ui.theme.readableAccent
import java.time.LocalDate

internal val OrbitPalette.studyAccent: Color get() = readableAccent(accentStart, isDark)
internal val OrbitPalette.studySecondary: Color get() = lerp(textSecondary, textPrimary, if (isDark) .27f else .08f)
internal val OrbitPalette.studyGreen: Color get() = readableAccent(success, isDark)
internal val LocalDate.shortDate: String get() = "$monthValue 月 $dayOfMonth 日"
internal val LocalDate.weekday: Char get() = "一二三四五六日"[dayOfWeek.value - 1]

@Composable
internal fun StudyCard(
    palette: OrbitPalette,
    modifier: Modifier = Modifier,
    horizontal: Dp = OrbitTokens.padCard,
    vertical: Dp = 6.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(OrbitTokens.radiusCard)
    Column(
        modifier.fillMaxWidth().clip(shape).background(palette.card).border(1.dp, palette.cardBorder, shape)
            .padding(horizontal, vertical),
        content = content,
    )
}

@Composable
internal fun StudyHeading(title: String, palette: OrbitPalette, modifier: Modifier = Modifier) {
    Text(title, modifier.semantics { heading() }, fontSize = 16.sp, lineHeight = 22.sp,
        color = palette.textPrimary, fontWeight = FontWeight.Bold)
}

@Composable
internal fun StudySection(title: String, art: StudyArt, palette: OrbitPalette, actions: @Composable RowScope.() -> Unit) {
    val label: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StudyIcon(art, Modifier.size(28.dp))
            Spacer(Modifier.width(8.dp))
            StudyHeading(title, palette)
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 240.dp * LocalDensity.current.fontScale) {
            Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                label()
                Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically, content = actions)
            }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { label() }
                actions()
            }
        }
    }
}

@Composable
internal fun StudyDayCard(
    palette: OrbitPalette,
    title: String,
    totalMs: Long,
    entries: List<StudyEntry>,
    onEntry: (StudyEntry) -> Unit,
) {
    StudyCard(palette, vertical = 10.dp) {
        BoxWithConstraints(Modifier.fillMaxWidth().heightIn(min = 44.dp), contentAlignment = Alignment.CenterStart) {
            val duration = when {
                entries.isNotEmpty() && totalMs == 0L -> "暂无计入"
                totalMs > 0L && entries.none { it.kind == StudyKind.COUNTED } -> "当天已计入 ${studyDuration(totalMs)}"
                else -> studyDuration(totalMs)
            }
            if (maxWidth < 300.dp * LocalDensity.current.fontScale) {
                Column(Modifier.padding(vertical = 6.dp)) {
                    StudyHeading(title, palette)
                    Text(duration, color = palette.studyAccent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StudyHeading(title, palette, Modifier.weight(1f))
                    Text(duration, color = palette.studyAccent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        StudyRows(palette, entries, onEntry) {
            Text("这一天没有亮码记录", Modifier.fillMaxWidth().padding(vertical = 20.dp),
                textAlign = TextAlign.Center, color = palette.studySecondary, fontSize = 14.sp)
        }
    }
}

internal val StudyEntry.art: StudyArt get() = when (kind) {
    StudyKind.COUNTED -> StudyArt.DONE
    StudyKind.ACTIVE -> StudyArt.TIMER
    else -> StudyArt.PAUSE
}

/** 只淡化已更改的一组记录。旧行不再能点击，也不与新行重复朗读。 */
@Composable
internal fun StudyRows(
    palette: OrbitPalette,
    entries: List<StudyEntry>,
    onEntry: (StudyEntry) -> Unit,
    empty: @Composable () -> Unit,
) {
    if (Motion.reduce) {
        if (entries.isEmpty()) empty() else RecordRows(palette, entries, onEntry)
    } else {
        Crossfade(entries, animationSpec = tween(Motion.FAST, easing = Motion.Ease), label = "studyRows") { shown ->
            val current = shown == entries
            Column(if (current) Modifier else Modifier.clearAndSetSemantics {}) {
                if (shown.isEmpty()) empty() else RecordRows(palette, shown, onEntry.takeIf { current })
            }
        }
    }
}

@Composable
private fun RecordRows(palette: OrbitPalette, entries: List<StudyEntry>, onEntry: ((StudyEntry) -> Unit)?) {
    entries.asReversed().forEachIndexed { index, entry ->
        if (index > 0) HorizontalDivider(Modifier.padding(start = 32.dp), color = palette.cardBorder)
        val counted = entry.kind == StudyKind.COUNTED
        val active = entry.kind == StudyKind.ACTIVE
        val start = studyTime(entry.startMs)
        val range = entry.endMs?.let { "$start  ─  ${studyTime(it)}" } ?: start
        val status = when (entry.kind) {
            StudyKind.COUNTED -> studyDuration(entry.countedMs)
            StudyKind.ACTIVE -> "计时中 · 暂未计入"
            StudyKind.SHORT -> "${studyDuration(checkNotNull(entry.endMs) - entry.startMs)} · 未计入"
            StudyKind.UNPAIRED -> "未配对 · 未计入"
            StudyKind.EXPIRED -> "已超时 · 未计入"
            StudyKind.CLOCK_ERROR -> "时间异常 · 未计入"
        }
        val tone = if (active || counted) palette.studyGreen else palette.studySecondary
        Row(
            Modifier.fillMaxWidth().heightIn(min = 54.dp)
                .clickable(enabled = onEntry != null, role = Role.Button, onClickLabel = if (active) "查看或取消本段" else "查看详情") { onEntry?.invoke(entry) }
                .clearAndSetSemantics {
                    val reason = when (entry.kind) {
                        StudyKind.COUNTED -> "已计入"
                        StudyKind.SHORT -> "短暂停留"
                        else -> ""
                    }
                    contentDescription = "${entry.date.shortDate}，${range.replace("─", "至")}，$reason$status"
                }.padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StudyIcon(entry.art, Modifier.size(26.dp))
            Spacer(Modifier.width(8.dp))
            BoxWithConstraints(Modifier.weight(1f)) {
                val statusColor = if (counted) palette.textPrimary else tone
                if (maxWidth < 254.dp * LocalDensity.current.fontScale) {
                    Column {
                        Text(range, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(status, color = statusColor, fontSize = 13.sp)
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(range, Modifier.weight(1f), color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(status, color = statusColor, fontSize = 13.sp, fontWeight = if (counted) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
            Icon(Icons.Rounded.ChevronRight, null, Modifier.size(16.dp), tint = palette.studySecondary)
        }
    }
}
