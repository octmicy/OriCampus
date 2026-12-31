package cn.edu.xyc.campus.walk

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import cn.edu.xyc.campus.BuildConfig
import cn.edu.xyc.campus.ui.theme.*
import cn.edu.xyc.campus.walk.amap.*
import cn.edu.xyc.campus.walk.places.CAMPUS_OVERVIEW
import cn.edu.xyc.campus.walk.places.Entrance
import cn.edu.xyc.campus.walk.places.LocalDirectory
import cn.edu.xyc.campus.walk.places.PlaceCatalog
import cn.edu.xyc.campus.walk.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
internal fun WalkDialog(entry: WalkEntry, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnClickOutside = false,
    )) { WalkHost(entry, onDismiss) }
}

@Composable
internal fun WalkHost(entry: WalkEntry, onDismiss: () -> Unit) {
    WalkTheme { toggle -> key(entry) { MapGate(onDismiss, onToggleTheme = toggle) } }
}

@Composable
internal fun WalkTheme(content: @Composable (toggleTheme: () -> Unit) -> Unit) {
    var overrideDark by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val dark = overrideDark ?: isAppDarkTheme()
    val accent = activeAccent()
    val palette = remember(dark, accent) { (if (dark) OrbitDark else OrbitLight).withAccent(accent) }
    val colors = remember(palette) { WalkColors(palette) }
    MapSystemBars(dark)
    XycCampusTheme(darkTheme = dark) {
        CompositionLocalProvider(LocalWalkColors provides colors) {
            Surface(Modifier.fillMaxSize(), color = palette.bgTop) {
                content { overrideDark = !dark }
            }
        }
    }
}

@Composable
private fun MapSystemBars(dark: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, dark) {
        val window = (view.parent as? DialogWindowProvider)?.window ?: generateSequence(view.context) {
            (it as? ContextWrapper)?.baseContext
        }.filterIsInstance<Activity>().firstOrNull()?.window
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        val oldStatus = bars?.isAppearanceLightStatusBars
        val oldNav = bars?.isAppearanceLightNavigationBars
        bars?.isAppearanceLightStatusBars = !dark
        bars?.isAppearanceLightNavigationBars = !dark
        onDispose {
            if (oldStatus != null) bars.isAppearanceLightStatusBars = oldStatus
            if (oldNav != null) bars.isAppearanceLightNavigationBars = oldNav
        }
    }
}

private const val CONSENT = "map_location_v1"

@Composable
private fun MapGate(onExit: () -> Unit, onToggleTheme: () -> Unit) {
    val app = LocalContext.current.applicationContext
    // Keep review drafts outside the SDK subtree, including on retry and consent withdrawal.
    val selection = remember { mutableStateOf(emptyList<MapPin>()) }
    val clipboard = LocalClipboardManager.current
    var leaving by remember { mutableStateOf(false) }
    val draftCount = selection.value.count { it.draftGate != null }
    val onDismiss: () -> Unit = { if (draftCount > 0) leaving = true else onExit() }
    fun copyReview() {
        clipboard.setText(AnnotatedString(reviewText(selection.value)))
        if (Build.VERSION.SDK_INT < 33) Toast.makeText(app, "已复制 $draftCount 个待核对入口", Toast.LENGTH_SHORT).show()
    }
    if (leaving) LeaveReviewDialog(draftCount, onStay = { leaving = false }, onLeave = onExit,
        onCopyAndLeave = { copyReview(); onExit() })
    val catalog by produceState<Result<PlaceCatalog>?>(null, app) { value = PlaceCatalog.load(app.assets) }
    val entries = catalog?.getOrNull()?.entries.orEmpty()
    var offline by remember { mutableStateOf(false) }
    BackHandler(onBack = onDismiss)
    if (offline) {
        OfflinePlaces(entries, onClose = { offline = false })
    } else {
        MapAccessFrame(onDismiss, onLocal = { offline = true }, onWithdrawn = {
            selection.value = selection.value.filter { it.draftGate != null }
        }) { fail, withdraw ->
            CampusBrowser(entries, catalog?.isFailure == true, selection, ::copyReview, onDismiss, onToggleTheme,
                onFailure = fail, onWithdraw = withdraw)
        }
    }
}

/** Both the in-app browser and the walk-only picker must pass the same gate before mounting the SDK. */
@Composable
internal fun MapAccessFrame(
    onDismiss: () -> Unit,
    onLocal: () -> Unit,
    onWithdrawn: () -> Unit = {},
    survey: Boolean = false,
    content: @Composable (onFailure: () -> Unit, onWithdraw: () -> Unit) -> Unit,
) {
    val app = LocalContext.current.applicationContext
    val prefs by produceState<SharedPreferences?>(null, app) {
        value = withContext(Dispatchers.IO) {
            app.getSharedPreferences("walk_privacy", Context.MODE_PRIVATE).also { it.contains(CONSENT) }
        }
    }
    val store = prefs ?: return
    var consent by remember(store) { mutableStateOf(store.getBoolean(CONSENT, false)) }
    var declined by rememberSaveable { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    fun consentToMap(value: Boolean) {
        store.edit().putBoolean(CONSENT, value).apply()
        consent = value
        declined = !value
        failed = false
        if (!value) {
            onWithdrawn()
            withdrawMapPrivacy(app)
        }
    }
    when (mapAccess(BuildConfig.HAS_AMAP_KEY, consent)) {
        Access.UNCONFIGURED -> MapNotice(Notice.UNCONFIGURED, onDismiss, onDismiss, onLocal = onLocal)
        Access.NEED_CONSENT -> if (declined) {
            MapNotice(Notice.DECLINED, onPrimary = { declined = false }, onSecondary = onDismiss, onLocal = onLocal)
        } else {
            MapNotice(Notice.CONSENT, onPrimary = { consentToMap(true) }, onSecondary = { declined = true }, survey = survey)
        }
        Access.ALLOWED -> if (failed) {
            MapNotice(Notice.FAILED, onPrimary = { failed = false }, onSecondary = onDismiss,
                onWithdraw = { consentToMap(false) }, onLocal = onLocal)
        } else {
            content({ failed = true }, { consentToMap(false) })
        }
    }
}

@Composable
private fun CampusBrowser(
    entries: List<Entrance>,
    catalogFailed: Boolean,
    selection: MutableState<List<MapPin>>,
    copyReview: () -> Unit,
    onDismiss: () -> Unit,
    onToggleTheme: () -> Unit,
    onFailure: () -> Unit,
    onWithdraw: () -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalWalkColors.current
    var state by remember { mutableStateOf(WalkUiState(locationAvailable = false)) }
    var viewport by remember { mutableStateOf(BrowseViewport()) }
    var pins by selection
    val directory = remember(entries, pins) { LocalDirectory(entries, pins) }
    var editing by remember { mutableStateOf<MapPin?>(null) }
    var selected by remember { mutableStateOf<MapPin?>(null) }
    var privacy by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(false) }
    var slow by remember { mutableStateOf(false) }
    var height by remember { mutableIntStateOf(0) }
    var bottomEdge by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val inset = WindowInsets.safeDrawing.getBottom(density)
    val panel = if (selected != null && state.search == null && bottomEdge > 0) height - bottomEdge else 0
    val margin = maxOf(inset, panel) + with(density) { 10.dp.roundToPx() }

    fun message(text: String) { Toast.makeText(context, text, Toast.LENGTH_SHORT).show() }
    fun home() {
        selected = null
        viewport = viewport.move(campusArea, CAMPUS_ZOOM)
    }
    fun pick(pin: MapPin?, zoom: Float? = null) {
        selected = pin
        if (pin == null) {
            viewport = viewport.userMoved()
        } else {
            pins = rememberPin(pins, pin)
            viewport = viewport.move(pin.point, zoom)
        }
    }
    fun send(event: WalkEvent) {
        when {
            event is WalkEvent.Select -> {
                state = state.copy(search = null)
                if (event.place.id == CAMPUS_OVERVIEW) home()
                else directory.pin(event.place.id)?.let { pick(it, 18f) }
            }
            event == WalkEvent.Back && state.search == null && selected != null -> pick(null)
            else -> {
                if (event is WalkEvent.Search) viewport = viewport.userMoved()
                val transition = reduce(state, event)
                state = transition.state
                if (WalkCommand.Close in transition.commands) onDismiss()
            }
        }
    }
    val locate = rememberLocateOnce(onLocated = { point, accuracy ->
        if (viewport.centerOnFix) selected = null
        viewport = viewport.receive(LocationFix(point, accuracy))
    }, onMessage = ::message)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) viewport = viewport.copy(fix = null, centerOnFix = false)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(loaded) {
        if (!loaded) {
            delay(12_000)
            slow = true
        }
    }
    Box(Modifier.fillMaxSize().onSizeChanged { height = it.height }) {
        WalkScreen(
            state = state, onEvent = ::send, matches = { query, _ -> directory.results(query) },
            searchScope = SearchScope.LOCAL, guidance = null, following = true,
            onRecenter = { viewport = viewport.requestFix(); locate() }, onToggleTheme = onToggleTheme,
            onTopEdge = {}, onBottomEdge = { bottomEdge = it.toInt() }, palette = colors.orbit,
            accessory = {
                CampusMenu(
                    draftCount = pins.count { it.draftGate != null }, onCopy = copyReview, onCampus = ::home,
                    onHelp = { message("放大后长按入口旁的人行道，点「标注入口」填写楼名和门名") },
                    onPrivacy = { privacy = true },
                )
                if (catalogFailed) {
                    Surface(color = colors.surface) { Text("校内地点库加载失败，仍可在地图上选点", Modifier.padding(12.dp)) }
                }
                if (slow && !loaded) {
                    Spacer(Modifier.height(8.dp))
                    Surface(onClick = onFailure, color = colors.surface) {
                        Text("底图加载较慢，点此检查并重试", Modifier.padding(12.dp), color = colors.text)
                    }
                }
            },
            browsePanel = {
                selected?.let { pin ->
                    EnterPanel(pin.id) {
                        PinSheet(pin, onClose = { pick(null) }, onCopied = {
                            if (Build.VERSION.SDK_INT < 33) message(if (pin.draftGate == null) "已复制经度、纬度（GCJ-02）" else "已复制入口标注")
                        }, onEdit = { editing = pin }, onZoom = {
                            selected = null
                            viewport = viewport.move(pin.point, 18.5f)
                            message("长按实际入口旁的人行道选点")
                        })
                    }
                }
            },
        ) {
            MapSurface(colors.dark, viewport.camera, selected?.point, colors.accent.toArgb(), viewport.fix, margin,
                onSelect = { pin ->
                    if (state.search != null) send(WalkEvent.Back)
                    else pick(pin?.let { directory.pin(it.id)?.takeIf { old -> old.draftGate != null } ?: it })
                },
                onGesture = { viewport = viewport.userMoved() },
                onLoaded = { loaded = true }, onFailure = onFailure)
        }
        editing?.let { pin ->
            EntranceEditor(pin, onSave = { draft ->
                editing = null
                selected = draft
                pins = rememberPin(pins, draft)
            }, onRemove = {
                editing = null
                pins = pins.filterNot { it.id == pin.id }
                selected = null
            }, onClose = { editing = null })
        }
        if (privacy) MapPrivacyDialog(onClose = { privacy = false }, onWithdraw = onWithdraw)
    }
}
