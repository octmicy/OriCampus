package cn.edu.xyc.campus.walk.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import cn.edu.xyc.campus.ui.anim.Motion
import cn.edu.xyc.campus.ui.theme.OrbitPalette
import cn.edu.xyc.campus.ui.theme.OrbitTokens
import cn.edu.xyc.campus.ui.theme.rememberOrbitPalette
import cn.edu.xyc.campus.walk.*

@Immutable
internal class WalkColors(val orbit: OrbitPalette) {
    val dark = orbit.isDark
    val surface = if (dark) Color(0xFF19233A) else Color.White
    val text = orbit.textPrimary
    val secondary = if (dark) Color(0xFFAAB7D2) else orbit.textSecondary
    val accent = contrastAccent(orbit.accentStart, dark)
    val onAccent = if (dark) Color(0xFF101830) else Color.White
    val soft = lerp(surface, accent, if (dark) .16f else .09f)
}

// A custom theme may use a very pale primary. Keep route text and controls legible.
private fun contrastAccent(color: Color, dark: Boolean): Color {
    val target = if (dark) Color.White else Color.Black
    val base = if (color == Color(0xFF6C8CFF)) {
        if (dark) Color(0xFF9AAEFF) else Color(0xFF4059DC)
    } else color
    for (step in 0..20) {
        val tint = lerp(base, target, step / 20f)
        if (if (dark) tint.luminance() > .34f else tint.luminance() < .18f) return tint
    }
    return target
}

internal val LocalWalkColors = staticCompositionLocalOf<WalkColors> { error("WalkScreen required") }

@Composable
internal fun WalkScreen(
    state: WalkUiState,
    onEvent: (WalkEvent) -> Unit,
    matches: (String, String?) -> List<WalkPlace>,
    guidance: Guidance?,
    following: Boolean,
    onRecenter: () -> Unit,
    onToggleTheme: () -> Unit,
    onTopEdge: (Float) -> Unit,
    onBottomEdge: (Float) -> Unit,
    palette: OrbitPalette = rememberOrbitPalette(),
    searchScope: SearchScope = SearchScope.CAMPUS,
    accessory: @Composable () -> Unit = {},
    browsePanel: @Composable () -> Unit = {},
    mapLayer: @Composable () -> Unit,
) {
    val colors = remember(palette) { WalkColors(palette) }
    val back = { onEvent(WalkEvent.Back) }
    BackHandler(onBack = back)
    CompositionLocalProvider(LocalWalkColors provides colors, LocalContentColor provides colors.text) {
        Box(Modifier.fillMaxSize()) {
            // Keep this call site stable when changing screens or opening the keyboard.
            mapLayer()
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = OrbitTokens.padScreen, vertical = 12.dp)) {
                val search = state.search
                if (search != null) {
                    PlaceSearch(search.origin, state, onEvent, matches, searchScope)
                } else {
                    Column(Modifier.align(Alignment.TopCenter).widthIn(max = 540.dp).fillMaxWidth()
                        .onGloballyPositioned { onTopEdge(it.positionInRoot().y + it.size.height) }) {
                        if (guidance != null) {
                            GuidanceBar(guidance)
                        } else {
                            BrowseBar(back, { onEvent(WalkEvent.Search()) }, onToggleTheme, searchScope)
                        }
                        Spacer(Modifier.height(8.dp))
                        accessory()
                    }
                    Column(
                        Modifier.align(Alignment.BottomCenter).widthIn(max = 540.dp).fillMaxWidth(),
                        horizontalAlignment = Alignment.End,
                    ) {
                        Surface(onClick = onRecenter, shape = androidx.compose.foundation.shape.CircleShape,
                            color = colors.surface, shadowElevation = 5.dp, modifier = Modifier.size(48.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.MyLocation, if (following) "回到我的位置" else "恢复跟随",
                                    tint = if (following) colors.accent else colors.text)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Box(Modifier.fillMaxWidth().onGloballyPositioned { onBottomEdge(it.positionInRoot().y) }) {
                            if (state.destination == null) {
                                browsePanel()
                            } else {
                                EnterPanel(key = state.phase == Phase.GUIDING) {
                                    if (guidance != null) GuidanceFooter(guidance, back)
                                    else RouteSheet(state, state.destination, onEvent)
                                }
                            }
                        }
                    }
                }
            }
        }
        if (state.confirmEnd) {
            AlertDialog(
                onDismissRequest = back, containerColor = colors.surface,
                title = { Text("结束导航？", color = colors.text) },
                text = { Text("结束后将返回路线预览。", color = colors.secondary) },
                dismissButton = { TextButton(onClick = back) { Text("继续导航", color = colors.accent) } },
                confirmButton = { TextButton(onClick = { onEvent(WalkEvent.End) }) { Text("结束导航", color = colors.text) } },
            )
        }
    }
}

@Composable
internal fun EnterPanel(key: Any, content: @Composable () -> Unit) {
    val ms = Motion.duration(Motion.STANDARD)
    val progress = remember(key) { Animatable(if (ms == 0) 1f else 0f) }
    LaunchedEffect(progress, ms) { progress.animateTo(1f, tween(ms, easing = Motion.Ease)) }
    Box(Modifier.graphicsLayer {
        alpha = progress.value
        translationY = 10.dp.toPx() * (1f - progress.value)
    }) { content() }
}
