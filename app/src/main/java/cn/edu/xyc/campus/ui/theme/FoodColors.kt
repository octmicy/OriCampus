package cn.edu.xyc.campus.ui.theme

import androidx.compose.ui.graphics.Color
import cn.edu.xyc.campus.data.local.FoodGroup

/**
 * 转盘皮肤。盘沿五组色是功能语义色（不随皮肤、不随主题包变），
 * 皮肤只决定盘面、指针、中心盘和结果卡的质感。
 *
 * 浅色 = 暖砂，深色 = 深瓷，跟随 isAppDarkTheme() 自动切换，不单独给用户开关。
 */
data class WheelSkin(
    val plateA: Color,
    val plateB: Color,
    val plateLine: Color,
    val gap: Color,
    val needle: Color,
    val glow: Color,
    val cardBg: Color,
    val cardBorder: Color,
    val hubBg: Color,
    val hubRing: Color,
    val hubNum: Color,
    val hubLabel: Color,
)

object FoodColors {

    private val NOODLE = Color(0xFFE8711A)
    private val RICE = Color(0xFF2E7D32)
    private val SNACK = Color(0xFF7B1FA2)
    private val FAST = Color(0xFFC62828)
    private val OTHER = Color(0xFF1565C0)

    private val NOODLE_DARK = Color(0xFFF08A3C)
    private val RICE_DARK = Color(0xFF4CAF50)
    private val SNACK_DARK = Color(0xFFA052C8)
    private val FAST_DARK = Color(0xFFE14B4B)
    private val OTHER_DARK = Color(0xFF4C8FE0)

    fun groupColor(group: FoodGroup, dark: Boolean): Color = if (dark) {
        when (group) {
            FoodGroup.NOODLE -> NOODLE_DARK
            FoodGroup.RICE -> RICE_DARK
            FoodGroup.SNACK -> SNACK_DARK
            FoodGroup.FAST -> FAST_DARK
            FoodGroup.OTHER -> OTHER_DARK
        }
    } else {
        when (group) {
            FoodGroup.NOODLE -> NOODLE
            FoodGroup.RICE -> RICE
            FoodGroup.SNACK -> SNACK
            FoodGroup.FAST -> FAST
            FoodGroup.OTHER -> OTHER
        }
    }

    /** 晨光盘：浅蓝白盘面 + 蓝紫指针（白天） */
    val warm = WheelSkin(
        plateA = Color(0xFFF6FAFF),
        plateB = Color(0xFFE8EFFC),
        plateLine = Color(0x33223355),
        gap = Color(0xFFDCE6F8),
        needle = Color(0xFF3B5BD9),
        glow = Color(0x406C8CFF),
        cardBg = Color(0xFFFFFEFF),
        cardBorder = Color(0xFFD8E2F5),
        hubBg = Color(0xFFEFF4FF),
        hubRing = Color(0xFF6C8CFF),
        hubNum = Color(0xFF16233C),
        hubLabel = Color(0xFF5D6B87),
    )

    /** 深空盘：深蓝盘面 + 蓝紫指针 + 星尘（夜间） */
    val ink = WheelSkin(
        plateA = Color(0xFF16203A),
        plateB = Color(0xFF1C2745),
        plateLine = Color(0x2EFFFFFF),
        gap = Color(0xFF0B1020),
        needle = Color(0xFF6C8CFF),
        glow = Color(0x4DA07BFF),
        cardBg = Color(0x14FFFFFF),
        cardBorder = Color(0x24FFFFFF),
        hubBg = Color(0xFF141C33),
        hubRing = Color(0xFF6C8CFF),
        hubNum = Color(0xFFE9EEFA),
        hubLabel = Color(0xFF8A93B2),
    )

    fun skin(dark: Boolean): WheelSkin = if (dark) ink else warm

    // 页面底色（主题包激活时由调用方改用 colorScheme.background）
    val warmPage = Color(0xFFEFF4FF)
    val inkPage = Color(0xFF0D1220)
}