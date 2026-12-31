package cn.edu.xyc.campus.walk.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.xyc.campus.ui.theme.OrbitTokens
import cn.edu.xyc.campus.walk.*

@Composable
internal fun RouteSheet(state: WalkUiState, place: WalkPlace, onEvent: (WalkEvent) -> Unit) {
    val c = LocalWalkColors.current
    val arrived = state.phase == Phase.ARRIVED
    Surface(shape = RoundedCornerShape(OrbitTokens.radiusCard), color = c.surface, shadowElevation = 8.dp) {
        Column(Modifier.fillMaxWidth().heightIn(max = 334.dp).verticalScroll(rememberScrollState())
            .padding(OrbitTokens.padCard)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (arrived) "已到达入口" else place.name, color = c.text, fontWeight = FontWeight.Bold,
                        fontSize = OrbitTokens.titleSize, lineHeight = 28.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(if (arrived) "${place.name} · ${place.description}" else place.description +
                        if (state.origin != null) " · 仅预览" else "",
                        color = c.secondary, fontSize = 13.sp, lineHeight = 19.sp)
                }
                IconButton(onClick = { onEvent(WalkEvent.Back) }) {
                    Icon(Icons.Rounded.Close, "关闭地点", tint = c.secondary)
                }
            }
            val route = state.route
            when {
                arrived -> Spacer(Modifier.height(12.dp))
                state.phase == Phase.PLANNING -> Row(Modifier.height(64.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = c.accent, strokeWidth = 2.dp)
                    Text("  正在规划步行路线…", color = c.secondary)
                }
                state.phase == Phase.NEED_ORIGIN || state.phase == Phase.FAILED -> {
                    Text(if (state.phase == Phase.FAILED) "暂时无法规划步行路线，可以重试或换个起点。"
                        else "无法获取当前位置。可以选择校内地点作为起点，先查看路线。",
                        modifier = Modifier.padding(top = 10.dp), color = c.secondary, fontSize = 14.sp)
                    TextButton(onClick = { onEvent(WalkEvent.Search(origin = true)) }) {
                        Text("选择起点", color = c.accent)
                    }
                }
                route != null -> {
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Rounded.DirectionsWalk, null, tint = c.accent, modifier = Modifier.size(22.dp))
                        Text(" 步行 ", fontSize = 14.sp, color = c.text)
                        Text("${route.minutes}", color = c.text, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                        Text(" 分钟", fontSize = 14.sp, color = c.text)
                        VerticalDivider(Modifier.padding(horizontal = 12.dp).height(18.dp), color = c.secondary.copy(alpha = .18f))
                        Text("${route.meters}", color = c.text, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                        Text(" 米", fontSize = 14.sp, color = c.text)
                    }
                    HorizontalDivider(color = c.secondary.copy(alpha = .15f))
                    TextButton(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp),
                        onClick = { onEvent(WalkEvent.Search(origin = true)) }) {
                        Icon(Icons.Rounded.RadioButtonUnchecked, null, Modifier.size(16.dp), c.accent)
                        Text("  起点  ", color = c.secondary, fontSize = 13.sp)
                        Text(state.origin?.name ?: "当前位置", Modifier.weight(1f),
                            color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                        Text("切换", color = c.accent)
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "更换起点", Modifier.size(18.dp), c.accent)
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
            val (label, action) = when {
                arrived -> "完成" to WalkEvent.Back
                state.phase == Phase.FAILED -> "重新规划" to WalkEvent.Retry
                state.phase == Phase.NEED_ORIGIN -> "使用我的位置" to WalkEvent.UseLocation
                state.phase == Phase.PLANNING -> "选择其他起点" to WalkEvent.Search(origin = true)
                state.origin != null -> "切回我的位置再规划" to WalkEvent.UseLocation
                state.phase == Phase.STARTING -> "正在启动…" to WalkEvent.StartTapped
                else -> "开始导航" to WalkEvent.StartTapped
            }
            // A finger held on a planning action must never release onto Start after a route arrives.
            key(action, state.requestId) {
                Button(onClick = { onEvent(action) },
                    enabled = action != WalkEvent.StartTapped || state.canStart,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                    shape = RoundedCornerShape(OrbitTokens.radiusButton)) {
                    if (action == WalkEvent.StartTapped) {
                        Icon(Icons.Rounded.NearMe, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(label, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                }
            }
        }
    }
}
