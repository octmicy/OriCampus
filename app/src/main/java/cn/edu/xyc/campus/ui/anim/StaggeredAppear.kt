package cn.edu.xyc.campus.ui.anim

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/**
 * 错峰入场：淡入 + 上浮 12dp。
 *
 * 只做首次进入（调用方保证只组合一次），index 决定延迟（每档 40ms，最多错 6 档）。
 * 关闭动效时直接是终态，不产生任何帧。
 */
@Composable
fun Modifier.staggeredAppear(index: Int): Modifier {
    if (Motion.reduce) return this

    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = Motion.STANDARD,
                delayMillis = index.coerceIn(0, 6) * 40,
                easing = Motion.Ease,
            ),
        )
    }

    val density = LocalDensity.current
    val offsetPx = with(density) { 12.dp.toPx() }
    return this.graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * offsetPx
    }
}