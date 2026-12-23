package cn.edu.xyc.campus.ui.screens

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import cn.edu.xyc.campus.BuildConfig
import cn.edu.xyc.campus.data.map.*
import cn.edu.xyc.campus.ui.components.CampusMapView
import cn.edu.xyc.campus.ui.theme.isAppDarkTheme

@Composable
internal fun CampusMapDialog(initialTerm: String = "", onDismiss: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext
    val prefs = remember { app.getSharedPreferences("campus_map", Context.MODE_PRIVATE) }
    var consent by remember { mutableStateOf(prefs.getBoolean("privacy_v1", false)) }
    var policy by remember { mutableStateOf(BuildConfig.HAS_AMAP_KEY && !consent) }
    val embedded = CampusPlaces.canEmbed(BuildConfig.HAS_AMAP_KEY, consent)
    val state = if (embedded) remember(initialTerm) { CampusExplorerState(app, initialTerm) } else null
    var ready by remember { mutableStateOf(false) }

    LaunchedEffect(embedded) {
        if (embedded) {
            AmapService.confirmPrivacy(app, true)
            ready = true
        }
    }
    LaunchedEffect(state, ready, state?.request) {
        if (ready && state != null) state.find()
    }
    fun back() {
        val trip = state?.walk
        when {
            trip?.picking == true -> trip.picking = false
            trip?.step != null -> trip.step = null
            trip != null -> state.endWalk()
            state?.selected != null -> state.clear()
            state != null && (state.term.isNotBlank() || state.text.isNotBlank()) -> state.search("")
            else -> onDismiss()
        }
    }
    Dialog(onDismissRequest = ::back, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
                if (state != null && ready) {
                    val colors = MaterialTheme.colorScheme
                    MaterialTheme(colorScheme = if (isAppDarkTheme()) colors else colors.copy(surface = Color.White)) {
                        CampusExplorer(state, ::back, onDismiss, { policy = true })
                    }
                } else if (!embedded) {
                    ExternalMap(initialTerm, onDismiss) { policy = true }
                }
            }
        }
        if (policy) {
            AlertDialog(
                onDismissRequest = { policy = false },
                title = { Text("使用高德校园地图") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Text("地图、搜索和步行导航由高德 SDK 提供。高德会处理设备和网络信息、地图操作、搜索词与路线起终点。课程入口只搜索楼栋。\n\n手选起点和模拟步行无需定位。主动选择我的位置并授权后，高德会使用位置信息、附近 Wi-Fi 和基站信息。实时导航会在导航期间更新位置。可在此撤回同意。")
                        TextButton(onClick = { AmapService.openWeb(context, Uri.parse(AmapService.POLICY)) }) {
                            Text("查看高德 SDK 隐私权政策")
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        prefs.edit().putBoolean("privacy_v1", true).apply()
                        consent = true
                        policy = false
                    }) { Text(if (consent) "知道了" else "同意并使用") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        if (consent) {
                            prefs.edit().remove("privacy_v1").apply()
                            ready = false
                            consent = false
                            AmapService.confirmPrivacy(app, false)
                        }
                        policy = false
                    }) { Text(if (consent) "撤回同意" else "仅外部搜索") }
                },
            )
        }
    }
}

@Composable
private fun ExternalMap(initial: String, close: () -> Unit, privacy: () -> Unit) {
    val context = LocalContext.current
    var text by remember { mutableStateOf(initial) }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = close) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回") }
            Text("校园地图", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (BuildConfig.HAS_AMAP_KEY) TextButton(onClick = privacy) { Text("地图隐私") }
        }
        Text("在高德客户端或网页里查找新余学院周边地点。搜索词会发送给高德。")
        OutlinedTextField(text, { text = it }, singleLine = true, label = { Text("楼栋或地点") }, modifier = Modifier.fillMaxWidth())
        MapCategories(text, emptyList(), { text = it }, {})
        Button(onClick = { AmapService.externalSearch(context, text) }) { Text("在高德搜索") }
    }
}

@Composable
private fun CampusExplorer(state: CampusExplorerState, back: () -> Unit, close: () -> Unit, privacy: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val keyboard = LocalFocusManager.current
    var layer by rememberSaveable { mutableStateOf(MapLayer.FLAT) }
    val trip = state.walk
    val active = trip?.takeUnless { it.picking }
    val locate = key(trip, state.picking) { rememberLocate(state::useLocation) }
    if (trip != null) {
        DisposableEffect(trip, lifecycle) {
            trip.open(context)
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_STOP && trip.mode == WalkMode.LIVE) {
                    trip.close()
                    state.endWalk()
                }
            }
            lifecycle.addObserver(observer)
            onDispose {
                lifecycle.removeObserver(observer)
                trip.close()
            }
        }
    }

    var top by remember { mutableIntStateOf(0) }
    var bottom by remember { mutableIntStateOf(0) }
    fun select(poi: CampusPoi) {
        keyboard.clearFocus()
        state.choose(poi)
    }
    fun search(value: String) {
        keyboard.clearFocus()
        state.search(value)
    }
    Box(Modifier.fillMaxSize()) {
        CampusMapView(
            center = state.center,
            places = state.places,
            selected = state.selected.takeUnless { state.picking },
            layer = layer,
            plan = active?.plan,
            focus = active?.focus,
            position = active?.progress?.position,
            recenter = state.recenter,
            topPx = top,
            bottomPx = bottom,
            onSelect = { if (active == null) select(it) },
            onBlank = {
                keyboard.clearFocus()
                if (active != null) active.step = null
                else if (!state.picking && state.selected != null) state.clear()
            },
            modifier = Modifier.fillMaxSize(),
        )
        Column(Modifier.fillMaxWidth().onSizeChanged { top = it.height }.padding(14.dp)) {
            if (active != null) {
                WalkHeader(active.from, active.to, active.mode, active.progress, back,
                    onChangeStart = {
                        active.picking = true
                        search("")
                    },
                    onSwap = { state.route(active.to, active.from) },
                )
            } else {
                MapSearch(state, ::search, ::select, if (state.picking) back else close, privacy)
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .onSizeChanged { bottom = it.height }.padding(horizontal = 14.dp, vertical = 12.dp)) {
            if (active != null) {
                val plan = active.plan
                val error = active.error
                when {
                    error != null -> MapMessage(error, { state.route(active.from, active.to) }) {
                        AmapService.walk(context, active.from, active.to)
                    }
                    plan == null -> RouteLoading()
                    else -> WalkFooter(
                        plan, active.mode, active.progress, active.step, active.fromLocation,
                        onStep = { active.step = it },
                        onDemo = { active.start(demo = true) },
                        onLive = { if (active.fromLocation) active.start(demo = false) else locate() },
                        onStop = { state.endWalk() },
                        onExternal = { AmapService.walk(context, active.from, active.to) },
                    )
                }
            } else {
                PlaceDock(state, layer, { layer = it }, ::select, locate, { search(state.term) }) {
                    val poi = state.selected ?: return@PlaceDock
                    keyboard.clearFocus()
                    state.route(state.defaultStart(poi), poi)
                }
            }
        }
    }
}
