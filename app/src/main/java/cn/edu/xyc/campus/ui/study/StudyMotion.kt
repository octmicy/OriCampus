package cn.edu.xyc.campus.ui.study

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import cn.edu.xyc.campus.ui.anim.Motion
import cn.edu.xyc.campus.ui.anim.staggeredAppear
import kotlin.math.sign

@Composable
internal fun Modifier.studyEnter(first: Boolean, index: Int): Modifier = if (first) staggeredAppear(index) else this

/** 仅在绘制环、柱时读取；初次入场从零开始，后续数据变化从当前绘制值开始。 */
@Composable
internal fun studyFill(target: Float, first: Boolean): State<Float> {
    val reduce = Motion.reduce
    val fill = remember { Animatable(if (first && !reduce) 0f else target) }
    LaunchedEffect(target, reduce) {
        if (reduce) fill.snapTo(target)
        else if (fill.value != target) fill.animateTo(target, tween(Motion.SLOW, easing = Motion.Ease))
    }
    return if (reduce) rememberUpdatedState(target) else fill.asState()
}

/** 只移动新内容。旧页在切换当帧即移出组合，不保留第二套按钮或读屏节点。 */
@Composable
internal fun <T : Comparable<T>> Modifier.studySlide(destination: T): Modifier {
    var previous by remember { mutableStateOf(destination) }
    // 系统动画开关切换时只取终态，不再次使用上一次导航的方向。
    val direction = remember(destination, Motion.reduce) { destination.compareTo(previous).sign }
    SideEffect { previous = destination }
    if (Motion.reduce || direction == 0) return this
    val progress = remember(destination) { Animatable(0f) }
    LaunchedEffect(destination) { progress.animateTo(1f, tween(Motion.STANDARD, easing = Motion.Ease)) }
    return graphicsLayer {
        alpha = progress.value
        translationX = direction * 16.dp.toPx() * (1f - progress.value)
    }
}

@Composable
internal fun Modifier.studySelection(picked: Boolean): Modifier {
    val target = if (picked) 1.06f else 1f
    if (Motion.reduce) return graphicsLayer { scaleX = target; scaleY = target }
    val zoom by animateFloatAsState(target, tween(Motion.FAST, easing = Motion.Ease), label = "studyDate")
    return graphicsLayer { scaleX = zoom; scaleY = zoom }
}

@Composable
internal fun StudyTimerIcon(green: Color) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val phase by lifecycle.currentStateFlow.collectAsState()
    val halo = if (phase == Lifecycle.State.RESUMED && !Motion.reduce) {
        rememberInfiniteTransition(label = "studyClock").animateFloat(
            .11f, .22f, infiniteRepeatable(tween(Motion.GLOW / 2, easing = Motion.Ease), RepeatMode.Reverse),
            label = "clockHalo",
        )
    } else null
    StudyIcon(StudyArt.TIMER, Modifier.size(38.dp).drawBehind {
        drawCircle(green.copy(alpha = halo?.value ?: .15f))
    }.padding(4.dp))
}
