package cn.edu.xyc.campus.ui.anim

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 全局动效常量与「减少动画」开关。
 *
 * 三条底线：
 * 1. 所有动画只改 alpha / translation / scale / rotation（走 graphicsLayer），不触发布局
 * 2. 时长和曲线只从这里取，别在页面里散落魔法数字
 * 3. 系统「移除动画」或用户手动关闭时，一律直出终态
 */
object Motion {

    const val FAST = 160
    const val STANDARD = 220
    const val SLOW = 320

    /** 轨道加载器一圈的时间 */
    const val ORBIT = 1100

    /** 导航选中光晕呼吸的一个来回 */
    const val GLOW = 1600

    val Ease: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** 运行时开关：MainActivity 启动时刷新，用户切换时立即改 */
    var reduce by mutableStateOf(false)
        private set

    fun refresh(context: Context) {
        reduce = MotionPrefs.shouldReduce(context)
    }

    fun setReduce(context: Context, value: Boolean) {
        MotionPrefs.setReduce(context, value)
        reduce = MotionPrefs.shouldReduce(context)
    }

    /** 包一层：减少动画时返回 0，交给调用方直接落终态 */
    fun duration(ms: Int): Int = if (reduce) 0 else ms
}

/**
 * 「减少动画」的持久化 + 系统无障碍设置。
 * 系统 Animation scale 为 0 时强制关闭，用户手动开关只在此基础上再做关闭。
 */
object MotionPrefs {

    private const val PREFS = "motion"
    private const val KEY_REDUCE = "reduce"

    fun shouldReduce(context: Context): Boolean {
        if (readFlag(context)) return true
        val scale = runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }.getOrDefault(1f)
        return scale == 0f
    }

    private fun readFlag(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_REDUCE, false)

    /** 用户当前显示的开关状态（含系统设置导致的强制关闭） */
    fun displayState(context: Context): Boolean = shouldReduce(context)

    fun setReduce(context: Context, value: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_REDUCE, value).apply()
    }
}