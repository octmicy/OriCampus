package cn.edu.xyc.campus.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import cn.edu.xyc.campus.ui.anim.Motion
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * 首页头部的太空装饰：星点 + 轨道环 + 卫星。
 *
 * 全部画在 drawBehind 里，只影响绘制阶段，不参与布局、不产生子组合。
 * 减少动画时星点不闪、轨道不转，退化成一张静态星图。
 */
@Composable
fun rememberSpaceDecor(): SpaceDecor {
    val transition = rememberInfiniteTransition(label = "space")
    val starPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 6.28318f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart),
        label = "starPhase",
    )
    val orbitAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(42000, easing = LinearEasing), RepeatMode.Restart),
        label = "orbitAngle",
    )
    return if (Motion.reduce) SpaceDecor(0f, 0f, animated = false) else SpaceDecor(starPhase, orbitAngle, animated = true)
}

data class SpaceDecor(val starPhase: Float, val orbitAngle: Float, val animated: Boolean)

private const val STAR_COUNT = 52

/** 固定种子的星点，保证每次进首页位置一致，不会“跳星” */
private val STARS: List<Triple<Float, Float, Float>> = run {
    val r = Random(20261106)
    List(STAR_COUNT) {
        Triple(r.nextFloat(), r.nextFloat(), 0.6f + r.nextFloat() * 1.5f)
    }
}

fun DrawScope.drawStarField(phase: Float, color: Color) {
    STARS.forEachIndexed { i, (x, y, radius) ->
        val twinkle = 0.55f + 0.45f * sin(phase + i * 0.7f)
        drawCircle(
            color = color.copy(alpha = (0.52f * twinkle).coerceIn(0f, 1f)),
            radius = radius,
            center = Offset(x * size.width, y * size.height),
        )
    }
}

/** 右上角一圈轨道 + 一颗卫星，整体绕中心慢转 */
fun DrawScope.drawOrbit(angle: Float, color: Color) {
    val cx = size.width * 0.86f
    val cy = size.height * 0.16f
    val rx = size.width * 0.20f
    val ry = rx * 0.34f
    val center = Offset(cx, cy)

    rotate(-18f, pivot = center) {
        drawOval(
            color = color.copy(alpha = 0.34f),
            topLeft = Offset(cx - rx, cy - ry),
            size = Size(rx * 2, ry * 2),
            style = Stroke(width = 1.4f * density),
        )
    }
    rotate(angle - 18f, pivot = center) {
        drawCircle(
            color = color.copy(alpha = 0.85f),
            radius = 2.6f * density,
            center = Offset(cx + rx, cy),
        )
    }
}
/** 头部左上角的一团柔光，让渐变不至于太"平" */
fun DrawScope.drawHeaderGlow(color: Color) {
    val radius = size.width * 0.9f
    drawCircle(
        brush = androidx.compose.ui.graphics.Brush.radialGradient(
            colors = listOf(color.copy(alpha = 0.16f), Color.Transparent),
            center = Offset(size.width * 0.12f, size.height * 0.05f),
            radius = radius,
        ),
        radius = radius,
        center = Offset(size.width * 0.12f, size.height * 0.05f),
    )
}

/** 浅色主页背景：蓝/紫/青三团晨光星云，静态绘制，不碰布局 */
fun DrawScope.drawNebula(blue: Color, purple: Color, cyan: Color) {
    val blobs = listOf(
        Triple(Offset(size.width * 0.85f, size.height * 0.05f), size.width * 0.62f, blue.copy(alpha = 0.26f)),
        Triple(Offset(size.width * 0.06f, size.height * 0.38f), size.width * 0.55f, purple.copy(alpha = 0.20f)),
        Triple(Offset(size.width * 0.90f, size.height * 0.74f), size.width * 0.58f, cyan.copy(alpha = 0.18f)),
    )
    blobs.forEach { (center, radius, color) ->
        drawCircle(
            brush = androidx.compose.ui.graphics.Brush.radialGradient(
                colors = listOf(color, Color.Transparent),
                center = center,
                radius = radius,
            ),
            radius = radius,
            center = center,
        )
    }
}