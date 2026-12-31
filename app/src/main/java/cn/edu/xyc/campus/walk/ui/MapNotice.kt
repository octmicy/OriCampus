package cn.edu.xyc.campus.walk.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.xyc.campus.ui.theme.OrbitTokens
import cn.edu.xyc.campus.walk.WalkEvent
import cn.edu.xyc.campus.walk.WalkPlace
import cn.edu.xyc.campus.walk.WalkUiState
import cn.edu.xyc.campus.walk.places.Entrance
import cn.edu.xyc.campus.walk.places.LocalDirectory

internal enum class Notice { CONSENT, DECLINED, UNCONFIGURED, FAILED }

@Composable
internal fun MapNotice(
    mode: Notice,
    onPrimary: () -> Unit,
    onSecondary: () -> Unit,
    onWithdraw: (() -> Unit)? = null,
    onLocal: (() -> Unit)? = null,
    survey: Boolean = false,
) {
    val c = LocalWalkColors.current
    val title = when (mode) {
        Notice.CONSENT -> "校园地图"
        Notice.DECLINED -> "地图尚未开启"
        Notice.UNCONFIGURED -> "地图服务未配置"
        Notice.FAILED -> "暂时无法打开地图"
    }
    val action = when (mode) {
        Notice.CONSENT -> "同意并打开地图"
        Notice.DECLINED -> "重新查看隐私说明"
        Notice.UNCONFIGURED -> "返回"
        Notice.FAILED -> "重新加载"
    }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(c.orbit.bgTop, c.orbit.bgBottom)))
        .windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(OrbitTokens.padScreen)) {
            Surface(shape = RoundedCornerShape(OrbitTokens.radiusCard), color = c.surface, shadowElevation = 3.dp) {
                Column(Modifier.fillMaxWidth().padding(22.dp)) {
                    Box(Modifier.size(56.dp).background(c.soft, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Map, null, tint = c.accent, modifier = Modifier.size(30.dp))
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(title, color = c.text, fontSize = 25.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))
                    if (mode == Notice.CONSENT) PrivacyDetails(survey) else {
                        Text(when (mode) {
                            Notice.DECLINED -> "你可以随时重新查看说明并开启地图。这不会影响原点助手的其他功能。"
                            Notice.UNCONFIGURED -> "当前安装包没有配置高德 Android Key，请联系开发者。"
                            else -> "请检查网络连接后重试。如果问题持续，请联系开发者核对高德配置和设备兼容性。"
                        }, color = c.secondary, fontSize = 15.sp, lineHeight = 23.sp)
                    }
                    Spacer(Modifier.height(18.dp))
                    Button(onClick = onPrimary, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        shape = RoundedCornerShape(OrbitTokens.radiusButton),
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent)) {
                        Text(action, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                    if (onLocal != null) {
                        TextButton(onClick = onLocal, modifier = Modifier.fillMaxWidth()) {
                            Text("仅查看本地地点", color = c.accent)
                        }
                    }
                    if (onWithdraw != null) {
                        TextButton(onClick = onWithdraw, modifier = Modifier.fillMaxWidth()) {
                            Text("撤回同意", color = c.text)
                        }
                    }
                    if (mode != Notice.UNCONFIGURED) {
                        TextButton(onClick = onSecondary, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Text(if (mode == Notice.CONSENT) "不同意" else "返回", color = c.text)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun OfflinePlaces(entries: List<Entrance>, onClose: () -> Unit) {
    val c = LocalWalkColors.current
    val directory = remember(entries) { LocalDirectory(entries, emptyList()) }
    var details by remember { mutableStateOf<WalkPlace?>(null) }
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(OrbitTokens.padScreen)) {
        PlaceSearch(false, WalkUiState(locationAvailable = false), onEvent = { event ->
            if (event is WalkEvent.Select) details = event.place else onClose()
        }, matches = { query, _ -> directory.results(query) }, scope = SearchScope.OFFLINE)
    }
    details?.let { place ->
        AlertDialog(onDismissRequest = { details = null }, containerColor = c.surface,
            title = { Text(place.name, color = c.text) },
            text = { Text("${place.entrance}\n\n当前仅查看本地信息，未加载高德地图。", color = c.secondary) },
            confirmButton = { TextButton(onClick = { details = null }) { Text("返回列表", color = c.accent) } })
    }
}

@Composable
private fun PrivacyDetails(survey: Boolean) {
    val c = LocalWalkColors.current
    val uri = LocalUriHandler.current
    var linkFailed by remember { mutableStateOf(false) }
    Text(if (survey) "标注地点不需要定位权限。选择位置时加载高德底图，不会获取你的当前位置。"
        else "浏览校园不需要定位权限。只有点按定位按钮，才会申请前台权限并获取一次位置。",
        color = c.text, fontSize = 15.sp, lineHeight = 23.sp)
    Spacer(Modifier.height(14.dp))
    Text("地图展示和单次定位由北京高德图强科技有限公司的高德开放平台导航 SDK 合包（地图、定位）提供。" +
        "同意后，SDK 会联网并在本机收集 IP 地址、网络状态、设备标识符（如 OAID）、设备及系统参数、应用名称和版本等信息。" +
        "使用定位时还可能收集经纬度、卫星、周边 Wi-Fi、基站和传感器信息。",
        color = c.secondary, fontSize = 14.sp, lineHeight = 22.sp)
    Spacer(Modifier.height(8.dp))
    Text(if (survey) "地点与已确认的坐标保存在本机，只有主动导出才会写到你指定的文件。可在选点页右上角的隐私按钮撤回同意。"
        else "选点只保留到地图关闭，不会自动分享。可在地图左上方的「新余学院」菜单中撤回同意。",
        color = c.secondary, fontSize = 14.sp, lineHeight = 22.sp)
    TextButton(onClick = {
        linkFailed = runCatching { uri.openUri("https://lbs.amap.com/pages/privacy/") }.isFailure
    }, contentPadding = PaddingValues(horizontal = 0.dp)) {
        Text("《高德地图开放平台隐私权政策》", color = c.accent, fontSize = 14.sp)
    }
    if (linkFailed) Text("请用浏览器打开 https://lbs.amap.com/pages/privacy/", color = c.secondary)
}

@Composable
internal fun MapPrivacyDialog(onClose: () -> Unit, onWithdraw: () -> Unit, survey: Boolean = false) {
    val c = LocalWalkColors.current
    AlertDialog(onDismissRequest = onClose, containerColor = c.surface,
        title = { Text("地图隐私与权限", color = c.text) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { PrivacyDetails(survey) } },
        confirmButton = { TextButton(onClick = onClose) { Text("回到地图", color = c.accent) } },
        dismissButton = { TextButton(onClick = onWithdraw) { Text("撤回同意", color = c.text) } })
}
