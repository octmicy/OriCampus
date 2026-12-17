package cn.edu.xyc.campus.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.xyc.campus.data.model.Course
import cn.edu.xyc.campus.data.model.SectionTimes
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

/** 卫星条：带头部图标与同色光晕的横向入口 */
@Composable
fun SatelliteRow(
    items: List<SatelliteItem>,
    palette: OrbitPalette,
    onOpen: (SatelliteItem) -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("快捷入口", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
            Text(
                "编辑",
                fontSize = 11.sp,
                color = palette.accentStart,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onEdit)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            items.forEach { item ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onOpen(item) }
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            Modifier
                                .size(44.dp)
                                .background(
                                    Brush.radialGradient(
                                        listOf(item.halo.copy(alpha = 0.45f), Color.Transparent),
                                    ),
                                    CircleShape,
                                ),
                        )
                        androidx.compose.foundation.Image(
                            painter = androidx.compose.ui.res.painterResource(
                                if (palette.isDark) item.iconDarkRes else item.iconRes,
                            ),
                            contentDescription = item.label,
                            modifier = Modifier.size(40.dp),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(item.label, fontSize = 11.sp, color = palette.textSecondary, maxLines = 1)
                }
            }
        }
    }
}

data class SatelliteItem(
    val key: String,
    val label: String,
    val iconRes: Int,
    val iconDarkRes: Int,
    val halo: Color,
)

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