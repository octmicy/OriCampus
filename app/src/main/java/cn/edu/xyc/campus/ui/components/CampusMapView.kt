package cn.edu.xyc.campus.ui.components

import android.content.Context
import android.graphics.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import cn.edu.xyc.campus.data.map.CampusPoi
import cn.edu.xyc.campus.data.map.MapLayer
import cn.edu.xyc.campus.data.map.WalkPlan
import cn.edu.xyc.campus.ui.theme.isAppDarkTheme
import com.amap.api.maps.*
import com.amap.api.maps.model.*

private val INK = 0xFF07594F.toInt()
private val ROUTE = 0xFF0C8768.toInt()
private val RING = 0xFF2C8B7B.toInt()
private val GOAL = 0xFFF0743C.toInt()

@Composable
internal fun CampusMapView(
    center: LatLng,
    places: List<CampusPoi>,
    selected: CampusPoi?,
    layer: MapLayer,
    plan: WalkPlan?,
    focus: LatLng?,
    position: LatLng?,
    recenter: Int,
    topPx: Int,
    bottomPx: Int,
    onSelect: (CampusPoi) -> Unit,
    onBlank: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val dark = isAppDarkTheme()
    val density = LocalDensity.current
    val pick by rememberUpdatedState(onSelect)
    val drop by rememberUpdatedState(onBlank)
    var size by remember { mutableStateOf(IntSize.Zero) }
    var loaded by remember { mutableStateOf(false) }
    var dot by remember { mutableStateOf<Marker?>(null) }
    val view = remember {
        TextureMapView(context, AMapOptions().camera(CameraPosition.fromLatLngZoom(center, 16.5f)))
            .apply { onCreate(null) }
    }
    val map = view.map

    DisposableEffect(view, lifecycle) {
        with(map.uiSettings) {
            isZoomControlsEnabled = false
            isScaleControlsEnabled = false
            isCompassEnabled = false
            isMyLocationButtonEnabled = false
            logoPosition = AMapOptions.LOGO_POSITION_BOTTOM_LEFT
        }
        map.setTouchPoiEnable(true)
        map.setOnMapLoadedListener { loaded = true }
        map.setOnPOIClickListener { poi -> pick(CampusPoi(poi.name, "高德地图标注", poi.coordinate)) }
        map.setOnMapLongClickListener { point -> pick(CampusPoi("手动选点", "地图长按位置", point)) }
        map.setOnMarkerClickListener { marker ->
            val poi = marker.getObject() as? CampusPoi
            poi?.let { pick(it) }
            poi != null
        }
        map.setOnMapClickListener { drop() }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) view.onResume()
            else if (event == Lifecycle.Event.ON_PAUSE) view.onPause()
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) view.onPause()
            dot?.remove()
            view.onDestroy()
        }
    }

    val tilt = if (layer == MapLayer.TILT) 50f else 0f
    val bearing = if (layer == MapLayer.TILT) 15f else 0f
    LaunchedEffect(layer, dark, loaded) {
        map.mapType = when (layer) {
            MapLayer.SATELLITE -> AMap.MAP_TYPE_SATELLITE
            else -> if (dark) AMap.MAP_TYPE_NIGHT else AMap.MAP_TYPE_NORMAL
        }
        map.showBuildings(layer != MapLayer.SATELLITE)
    }

    LaunchedEffect(center, plan, selected, places, focus, recenter, loaded, topPx, bottomPx, size, layer) {
        if (!loaded || size.width == 0 || size.height <= topPx + bottomPx) return@LaunchedEffect
        val gap = with(density) { 12.dp.roundToPx() }
        val logo = map.uiSettings.logoSize?.y ?: 0
        map.uiSettings.setLogoLeftMargin(gap)
        map.uiSettings.setLogoBottomMargin(
            (bottomPx + gap).coerceIn(0, (size.height - topPx - logo - gap).coerceAtLeast(0))
        )
        val inset = when {
            plan != null -> 24.dp
            layer == MapLayer.TILT -> 58.dp
            else -> 48.dp
        }
        val padX = with(density) { inset.roundToPx().coerceAtMost(size.width / 5) }
        val edge = with(density) { 24.dp.roundToPx() }
        val top = topPx + if (plan == null) edge * 2 else edge
        val bottom = bottomPx + edge
        if (size.height <= top + bottom) return@LaunchedEffect
        val camera = when {
            focus != null -> CameraPosition(focus, 18f, tilt, bearing)
            plan != null -> map.fitCamera(plan.line, padX, top, bottom, tilt, bearing)
            selected != null -> CameraPosition(selected.point, 18f, tilt, bearing)
            places.size > 1 -> map.fitCamera(places.map { it.point }, padX, top, bottom, tilt, bearing)
            else -> CameraPosition(places.singleOrNull()?.point ?: center, 16.5f, tilt, bearing)
        }
        map.animateCamera(CameraUpdateFactory.newCameraPosition(camera), 500L, null)
    }

    if (plan == null) {
        DisposableEffect(places, selected) {
            val labels = PlaceLabels(view, places, selected)
            map.addOnCameraChangeListener(labels)
            onDispose {
                map.removeOnCameraChangeListener(labels)
                labels.remove()
            }
        }
    } else {
        DisposableEffect(plan) {
            val width = with(density) { 5.dp.toPx() }
            val outline = map.addPolyline(
                PolylineOptions().addAll(plan.line).width(width * 1.9f).color(0xE6FFFFFF.toInt()).zIndex(4f)
            )
            val route = map.addPolyline(PolylineOptions().addAll(plan.line).width(width).color(ROUTE).zIndex(5f))
            val ends = listOf(plan.line.first(), plan.line.last()).mapIndexed { index, point ->
                val start = index == 0
                map.addMarker(
                    MarkerOptions().position(point).anchor(.5f, .5f).zIndex(6f)
                        .icon(dotIcon(context, if (start) ROUTE else GOAL, if (start) 6f else 7.5f, !start))
                )
            }
            onDispose {
                ends.forEach { it.remove() }
                route.remove()
                outline.remove()
            }
        }
    }

    val stepIcon = remember(context) { dotIcon(context, ROUTE, 6.5f, true) }
    LaunchedEffect(plan, position) {
        val target = position.takeIf { plan != null }
        if (target == null) {
            dot?.remove()
            dot = null
        } else {
            val marker = dot?.takeUnless { it.isRemoved } ?: map.addMarker(
                MarkerOptions().position(target).icon(stepIcon).anchor(.5f, .5f).zIndex(9f)
            ).also { dot = it }
            marker.position = target
        }
    }

    Box(modifier.onSizeChanged { size = it }) {
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
    }
}

private class PlaceLabels(
    private val view: TextureMapView,
    places: List<CampusPoi>,
    private val selected: CampusPoi?,
) : AMap.OnCameraChangeListener {
    private val map = view.map
    private val points = (listOfNotNull(selected) + places).distinctBy { it.point }
    private val pin = dotIcon(view.context, RING, 4.5f, false)
    private val icons = points.map { capsule(view.context, it.name, it == selected) }
    private val below = points.map { lazy { capsule(view.context, it.name, active = false, below = true) } }
    private val markers = points.mapIndexed { i, poi ->
        map.addMarker(
            MarkerOptions().position(poi.point).zIndex(if (poi == selected) 3f else 1f)
                .anchor(.5f, 1f).icon(icons[i])
        ).apply { setObject(poi) }
    }

    fun remove() = markers.forEach { it.remove() }

    override fun onCameraChange(camera: CameraPosition) = Unit

    override fun onCameraChangeFinish(camera: CameraPosition) {
        // 优先保留选中地点。相邻楼名上下错开，两边都放不下才缩成圆点。
        val occupied = mutableListOf<Rect>()
        val projection = map.projection
        val pixels = points.map { projection.toScreenLocation(it.point) }
        val order = points.indices.sortedBy { if (points[it] == selected) Int.MIN_VALUE else pixels[it].y }
        for (i in order) {
            val marker = markers[i]
            val p = pixels[i]
            val icon = icons[i]
            val half = icon.width / 2
            val box = Rect(p.x - half, p.y - icon.height, p.x + half, p.y)
            val anchor = when {
                points[i] == selected -> 1f
                box.left < 0 || box.right > view.width -> .5f
                occupied.none { Rect.intersects(it, box) } -> 1f
                else -> {
                    box.offset(0, icon.height)
                    if (occupied.none { Rect.intersects(it, box) }) 0f else .5f
                }
            }
            if (anchor != .5f) occupied.add(box)
            if (marker.anchorV != anchor) {
                marker.setAnchor(.5f, anchor)
                marker.setIcon(when (anchor) {
                    1f -> icon
                    0f -> below[i].value
                    else -> pin
                })
                marker.zIndex = if (anchor == .5f) 0f else 1f
            }
        }
    }
}

private fun AMap.fitCamera(
    points: List<LatLng>, padX: Int, padTop: Int, padBottom: Int, tilt: Float, bearing: Float,
): CameraPosition {
    val builder = LatLngBounds.builder()
    points.forEach { builder.include(it) }
    val bounds = builder.build()
    // 直接用目标俯仰角取景，避免收起地点时先回到平面再旋转。
    val fit = calculateZoomToSpanLevel(padX, padX, padTop, padBottom, bounds.southwest, bounds.northeast)
    return CameraPosition(fit.second, fit.first, tilt, bearing)
}

private fun Context.dip(value: Float) = resources.displayMetrics.density * value

private fun dotIcon(context: Context, color: Int, radiusDp: Float, hollow: Boolean): BitmapDescriptor {
    val radius = context.dip(radiusDp)
    val side = ((radius + context.dip(4.2f)) * 2f).toInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val center = side / 2f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        setShadowLayer(context.dip(2f), 0f, context.dip(1.4f), 0x33000000)
        this.color = Color.WHITE
    }
    canvas.drawCircle(center, center, radius + context.dip(2.2f), paint)
    paint.clearShadowLayer()
    paint.color = color
    canvas.drawCircle(center, center, radius, paint)
    if (hollow) {
        paint.color = Color.WHITE
        canvas.drawCircle(center, center, radius * 0.4f, paint)
    }
    return BitmapDescriptorFactory.fromBitmap(bitmap)
}

private fun capsule(context: Context, name: String, active: Boolean, below: Boolean = false): BitmapDescriptor {
    val label = when {
        name == "大学生创新实践中心" && !active -> "创新实践中心"
        name.length > 10 -> name.take(9) + "…"
        else -> name
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = context.dip(if (active) 13f else 12f)
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    val height = context.dip(if (active) 27f else 23f)
    val margin = context.dip(3f)
    val tip = context.dip(5f)
    val width = (paint.measureText(label) + context.dip(if (active) 20f else 14f)).coerceAtLeast(height)
    val bitmap = Bitmap.createBitmap(
        (width + margin * 2f).toInt(),
        (height + tip + margin * 2f).toInt(),
        Bitmap.Config.ARGB_8888,
    )
    val canvas = Canvas(bitmap)
    val top = margin + if (below) tip else 0f
    val body = RectF(margin, top, margin + width, top + height)
    val shape = Path().apply {
        addRoundRect(body, height / 2f, height / 2f, Path.Direction.CW)
        val edge = if (below) body.top else body.bottom
        val direction = if (below) -1f else 1f
        moveTo(body.centerX() - tip, edge - direction * context.dip(.5f))
        lineTo(body.centerX(), edge + direction * tip)
        lineTo(body.centerX() + tip, edge - direction * context.dip(.5f))
        close()
    }
    paint.style = Paint.Style.FILL
    paint.color = if (active) INK else Color.WHITE
    paint.setShadowLayer(context.dip(3f), 0f, context.dip(1.4f), 0x33000000)
    canvas.drawPath(shape, paint)
    paint.clearShadowLayer()
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = context.dip(1.4f)
    paint.color = if (active) Color.WHITE else RING
    canvas.drawPath(shape, paint)
    paint.style = Paint.Style.FILL
    paint.color = if (active) Color.WHITE else INK
    canvas.drawText(label, bitmap.width / 2f, body.centerY() - (paint.descent() + paint.ascent()) / 2f, paint)
    return BitmapDescriptorFactory.fromBitmap(bitmap)
}
