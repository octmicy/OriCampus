package cn.edu.xyc.campus.walk.survey

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.xyc.campus.ui.theme.OrbitTokens
import cn.edu.xyc.campus.walk.amap.*
import cn.edu.xyc.campus.walk.ui.LocalWalkColors
import cn.edu.xyc.campus.walk.ui.MapPrivacyDialog
import kotlinx.coroutines.delay

@Composable
internal fun SurveyMap(
    place: SurveyPlace, selection: SurveySelection, confirmed: Boolean, next: SurveyPlace?,
    onSelection: (SurveySelection) -> Unit,
    onExit: () -> Unit, onFailure: () -> Unit, onWithdraw: () -> Unit,
    onSkip: () -> Unit, onSave: (MapPoint, advance: Boolean) -> Unit,
) {
    val c = LocalWalkColors.current
    val density = LocalDensity.current
    var privacy by remember { mutableStateOf(false) }
    var satellite by rememberSaveable { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(false) }
    var slow by remember { mutableStateOf(false) }
    var viewport by remember { mutableStateOf(BrowseViewport()) }
    LaunchedEffect(loaded) { if (!loaded) { delay(12_000); slow = true } }
    LaunchedEffect(place.id, loaded) {
        if (loaded) selection.savable?.let { viewport = viewport.move(it, 18.5f) }
    }
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        val compact = maxHeight < 500.dp || density.fontScale > 1.4f
        val sheetHeight = maxHeight * (if (compact) .45f else .39f)
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.widthIn(max = 680.dp).fillMaxWidth().heightIn(min = 58.dp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onExit) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回清单", tint = c.text) }
                Column(Modifier.weight(1f)) {
                    Text(place.name, color = c.text, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                        maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis)
                    if (!compact) Text(buildString {
                        append(place.group)
                        if (place.rooms.isNotEmpty()) append(" · ${place.rooms.size} 个场地写法")
                        if (next != null) append(" · 下一个 ${next.name}")
                    }, color = c.secondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                TextButton(onClick = onSkip) { Text("跳过", color = c.accent) }
                IconButton(onClick = { privacy = true }) { Icon(Icons.Rounded.Shield, "地图隐私与权限", tint = c.secondary) }
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                MapSurface(c.dark, viewport.camera, selection.savable, c.accent.toArgb(), location = null,
                    logoBottom = with(density) { 10.dp.roundToPx() }, satellite = satellite, pickOnTap = true,
                    onSelect = { pin -> if (loaded && pin != null) onSelection(selection.pick(pin.point)) },
                    onGesture = {}, onLoaded = { loaded = true }, onFailure = onFailure)
                Row(Modifier.align(Alignment.TopEnd).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(onClick = { viewport = viewport.move(campusArea, CAMPUS_ZOOM) },
                        color = c.surface, shape = RoundedCornerShape(14.dp), shadowElevation = 3.dp) {
                        Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.School, "校园全图", tint = c.accent)
                        }
                    }
                    Surface(onClick = { satellite = !satellite }, color = c.surface,
                        shape = RoundedCornerShape(14.dp), shadowElevation = 3.dp) {
                        Row(Modifier.heightIn(min = 46.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Layers, null, Modifier.size(19.dp), tint = c.accent)
                            Text(if (satellite) " 标准图" else " 卫星图", color = c.text, fontSize = 14.sp)
                        }
                    }
                }
                if (!loaded) Surface(Modifier.align(Alignment.Center), color = c.surface, shape = RoundedCornerShape(14.dp)) {
                    if (slow) TextButton(onClick = onFailure) { Text("地图加载较慢，点此重试", color = c.accent) }
                    else Text("正在加载地图…", Modifier.padding(12.dp), color = c.text)
                }
            }
            Surface(color = c.surface, modifier = Modifier.fillMaxWidth().heightIn(max = sheetHeight)) {
                Box(contentAlignment = Alignment.Center) {
                    Column(Modifier.widthIn(max = 680.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = if (compact) 4.dp else 12.dp)) {
                        val point = selection.savable
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(when {
                                    selection.outside -> "选点超出校园周边，请重选"
                                    point == null -> "轻点或长按建筑物所在位置"
                                    selection.changed -> "已选点 · 再点地图可调整"
                                    confirmed -> "已标注 · 点地图可修改"
                                    else -> "预填待核对 · 点地图可调整"
                                }, color = c.text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                                if (!compact || point != null) Text(when {
                                    point != null -> "${point.coordinates()} · GCJ-02"
                                    place.group == "官网待辨认" -> "官网未能确定具体建筑，不确定可跳过。"
                                    else -> "一栋楼标一次即可，无需区分楼门。"
                                }, color = c.secondary, fontSize = 13.sp)
                            }
                            if (selection.changed || selection.outside) {
                                TextButton(onClick = { onSelection(selection.undo()) }) { Text("撤回", color = c.accent) }
                            } else if (point != null) {
                                IconButton(onClick = { viewport = viewport.move(point, 18.5f) }) {
                                    Icon(Icons.Rounded.CenterFocusStrong, "回到标记", tint = c.accent)
                                }
                            }
                        }
                        Spacer(Modifier.height(if (compact) 4.dp else 10.dp))
                        val enabled = loaded && point != null
                        val advance = next != null && !confirmed
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            if (advance) TextButton(enabled = enabled, onClick = { point?.let { onSave(it, false) } }) {
                                Text("只保存", color = if (enabled) c.accent else c.secondary)
                            }
                            Button(onClick = { point?.let { onSave(it, advance) } }, enabled = enabled,
                                modifier = Modifier.weight(1f).heightIn(min = 52.dp), shape = RoundedCornerShape(OrbitTokens.radiusButton),
                                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent,
                                    disabledContainerColor = c.soft, disabledContentColor = c.secondary)) {
                                Text(when { advance -> "保存并标下一个"; confirmed -> "保存修改"; else -> "确认并保存" }, fontSize = 16.sp)
                            }
                        }
                    }
                }
            }
        }
    }
    if (privacy) MapPrivacyDialog(onClose = { privacy = false }, onWithdraw = onWithdraw, survey = true)
}
