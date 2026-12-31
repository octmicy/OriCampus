package cn.edu.xyc.campus.walk

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.xyc.campus.R
import cn.edu.xyc.campus.walk.ui.LocalWalkColors
import cn.edu.xyc.campus.walk.ui.PlaceBadge
import kotlin.math.roundToInt

@Composable
internal fun DemoMap(
    state: WalkUiState,
    trip: DemoTrip?,
    cue: Cue?,
    top: Float,
    bottom: Float,
    recenter: Int,
    onPan: () -> Unit,
    onSelect: (WalkPlace) -> Unit,
) {
    val c = LocalWalkColors.current
    val density = LocalDensity.current.density
    val image = ImageBitmap.imageResource(if (c.dark) R.drawable.walk_campus_dark else R.drawable.walk_campus_light)
    val guiding = state.phase == Phase.GUIDING
    val arrived = state.phase == Phase.ARRIVED
    val destination = state.destination
    val path = if (state.route != null && !arrived) trip?.points.orEmpty() else emptyList()
    val position = cue?.position ?: here
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds().background(if (c.dark) Color(0xFF19243B) else Color(0xFFEDF0EE))) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val viewport = Viewport(w, h, top, if (bottom > top) bottom else h, density)
        // Drop a gesture from the planning frame once a new route is actually ready to fit.
        val hasRoute = path.isNotEmpty()
        var moved by remember(state.requestId, hasRoute, guiding, arrived, recenter, w, h) { mutableStateOf<DemoCamera?>(null) }
        val camera = moved ?: when {
            guiding -> viewport.follow(position)
            path.isNotEmpty() -> viewport.fit(path)
            destination != null -> viewport.fit(listOf(pointOf(destination)))
            else -> viewport.fit(emptyList())
        }
        val current by rememberUpdatedState(camera)
        val pan by rememberUpdatedState(onPan)
        val canInteract = state.search == null
        val gestures = if (!canInteract) Modifier else Modifier.pointerInput(viewport, state.requestId, hasRoute, guiding, arrived, recenter) {
            detectTransformGestures { center, delta, zoom, _ ->
                moved = viewport.transform(moved ?: current, center.x, center.y, delta.x, delta.y, zoom)
                pan()
            }
        }
        Canvas(Modifier.fillMaxSize().then(gestures)) {
            drawImage(image, dstOffset = IntOffset((camera.left - 100 * camera.scale).roundToInt(),
                (camera.top - 100 * camera.scale).roundToInt()),
                dstSize = IntSize((590 * camera.scale).roundToInt(), (1044 * camera.scale).roundToInt()))
            if (path.isNotEmpty()) {
                val line = Path()
                path.forEachIndexed { index, point ->
                    if (index == 0) line.moveTo(camera.x(point), camera.y(point))
                    else line.lineTo(camera.x(point), camera.y(point))
                }
                fun stroke(width: Float) = Stroke(width * density, cap = StrokeCap.Round, join = StrokeJoin.Round)
                drawPath(line, Color.White, style = stroke(11f))
                drawPath(line, c.accent, style = stroke(7f))
            }
            if ((state.locationAvailable || state.origin != null) && !arrived) {
                val p = state.origin?.let(::pointOf) ?: position
                val center = Offset(camera.x(p), camera.y(p))
                val blue = Color(0xFF2373F6)
                val radius = (if (guiding) 15 else 9).dp.toPx()
                drawCircle(blue.copy(alpha = .14f), 25.dp.toPx(), center)
                drawCircle(Color.White, radius + 3.dp.toPx(), center)
                drawCircle(blue, radius, center)
            }
        }
        if (destination == null) {
            // Search distinguishes individual entrances; the overview has one label per building.
            remember { demoPlaces.distinctBy { it.name } }.forEach { place ->
                val point = pointOf(place)
                Column(Modifier.offset { IntOffset((camera.x(point) - 55.dp.toPx()).roundToInt(),
                    (camera.y(point) - 22.dp.toPx()).roundToInt()) }
                    .width(110.dp).heightIn(min = 54.dp).clickable(enabled = canInteract) { onSelect(place) },
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(7.dp))
                    PlaceBadge(place.kind, Modifier.size(30.dp).shadow(3.dp, CircleShape)
                        .background(Color.White, CircleShape).padding(2.dp))
                    MapLabel(place.name)
                }
            }
        } else {
            val p = pointOf(destination)
            Column(Modifier.offset { IntOffset((camera.x(p) - 72.dp.toPx()).roundToInt(),
                (camera.y(p) - 60.dp.toPx()).roundToInt()) }.width(144.dp).height(64.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                MapLabel(destination.name)
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.LocationOn, null, Modifier.size(45.dp), tint = Color.White)
                    Icon(Icons.Rounded.LocationOn, null, Modifier.size(39.dp), tint = c.accent)
                }
            }
        }
        if (guiding && cue != null) {
            Icon(Icons.Rounded.Navigation, "模拟位置", Modifier.offset {
                IntOffset((camera.x(position) - 11.dp.toPx()).roundToInt(), (camera.y(position) - 11.dp.toPx()).roundToInt())
            }.size(22.dp).rotate(cue.angle), tint = Color.White)
        }
    }
}

@Composable
private fun MapLabel(name: String) {
    val c = LocalWalkColors.current
    val style = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
    Box {
        Text(name, style = style.copy(drawStyle = Stroke(with(LocalDensity.current) { 3.dp.toPx() }, join = StrokeJoin.Round)),
            modifier = Modifier.clearAndSetSemantics {}, maxLines = 1, color = c.surface)
        Text(name, style = style, maxLines = 1, color = c.text)
    }
}
