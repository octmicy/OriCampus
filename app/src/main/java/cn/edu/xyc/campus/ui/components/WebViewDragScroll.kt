package cn.edu.xyc.campus.ui.components

import android.webkit.WebView
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Compose 侧驱动 WebView 纵向滚动的修正手柄。
 *
 * 实机诊断（请假页）：WebView 只收到 `ACTION_DOWN`，紧接着就是 `ACTION_CANCEL`，
 * **一个 MOVE 都收不到**；但网页本身是可滚的
 * （`documentElement.scrollHeight(927) > innerHeight(518)`，`window.scrollTo(0,240)` 生效）。
 * 也就是说 Compose 的 AndroidView 互操作在 DOWN 之后把后续事件取消了，
 * 原生滚动链路根本没机会跑起来 —— 表现就是「页面点得动，但滑不动」。
 *
 * 这里由 Compose 自己收集竖向拖动位移，直接驱动 `WebView.scrollBy`。
 * 用「期望位移 vs 实际 scrollY」对账：原生若已经滚过，就不重复滚，避免双倍速。
 * 触摸点没有超过 touchSlop 之前不消费事件，点击 / 输入框 / 长按都照常工作。
 */
fun Modifier.composeDragScroll(webView: WebView): Modifier = this.pointerInput(webView) {
    awaitPointerEventScope {
        while (true) {
            val down = awaitFirstDown(requireUnconsumed = false)
            val startY = down.position.y
            var dragging = false
            var baseScroll = 0
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                if (!dragging && abs(change.position.y - startY) > viewConfiguration.touchSlop) {
                    dragging = true
                    baseScroll = webView.scrollY
                }
                if (dragging) {
                    val expected = (baseScroll + (startY - change.position.y)).roundToInt()
                    val delta = expected - webView.scrollY
                    if (delta != 0 && webView.canScrollVertically(delta)) {
                        webView.scrollBy(0, delta)
                    }
                    change.consume()
                }
            }
        }
    }
}