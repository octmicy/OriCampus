package cn.edu.xyc.campus.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import kotlinx.coroutines.delay
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.xyc.campus.data.model.Course
import cn.edu.xyc.campus.data.model.SectionTimes
import cn.edu.xyc.campus.ui.theme.OrbitPalette
import cn.edu.xyc.campus.ui.components.drawHeaderGlow
import java.util.Calendar

/**
 * 首页轨道头图：把今天的课铺成一圈弧，当前时间是一颗光点。
 *
 * 时间窗口固定 08:00–21:30（覆盖全部节次），跨窗口的课会被裁到边界。
 * 上完的弧段压暗、正在上的高亮，中心显示「还剩 N 节 / 下一节 …」。
 */
@Composable
fun OrbitHeader(
    courses: List<Course>,
    palette: OrbitPalette,
    greeting: String,
    subline: String,
    dayLabel: String = "今天",
    isToday: Boolean = true,
    modifier: Modifier = Modifier,
) {
    // isToday 由调用方按真实数据给出，不靠标签字符串推断
    // 当前时间：nowMin 每 30 秒刷新（判断课程是否已过），光点角度用动画匀速插值，看起来是连续在走
    var nowCal by remember { mutableStateOf(Calendar.getInstance()) }
    // 整圈 = 一整天：0:00 在正上方，12:00 到正下方，像闹钟时针一样按真实时间走
    val windowStart = 0
    val windowEnd = 24 * 60
    val span = (windowEnd - windowStart).toFloat()

    fun angleOfMin(minutes: Float): Float {
        val f = ((minutes - windowStart).coerceIn(0f, span)) / span
        return f * 360f - 90f
    }

    fun clockMinutes(cal: Calendar): Float =
        cal.get(Calendar.HOUR_OF_DAY) * 60f + cal.get(Calendar.MINUTE) + cal.get(Calendar.SECOND) / 60f

    val nowMin = clockMinutes(nowCal).toInt()
    val dotAngle = remember { Animatable(angleOfMin(clockMinutes(Calendar.getInstance()))) }
    LaunchedEffect(Unit) {
        while (true) {
            val cal = Calendar.getInstance()
            nowCal = cal
            val target = angleOfMin(clockMinutes(cal))
            val jump = kotlin.math.abs(target - dotAngle.value) > 180f
            if (cn.edu.xyc.campus.ui.anim.Motion.reduce || jump) {
                dotAngle.snapTo(target)
            } else {
                // 只补一小段：0.25°/分钟的位移肉眼看不出来，长动画只会让这一帧永远停不下来
                dotAngle.animateTo(
                    target,
                    androidx.compose.animation.core.tween(1_200, easing = androidx.compose.animation.core.LinearEasing),
                )
            }
            // 关键：两条分支都必须挂起。snapTo 立刻返回，以前这里没有 delay，
            // 关掉系统动画（「减少动画」）时会变成死循环占满主线程 —— 进主页直接卡死
            kotlinx.coroutines.delay(30_000)
        }
    }

    fun minutesOf(text: String): Int? {
        val parts = text.split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        return h * 60 + m
    }

    data class Arc(val start: Float, val sweep: Float, val color: Color, val past: Boolean)

    val arcs = runCatching {
        courses.mapNotNull { c ->
            // 每门课按所在教学楼的作息取时间（A-D 座与其他楼第 3、4 节不同）
            val table = SectionTimes.tableFor(c.room)
            val s = table.getOrNull(c.startSection - 1) ?: return@mapNotNull null
            val e = table.getOrNull(c.endSection - 1) ?: return@mapNotNull null
            val startMin = minutesOf(s.start) ?: return@mapNotNull null
            val endMin = minutesOf(e.end) ?: return@mapNotNull null
            val a = ((startMin - windowStart).coerceIn(0, windowEnd - windowStart)) / span
            val b = ((endMin - windowStart).coerceIn(0, windowEnd - windowStart)) / span
            if (b <= a) return@mapNotNull null
            Arc(
                start = a * 360f,
                sweep = (b - a) * 360f,
                color = groupColor(c.name),
                past = endMin < nowMin,
            )
        }
    }.getOrDefault(emptyList())

    val remain = arcs.count { !it.past }
    val next = courses
        .filter { c ->
            val e = SectionTimes.tableFor(c.room).getOrNull(c.endSection - 1) ?: return@filter false
            (minutesOf(e.end) ?: 0) >= nowMin
        }
        .minByOrNull { it.startSection }

    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                // 半透明卡面：让页面底纹（浅色星云 / 深色星点）透上来
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = if (palette.isDark) 0.07f else 0.52f),
                        Color.White.copy(alpha = if (palette.isDark) 0.03f else 0.30f),
                    ),
                ),
            )
            .drawBehind {
                // 头部柔光：深色用白光，浅色用主题蓝光，避免浅色底显得平
                drawHeaderGlow(if (palette.isDark) Color.White else palette.accentStart)
            }
            .border(1.dp, palette.cardBorder, RoundedCornerShape(24.dp))
            .padding(horizontal = 18.dp, vertical = 18.dp),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Text(greeting, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            Spacer(Modifier.height(3.dp))
            Text(subline, fontSize = 12.sp, color = palette.textSecondary)
            Spacer(Modifier.height(10.dp))

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(196.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.height(196.dp).aspectRatio(1f)) {
                    val stroke = 11.dp.toPx()
                    val radius = (size.minDimension - stroke) / 2f
                    val center = Offset(size.width / 2f, size.height / 2f)
                    drawCircle(palette.ringTrack, radius, center, style = Stroke(stroke))

                    arcs.forEach { arc ->
                        val color = if (arc.past) arc.color.copy(alpha = 0.26f) else arc.color
                        drawArc(
                            color = color,
                            startAngle = arc.start - 90f,
                            sweepAngle = arc.sweep,
                            useCenter = false,
                            style = Stroke(width = stroke, cap = StrokeCap.Round),
                        )
                        if (!arc.past) {
                            drawArc(
                                color = arc.color.copy(alpha = 0.25f),
                                startAngle = arc.start - 90f,
                                sweepAngle = arc.sweep,
                                useCenter = false,
                                style = Stroke(width = stroke * 2f, cap = StrokeCap.Round),
                            )
                        }
                    }

                    if (!isToday) return@Canvas
                    val rad = Math.toRadians(dotAngle.value.toDouble())
                    val dot = Offset(
                        center.x + radius * kotlin.math.cos(rad).toFloat(),
                        center.y + radius * kotlin.math.sin(rad).toFloat(),
                    )
                    drawCircle(Color.White, 5.dp.toPx(), dot)
                    drawCircle(palette.accentStart, 3.dp.toPx(), dot)
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        when {
                            courses.isEmpty() -> "今日无课"
                            !isToday -> "$dayLabel ${courses.size} 节"
                            remain > 0 -> "还剩 $remain 节"
                            else -> "今日已结束"
                        },
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        when {
                            !isToday -> courses.firstOrNull()?.let { "${sectionStart(it)} ${it.name}" } ?: "没有课"
                            next != null -> "下一节 ${sectionStart(next)} ${next.name}"
                            else -> "好好休息"
                        },
                        fontSize = 11.sp,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun sectionStart(course: Course): String {
    val table = SectionTimes.table(false)
    return table.getOrNull(course.startSection - 1)?.start.orEmpty()
}

/** 按课名给一个稳定颜色（同一门课每次一样） */
private fun groupColor(name: String): Color {
    val palette = listOf(
        Color(0xFF6C8CFF), Color(0xFFA07BFF), Color(0xFF4CC38A),
        Color(0xFFF2B705), Color(0xFFFF6B9D), Color(0xFF3BBDD8),
    )
    var h = 0
    name.forEach { h = h * 31 + it.code }
    return palette[Math.floorMod(h, palette.size)]
}