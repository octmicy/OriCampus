package cn.edu.xyc.campus.walk

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.xyc.campus.data.local.ThemeStore
import cn.edu.xyc.campus.ui.anim.Motion
import cn.edu.xyc.campus.ui.theme.*
import cn.edu.xyc.campus.walk.ui.Guidance
import cn.edu.xyc.campus.walk.ui.LocalWalkColors
import cn.edu.xyc.campus.walk.ui.WalkScreen
import kotlinx.coroutines.delay

/** No intent payload, school account, map client, location permission or network is needed. */
class WalkPreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeStore.init(this)
        ThemeModeStore.init(this)
        Motion.refresh(this)
        setContent {
            var overrideDark by rememberSaveable { mutableStateOf<Boolean?>(null) }
            val dark = overrideDark ?: isAppDarkTheme()
            LaunchedEffect(dark) {
                val bars = if (dark) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            WalkPreview(dark, onToggleTheme = { overrideDark = !dark }, onClose = { finish() })
        }
    }
}

@Composable
private fun WalkPreview(dark: Boolean, onToggleTheme: () -> Unit, onClose: () -> Unit) {
    var state by remember { mutableStateOf(WalkUiState()) }
    var travelled by remember { mutableIntStateOf(0) }
    var recenter by remember { mutableIntStateOf(0) }
    var following by remember { mutableStateOf(true) }
    var top by remember { mutableFloatStateOf(0f) }
    var bottom by remember { mutableFloatStateOf(0f) }
    var yellow by remember { mutableStateOf(false) }
    val accent = if (yellow) Color(0xFFFFE273) else activeAccent()
    val palette = remember(dark, accent) { (if (dark) OrbitDark else OrbitLight).withAccent(accent) }
    val trip = remember(state.origin, state.destination) { state.destination?.let { demoTrip(state.origin, it) } }

    fun send(event: WalkEvent) {
        val transition = reduce(state, event)
        if (transition.state.requestId != state.requestId || transition.state.phase != state.phase) following = true
        state = transition.state
        for (command in transition.commands) when (command) {
            WalkCommand.Close -> onClose()
            WalkCommand.StartGps -> {
                // The real navigation adapter is intentionally absent in this source set.
                travelled = 0
                state = reduce(state, WalkEvent.Started).state
            }
        }
    }

    fun open(entry: WalkEntry, locationAvailable: Boolean = state.locationAvailable) {
        state = WalkUiState(requestId = state.requestId + 1, locationAvailable = locationAvailable)
        following = true
        if (entry is WalkEntry.Classroom) {
            val match = demoMatches(entry.building + entry.room).singleOrNull()
            if (match != null) send(WalkEvent.Select(match)) else send(WalkEvent.Search())
        }
    }

    val request = state.requestId
    LaunchedEffect(request) {
        if (state.phase == Phase.PLANNING && trip != null) {
            delay(520)
            send(WalkEvent.RouteReady(request, trip.meters, trip.seconds))
        }
    }
    val cue = if (state.phase == Phase.GUIDING) trip?.at(travelled) else null
    val guidance = if (cue != null && trip != null) {
        val left = trip.meters - travelled
        Guidance(cue.turn, cue.toTurn, left, (trip.seconds * left + 60 * trip.meters - 1) / (60 * trip.meters))
    } else null
    XycCampusTheme(darkTheme = dark) {
        WalkScreen(
            state = state, onEvent = ::send, matches = ::demoMatches, guidance = guidance,
            following = following, onRecenter = { recenter++; following = true }, onToggleTheme = onToggleTheme,
            onTopEdge = { top = it }, onBottomEdge = { bottom = it }, palette = palette,
            accessory = {
                if (cue != null && trip != null) {
                    SampleButton("模拟导航 · 下一步", advance = true) {
                        travelled = (travelled + cue.toTurn + 1).coerceAtMost(trip.meters)
                        if (travelled == trip.meters) send(WalkEvent.Arrived)
                    }
                } else {
                    SampleMenu(yellow) { choice ->
                        when (choice) {
                            Sample.BROWSE -> open(WalkEntry.Browse)
                            Sample.CLASS -> open(WalkEntry.Classroom("主楼", "A305"))
                            Sample.DENIED, Sample.FAIL -> {
                                open(WalkEntry.Classroom("主楼", "A305"), locationAvailable = true)
                                if (choice == Sample.DENIED) send(WalkEvent.LocationUnavailable)
                                else send(WalkEvent.RouteFailed(state.requestId))
                            }
                            Sample.COLOR -> yellow = !yellow
                        }
                    }
                }
            },
        ) {
            DemoMap(state, trip, cue, top, bottom, recenter,
                onPan = { following = false }, onSelect = { send(WalkEvent.Select(it)) })
        }
    }
}

private enum class Sample(val title: String) {
    CLASS("模拟课表 · 主楼 A305"), DENIED("定位被拒绝"), FAIL("步行算路失败"), COLOR("浅黄主色"), BROWSE("回到校园全图"),
}

@Composable
private fun SampleMenu(yellow: Boolean, onSelect: (Sample) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val c = LocalWalkColors.current
    Box {
        SampleButton("示例地图") { expanded = true }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }, containerColor = c.surface) {
            Sample.entries.forEach { item ->
                DropdownMenuItem(
                    text = { Text(if (yellow && item == Sample.COLOR) "恢复应用主色" else item.title, color = c.text) },
                    onClick = { expanded = false; onSelect(item) },
                )
            }
        }
    }
}

@Composable
private fun SampleButton(label: String, advance: Boolean = false, action: () -> Unit) {
    val c = LocalWalkColors.current
    Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
        Surface(onClick = action, shape = CircleShape, color = c.surface, shadowElevation = 3.dp) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, color = c.text, fontSize = 13.sp)
                Icon(if (advance) Icons.Rounded.SkipNext else Icons.Rounded.ExpandMore, null,
                    Modifier.padding(start = 4.dp).size(18.dp), tint = c.accent)
            }
        }
    }
}

@Preview(name = "地图 · 360dp", widthDp = 360, heightDp = 740, fontScale = 1.3f)
@Composable
private fun SmallWalkPreview() = WalkPreview(false, {}, {})

@Preview(name = "地图 · 夜间", widthDp = 390, heightDp = 844)
@Composable
private fun DarkWalkPreview() = WalkPreview(true, {}, {})
