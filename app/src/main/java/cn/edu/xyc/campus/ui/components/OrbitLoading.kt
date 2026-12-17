package cn.edu.xyc.campus.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.edu.xyc.campus.ui.anim.Motion

/**
 * 轨道加载器：一圈细环 + 一颗沿轨道匀速跑的圆点。
 *
 * 比 CircularProgressIndicator 更贴合「轨道星球」这套图标语言，开销也更低：
 * 只在一个 Canvas 里画三笔，旋转走 rotate 变换，不触发布局。
 * 「减少动画」开启时只画静态轨道（圆点停在 12 点方向），不转。
 */
@Composable
fun OrbitLoading(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    color: Color = MaterialTheme.colorScheme.primary,
    trackAlpha: Float = 0.22f,
    strokeWidth: Dp = 2.dp,
) {
    val angle = if (Motion.reduce) {
        0f
    } else {
        val transition = rememberInfiniteTransition(label = "orbit")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(Motion.ORBIT, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "orbitAngle",
        )
        value
    }

    Canvas(modifier = modifier.size(size)) {
        val stroke = strokeWidth.toPx()
        val dotRadius = stroke * 1.9f
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        // 留出圆点的半径，避免贴边被裁
        val radius = (this.size.minDimension / 2f) - dotRadius

        drawCircle(
            color = color.copy(alpha = trackAlpha),
            radius = radius,
            center = center,
            style = Stroke(width = stroke),
        )
        drawCircle(
            color = color.copy(alpha = 0.55f),
            radius = stroke * 1.1f,
            center = center,
        )
        rotate(angle, pivot = center) {
            drawCircle(
                color = color,
                radius = dotRadius,
                center = Offset(center.x, center.y - radius),
            )
        }
    }
}