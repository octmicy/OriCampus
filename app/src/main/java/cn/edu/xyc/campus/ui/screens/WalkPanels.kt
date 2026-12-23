package cn.edu.xyc.campus.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.edu.xyc.campus.data.map.CampusPoi
import cn.edu.xyc.campus.data.map.WalkMode
import cn.edu.xyc.campus.data.map.WalkPlan
import cn.edu.xyc.campus.data.map.WalkProgress
import cn.edu.xyc.campus.data.map.WalkStep
import cn.edu.xyc.campus.ui.theme.isAppDarkTheme
import com.amap.api.navi.enums.IconType
import kotlin.math.roundToInt

// 深海松绿 + 薄荷绿，暗色下互换保证对比度
private val Pine = Color(0xFF07594F)
private val PineDeep = Color(0xFF03302B)
private val Mint = Color(0xFF9AF0D3)
private val StartGreen = Color(0xFF2F9E76)
private val EndOrange = Color(0xFFE07B3C)

private val CardShape = RoundedCornerShape(22.dp)
private val BlockShape = RoundedCornerShape(16.dp)

private data class WalkAccents(val accent: Color, val onAccent: Color, val start: Color, val end: Color)

@Composable
private fun accents(): WalkAccents {
    val dark = isAppDarkTheme()
    return WalkAccents(
        accent = if (dark) Mint else Pine,
        onAccent = if (dark) PineDeep else Color.White,
        start = if (dark) Mint else StartGreen,
        end = EndOrange,
    )
}

/** 顶部浮卡：预览时为起终点卡，步行中为深绿转向卡，到达后为终点卡。外部负责安全区与边距。 */
@Composable
internal fun WalkHeader(
    from: CampusPoi,
    to: CampusPoi,
    mode: WalkMode,
    progress: WalkProgress?,
    onBack: () -> Unit,
    onChangeStart: () -> Unit,
    onSwap: () -> Unit,
) {
    when (mode) {
        WalkMode.PREVIEW -> PreviewHeader(from, to, onBack, onChangeStart, onSwap)
        WalkMode.ARRIVED, WalkMode.DEMO_FINISHED -> ArrivedHeader(to, mode == WalkMode.DEMO_FINISHED)
        WalkMode.DEMO, WalkMode.LIVE -> GuideHeader(to, mode, progress, onBack)
    }
}

/** 底部浮卡：预览时给出时间距离、分段与出发方式，步行中给进度，到达后完成。 */
@Composable
internal fun WalkFooter(
    plan: WalkPlan,
    mode: WalkMode,
    progress: WalkProgress?,
    selectedStep: Int?,
    canLive: Boolean,
    onStep: (Int?) -> Unit,
    onDemo: () -> Unit,
    onLive: () -> Unit,
    onStop: () -> Unit,
    onExternal: () -> Unit,
) {
    when (mode) {
        WalkMode.PREVIEW -> PreviewFooter(plan, selectedStep, canLive, onStep, onDemo, onLive, onExternal)
        WalkMode.DEMO, WalkMode.LIVE -> RunningFooter(plan, mode, progress, onStop)
        WalkMode.ARRIVED, WalkMode.DEMO_FINISHED -> ArrivedFooter(plan, onStop)
    }
}

@Composable
private fun FloatingCard(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CardShape,
        color = color,
        contentColor = contentColor,
        shadowElevation = 12.dp,
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), content = content)
    }
}

@Composable
private fun PreviewHeader(
    from: CampusPoi,
    to: CampusPoi,
    onBack: () -> Unit,
    onChangeStart: () -> Unit,
    onSwap: () -> Unit,
) {
    val palette = accents()
    FloatingCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(38.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回", Modifier.size(20.dp))
            }
            Spacer(Modifier.width(6.dp))
            Column(Modifier.weight(1f)) {
                EndpointRow(palette.start, "起点", from.name, palette.accent, onChangeStart)
                Spacer(Modifier.height(10.dp))
                EndpointRow(palette.end, "终点", to.name, palette.accent, null)
            }
            Spacer(Modifier.width(6.dp))
            IconButton(onClick = onSwap, modifier = Modifier.size(38.dp)) {
                Icon(Icons.Rounded.SwapVert, "互换起点和终点", Modifier.size(20.dp), tint = palette.accent)
            }
        }
    }
}

@Composable
private fun EndpointRow(
    dot: Color,
    label: String,
    name: String,
    accent: Color,
    onClick: (() -> Unit)?,
) {
    val row = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(10.dp))
        .then(if (onClick == null) Modifier else Modifier.clickable(onClickLabel = "修改起点", onClick = onClick))
        .padding(vertical = 3.dp)
    Row(row, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).background(dot, CircleShape))
        Spacer(Modifier.width(9.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(8.dp))
        Text(
            name,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (onClick != null) {
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Rounded.Edit, "修改起点", Modifier.size(15.dp), tint = accent)
        }
    }
}

@Composable
private fun GuideHeader(to: CampusPoi, mode: WalkMode, progress: WalkProgress?, onBack: () -> Unit) {
    FloatingCard(color = Pine, contentColor = Color.White) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(32.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回", Modifier.size(18.dp), tint = Color.White)
            }
            Spacer(Modifier.width(6.dp))
            Text(
                (if (mode == WalkMode.DEMO) "模拟步行 · " else "步行导航 · ") + to.name,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(12.dp))
        if (progress == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TurnBadge(Icons.Rounded.Straight, Mint)
                Spacer(Modifier.width(14.dp))
                Text("正在获取步行指引", style = MaterialTheme.typography.titleMedium, color = Color.White)
            }
        } else {
            val road = progress.nextRoad.ifBlank { progress.road }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TurnBadge(turnIcon(progress.icon), Mint)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (progress.turnMeters > 0) "${progress.turnMeters} 米后" else "即将",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        turnLine(progress.icon, road),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.88f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun TurnBadge(icon: ImageVector, tint: Color) {
    Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.12f), modifier = Modifier.size(56.dp)) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(30.dp), tint = tint)
        }
    }
}

@Composable
private fun ArrivedHeader(to: CampusPoi, demo: Boolean) {
    val palette = accents()
    FloatingCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = palette.accent.copy(alpha = 0.14f), modifier = Modifier.size(40.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Check, null, Modifier.size(22.dp), tint = palette.accent)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if (demo) "模拟步行结束" else "已到达终点附近", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    to.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun PreviewFooter(
    plan: WalkPlan,
    selectedStep: Int?,
    canLive: Boolean,
    onStep: (Int?) -> Unit,
    onDemo: () -> Unit,
    onLive: () -> Unit,
    onExternal: () -> Unit,
) {
    val palette = accents()
    var expanded by rememberSaveable(plan) { mutableStateOf(false) }
    val focus = selectedStep?.let { plan.steps.getOrNull(it) }
    val hasSteps = plan.steps.isNotEmpty()

    FloatingCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable {
                    if (selectedStep != null) onStep(null) else if (hasSteps) expanded = !expanded
                }
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        durationText(plan.seconds),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.accent,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        distanceText(plan.meters),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    when {
                        selectedStep != null -> "第 ${selectedStep + 1} 段 · 点此返回全览"
                        hasSteps -> "${plan.steps.size} 段步行指引 · ${if (expanded) "收起" else "展开"}"
                        else -> "校园步行路线"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (hasSteps) {
                Icon(
                    if (expanded && selectedStep == null) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    "分段指引",
                    Modifier.size(22.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (focus != null) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.accent.copy(alpha = 0.10f))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(turnIcon(focus.icon), null, Modifier.size(18.dp), tint = palette.accent)
                Spacer(Modifier.width(10.dp))
                Text(
                    stepText(focus),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(distanceText(focus.meters), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { onStep(null) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                    Text("全览", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        if (expanded && selectedStep == null && hasSteps) {
            Spacer(Modifier.height(10.dp))
            // 展开区最高 180dp，超出在卡片内滚动
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 180.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                plan.steps.forEachIndexed { index, step ->
                    StepRow(index, step) {
                        onStep(index)
                        expanded = false
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (canLive) {
                PrimaryButton("开始导航", Icons.Rounded.MyLocation, palette, Modifier.weight(1f), onLive)
                SecondaryButton("模拟步行", palette, Modifier.weight(1f), onDemo)
            } else {
                PrimaryButton("模拟步行", Icons.Rounded.PlayArrow, palette, Modifier.weight(1f), onDemo)
                SecondaryButton("从我的位置出发", palette, Modifier.weight(1f), onLive)
            }
        }
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (canLive) "导航时实时更新位置" else "点上方起点可更换",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onExternal, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text("用高德打开", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun StepRow(index: Int, step: WalkStep, onClick: () -> Unit) {
    val palette = accents()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "${index + 1}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(18.dp),
        )
        Icon(turnIcon(step.icon), null, Modifier.size(18.dp), tint = palette.accent)
        Spacer(Modifier.width(10.dp))
        Text(
            stepText(step),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(distanceText(step.meters), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PrimaryButton(
    text: String,
    icon: ImageVector,
    palette: WalkAccents,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        shape = BlockShape,
        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Icon(icon, null, Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun SecondaryButton(
    text: String,
    palette: WalkAccents,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        shape = BlockShape,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.accent),
        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.45f)),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun RunningFooter(plan: WalkPlan, mode: WalkMode, progress: WalkProgress?, onStop: () -> Unit) {
    val palette = accents()
    val remaining = progress?.remaining ?: plan.meters
    val seconds = progress?.seconds ?: plan.seconds
    val done = if (plan.meters > 0) ((plan.meters - remaining).toFloat() / plan.meters).coerceIn(0f, 1f) else 0f
    FloatingCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(50), color = palette.accent, contentColor = palette.onAccent) {
                Row(
                    Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(6.dp).background(palette.onAccent.copy(alpha = 0.85f), CircleShape))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (mode == WalkMode.DEMO) "模拟中" else "步行中",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Text(
                "剩余 ${distanceText(remaining)} · ${durationText(seconds)}",
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onStop, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                Icon(Icons.Rounded.Stop, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("结束", style = MaterialTheme.typography.labelMedium)
            }
        }
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { done },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = palette.accent,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "${if (mode == WalkMode.DEMO) "模拟进度" else "步行进度"} ${(done * 100).roundToInt()}%",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ArrivedFooter(plan: WalkPlan, onStop: () -> Unit) {
    val palette = accents()
    FloatingCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Check, null, Modifier.size(24.dp), tint = palette.accent)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "路线终点靠近楼栋，实际入口请以现场标识为准。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "规划路线 ${distanceText(plan.meters)} · ${durationText(plan.seconds)}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = onStop,
            modifier = Modifier.fillMaxWidth(),
            shape = BlockShape,
            colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent),
        ) {
            Text("完成", style = MaterialTheme.typography.labelLarge)
        }
    }
}

private fun distanceText(meters: Int): String {
    val m = meters.coerceAtLeast(0)
    return if (m >= 2000) "${(m / 100f).roundToInt() / 10.0} 公里" else "$m 米"
}

private fun durationText(seconds: Int): String {
    val s = seconds.coerceAtLeast(0)
    if (s == 0) return "0 分钟"
    if (s < 60) return "1 分钟内"
    val minutes = (s + 30) / 60
    return if (minutes < 60) "约 $minutes 分钟" else "约 ${minutes / 60} 小时 ${minutes % 60} 分"
}

/** IconType -> 转向动作文案，与高德 11.3 常量一一对应；未覆盖的类型只说“继续前行”，不猜方向也不猜路名。 */
private fun turnText(icon: Int): String = when (icon) {
    IconType.LEFT, IconType.TurnLeftDiagonal, IconType.TurnLeftAcross, IconType.AcrossTurnLeft,
    IconType.ENTRY_LEFT_RING_LEFT, IconType.ENTRY_RING_LEFT, IconType.MERGE_LEFT -> "左转"
    IconType.LEFT_FRONT -> "左前方"
    IconType.LEFT_BACK -> "左后方"
    IconType.RIGHT, IconType.TurnRightDiagonal, IconType.TurnRightAcross, IconType.AcrossTurnRight,
    IconType.ENTRY_LEFT_RING_RIGHT, IconType.ENTRY_RING_RIGHT, IconType.MERGE_RIGHT -> "右转"
    IconType.RIGHT_FRONT -> "右前方"
    IconType.RIGHT_BACK -> "右后方"
    IconType.LEFT_TURN_AROUND, IconType.U_TURN_RIGHT, IconType.ENTRY_RING_UTURN, IconType.ENTRY_LEFTRINGU_TURN -> "掉头"
    IconType.ENTER_ROUNDABOUT, IconType.ENTRY_LEFT_RING, IconType.ENTRY_RING_CONTINUE,
    IconType.ENTRY_LEFT_RING_CONTINUE -> "进入环岛"
    IconType.OUT_ROUNDABOUT, IconType.LEAVE_LEFT_RING -> "驶出环岛"
    IconType.ARRIVED_DESTINATION -> "到达终点"
    IconType.ARRIVED_WAYPOINT -> "到达途经点"
    IconType.STAIRCASE, IconType.BY_STAIR, IconType.LADDER -> "走楼梯"
    IconType.LIFT, IconType.BY_ELEVATOR -> "乘电梯"
    IconType.BY_ESCALATOR -> "乘扶梯"
    IconType.CROSSWALK, IconType.LOW_CROSS, IconType.LOW_TRAFFIC_CROSS -> "过路口"
    IconType.OVERPASS, IconType.SKY_CHANNEL -> "走天桥"
    IconType.UNDERPASS, IconType.CHANNEL, IconType.ARRIVED_TUNNEL -> "走地下通道"
    IconType.ENTER_BUILDING -> "进入建筑"
    IconType.LEAVE_BUILDING -> "离开建筑"
    IconType.BRIDGE -> "过桥"
    IconType.SLOPE -> "走坡道"
    IconType.STRAIGHT, IconType.SPECIAL_CONTINUE, IconType.WALK_ROAD, IconType.DEFAULT, IconType.NONE -> "直行"
    else -> "继续前行"
}

/** IconType -> 转向箭头；只影响图形，不参与文字，避免误读路名。 */
private fun turnIcon(icon: Int): ImageVector = when (icon) {
    IconType.LEFT, IconType.LEFT_FRONT, IconType.TurnLeftDiagonal, IconType.TurnLeftAcross,
    IconType.AcrossTurnLeft, IconType.MERGE_LEFT, IconType.ENTRY_RING_LEFT, IconType.ENTRY_LEFT_RING,
    IconType.ENTRY_LEFT_RING_LEFT -> Icons.Rounded.TurnLeft
    IconType.RIGHT, IconType.RIGHT_FRONT, IconType.TurnRightDiagonal, IconType.TurnRightAcross,
    IconType.AcrossTurnRight, IconType.MERGE_RIGHT, IconType.ENTRY_RING_RIGHT, IconType.ENTRY_LEFT_RING_RIGHT -> Icons.Rounded.TurnRight
    IconType.LEFT_BACK, IconType.LEFT_TURN_AROUND, IconType.U_TURN_RIGHT, IconType.ENTRY_RING_UTURN,
    IconType.ENTRY_LEFTRINGU_TURN -> Icons.Rounded.UTurnLeft
    IconType.RIGHT_BACK -> Icons.Rounded.UTurnRight
    IconType.ENTER_ROUNDABOUT, IconType.OUT_ROUNDABOUT,
    IconType.ENTRY_RING_CONTINUE, IconType.ENTRY_LEFT_RING_CONTINUE, IconType.LEAVE_LEFT_RING -> Icons.Rounded.RoundaboutLeft
    IconType.ARRIVED_DESTINATION, IconType.ARRIVED_WAYPOINT -> Icons.Rounded.Flag
    IconType.STAIRCASE, IconType.BY_STAIR, IconType.LADDER -> Icons.Rounded.Stairs
    IconType.LIFT, IconType.BY_ELEVATOR -> Icons.Rounded.Elevator
    IconType.BY_ESCALATOR -> Icons.Rounded.Escalator
    IconType.STRAIGHT, IconType.SPECIAL_CONTINUE, IconType.WALK_ROAD, IconType.DEFAULT, IconType.NONE -> Icons.Rounded.Straight
    else -> Icons.AutoMirrored.Rounded.DirectionsWalk
}

private fun stepText(step: WalkStep): String {
    val road = step.road.takeUnless { it.isBlank() || it == "无名道路" }
    val action = turnText(step.icon)
    return if (road == null) "前行后$action" else "沿${road}前行后$action"
}

private fun turnLine(icon: Int, road: String): String {
    val turn = turnText(icon)
    val name = road.trim()
    if (name.isEmpty() || name == "无名道路" || icon == IconType.ARRIVED_DESTINATION) return turn
    return if (turn == "直行" || turn == "继续前行") "沿 $name 前行" else "$turn · $name"
}
