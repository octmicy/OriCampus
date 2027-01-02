package cn.edu.xyc.campus.ui

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import cn.edu.xyc.campus.R
import cn.edu.xyc.campus.data.local.HomePrefs
import cn.edu.xyc.campus.data.model.ThirdApp
import cn.edu.xyc.campus.data.remote.CredentialLauncher
import cn.edu.xyc.campus.data.remote.CredentialTarget
import cn.edu.xyc.campus.data.remote.ticketUrl

internal enum class AppDestination(val telemetryKind: String?) {
    GRADES("native"), ZONGCE("native"), FOOD("native"), STUDY(null),
    LIBRARY("portal"), PORTAL("portal"), LEAVE("tab"),
}

/** key 沿用首页偏好，portalName 沿用宫格排序和显隐；两者都不随显示文案变化。 */
internal data class AppEntry(
    val key: String,
    val portalName: String,
    @DrawableRes private val lightIcon: Int,
    @DrawableRes private val darkIcon: Int,
    val halo: Color,
    val destination: AppDestination = AppDestination.PORTAL,
    val label: String = portalName,
    val homeLabel: String = label,
) {
    @DrawableRes fun icon(dark: Boolean): Int = if (dark) darkIcon else lightIcon

    internal fun matchPortal(apps: List<ThirdApp>): ThirdApp? {
        val candidates = apps.filter { it.name == portalName && it.href.isNotBlank() }
        return candidates.firstOrNull { "xyoauthlogin" in it.href } ?: candidates.firstOrNull()
    }

    /** 只在点击后解析。电子证从不降级到通用门户匹配，普通应用也不携带电子证路由。 */
    suspend fun resolveWeb(
        cached: List<ThirdApp>,
        library: suspend () -> CredentialTarget?,
        refresh: suspend () -> List<ThirdApp>?,
    ): CredentialTarget? = when (destination) {
        AppDestination.LIBRARY -> library()
        AppDestination.PORTAL -> (matchPortal(cached) ?: matchPortal(refresh().orEmpty()))
            ?.let { CredentialTarget(label, it.ticketUrl()) }
        else -> null
    }
}

/** 共享图标和落地页，但首页勾选不跟随宫格拖拽、显隐或临时网络状态。 */
internal object AppCatalog {
    private val library = AppEntry(HomePrefs.ENTRY_LIBRARY, CredentialLauncher.LIBRARY_PORTAL_NAME,
        R.drawable.app_library, R.drawable.app_library_dark, Color(0xFF4CC38A), AppDestination.LIBRARY, "图书馆电子证", "电子证")
    private val leave = AppEntry(HomePrefs.ENTRY_LEAVE, "请假申请",
        R.drawable.nav_leave, R.drawable.nav_leave_dark, Color(0xFF3BBDD8), AppDestination.LEAVE)
    private val jwxt = AppEntry(HomePrefs.ENTRY_JWXT, "教务系统",
        R.drawable.app_jwxt, R.drawable.app_jwxt_dark, Color(0xFF6C8CFF))
    private val xg = AppEntry(HomePrefs.ENTRY_XG, "学工系统",
        R.drawable.app_xg, R.drawable.app_xg_dark, Color(0xFFFF6B9D))
    private val online = AppEntry(HomePrefs.ENTRY_ONLINE, "网络教学系统",
        R.drawable.app_online, R.drawable.app_online_dark, Color(0xFFA07BFF), homeLabel = "网络教学")
    val study = AppEntry("study", "学习足迹",
        R.drawable.app_study, R.drawable.app_study_dark, Color(0xFF3BBDD8), AppDestination.STUDY)
    private val grades = AppEntry("grades", "成绩查询",
        R.drawable.app_grades, R.drawable.app_grades_dark, Color(0xFFF2B705), AppDestination.GRADES)
    private val zongce = AppEntry("zongce", "综测计算",
        R.drawable.app_zongce, R.drawable.app_zongce_dark, Color(0xFF9B72CF), AppDestination.ZONGCE)
    val food = AppEntry("food", "今天吃什么",
        R.drawable.app_food, R.drawable.app_food_dark, Color(0xFFF2A03D), AppDestination.FOOD)
    private val career = AppEntry("career", "就业系统",
        R.drawable.app_career, R.drawable.app_career_dark, Color(0xFFFF9F43))
    private val graduate = AppEntry("graduate", "毕业生离校系统",
        R.drawable.app_graduate, R.drawable.app_graduate_dark, Color(0xFF9B72CF), homeLabel = "毕业离校")

    val home = listOf(library, leave, jwxt, xg, online, study, grades, zongce, food, career, graduate)
    val grid = listOf(grades, zongce, food, jwxt, library, study, career, graduate, xg, online)

    fun visibleHome(saved: Set<String>?): List<AppEntry> = home.filter { it.key in (saved ?: HomePrefs.DEFAULT_ENTRIES) }

    fun availableGrid(apps: List<ThirdApp>): List<AppEntry> = grid.filter {
        it.destination != AppDestination.PORTAL || it.matchPortal(apps) != null
    }
}
