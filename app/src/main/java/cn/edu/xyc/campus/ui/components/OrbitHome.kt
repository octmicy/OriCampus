package cn.edu.xyc.campus.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.xyc.campus.data.model.Course
import cn.edu.xyc.campus.data.model.SectionTimes
import cn.edu.xyc.campus.ui.AppEntry
import cn.edu.xyc.campus.ui.theme.OrbitPalette
import java.util.Calendar

/** 首页卡片容器：半透明底 + 1dp 描边 + 20 圆角，深浅两套都由 palette 决定 */
@Composable
fun OrbitCard(
    palette: OrbitPalette,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(palette.card)
            .border(1.dp, palette.cardBorder, RoundedCornerShape(20.dp))
            .padding(14.dp),
        content = content,
    )
}

internal fun shortcutColumns(widthDp: Float, fontScale: Float, count: Int): Int {
    if (count == 0) return 0
    // 每格至少 64dp，并为五个 11sp 汉字和两侧内边距留出空间。
    val minWidth = maxOf(64f, 55f * fontScale + 8f)
    return (widthDp / minWidth).toInt().coerceIn(1, minOf(5, count))
}

/** 卫星条：根据可用宽度和字号换行。 */
@Composable
internal fun SatelliteRow(
    items: List<AppEntry>,
    palette: OrbitPalette,
    onOpen: (AppEntry) -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "快捷入口",
                modifier = Modifier.weight(1f),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary,
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onEdit)
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("编辑", fontSize = 11.sp, color = palette.accentStart, textAlign = TextAlign.Center)
            }
        }
        if (items.isNotEmpty()) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val columns = shortcutColumns(maxWidth.value, LocalDensity.current.fontScale, items.size)
                Column {
                    items.chunked(columns).forEach { row ->
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                            row.forEach { item ->
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { onOpen(item) }
                                        .padding(4.dp),
                                ) {
                                    Box(
                                        modifier = Modifier.size(44.dp).background(
                                            Brush.radialGradient(
                                                listOf(item.halo.copy(alpha = 0.45f), Color.Transparent),
                                            ),
                                            CircleShape,
                                        ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Image(painterResource(item.icon(palette.isDark)), null, Modifier.size(40.dp))
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        item.homeLabel,
                                        modifier = Modifier.clearAndSetSemantics { contentDescription = item.label },
                                        fontSize = 11.sp,
                                        color = palette.textSecondary,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}

/** 今日课程时间轴：左时间 / 中轴点 / 右课名，正在上的那节高亮 */
@Composable
fun CourseTimeline(
    courses: List<Course>,
    palette: OrbitPalette,
    modifier: Modifier = Modifier,
) {
    val table = SectionTimes.table(false)
    val now = Calendar.getInstance()
    val nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)

    fun toMin(text: String): Int? {
        val p = text.split(":")
        if (p.size != 2) return null
        return (p[0].toIntOrNull() ?: return null) * 60 + (p[1].toIntOrNull() ?: return null)
    }

    OrbitCard(palette, modifier) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("今日课程", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
            Text("${courses.size} 节", fontSize = 11.sp, color = palette.textSecondary)
        }
        Spacer(Modifier.height(8.dp))
        if (courses.isEmpty()) {
            Text("今天没有课", fontSize = 12.sp, color = palette.textSecondary)
        } else {
            courses.forEach { c ->
                val s = table.getOrNull(c.startSection - 1)?.start.orEmpty()
                val e = table.getOrNull(c.endSection - 1)?.end.orEmpty()
                val startMin = toMin(s)
                val endMin = toMin(e)
                val active = startMin != null && endMin != null && nowMin in startMin..endMin
                val past = endMin != null && nowMin > endMin
                val accent = if (past) palette.textSecondary else palette.accentStart

                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (active) {
                                Brush.horizontalGradient(
                                    listOf(palette.accentStart.copy(alpha = 0.22f), Color.Transparent),
                                )
                            } else {
                                Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                            },
                        )
                        .border(
                            if (active) 1.dp else 0.dp,
                            if (active) palette.accentStart.copy(alpha = 0.45f) else Color.Transparent,
                            RoundedCornerShape(12.dp),
                        )
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.width(50.dp)) {
                        Text(s, fontSize = 12.sp, color = palette.textPrimary, fontWeight = FontWeight.Medium)
                        Text(e, fontSize = 10.sp, color = palette.textSecondary)
                    }
                    Box(
                        Modifier
                            .size(6.dp)
                            .background(accent, CircleShape),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            c.name,
                            fontSize = 13.sp,
                            color = if (past) palette.textSecondary else palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            c.room,
                            fontSize = 10.sp,
                            color = palette.textSecondary,
                            maxLines = 1,
                        )
                    }
                    if (active) {
                        Text(
                            "进行中",
                            fontSize = 10.sp,
                            color = palette.accentStart,
                            modifier = Modifier
                                .border(1.dp, palette.accentStart, RoundedCornerShape(999.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}