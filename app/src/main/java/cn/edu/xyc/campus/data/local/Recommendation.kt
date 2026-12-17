package cn.edu.xyc.campus.data.local

import android.content.Context

internal fun shouldRecommend(count: Int, muted: Boolean) =
    !muted && count > 0 && count % 50 == 0

internal object Recommendation {
    private fun prefs(context: Context) =
        context.getSharedPreferences("recommendation", Context.MODE_PRIVATE)

    fun recordVisit(context: Context): Boolean {
        val prefs = prefs(context)
        val count = prefs.getInt("visits", 0) + 1
        prefs.edit().putInt("visits", count).apply()
        return shouldRecommend(count, prefs.getBoolean("muted", false))
    }

    fun mute(context: Context) {
        prefs(context).edit().putBoolean("muted", true).apply()
    }
}
