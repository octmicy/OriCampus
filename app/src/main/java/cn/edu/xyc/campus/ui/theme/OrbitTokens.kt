package cn.edu.xyc.campus.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import cn.edu.xyc.campus.data.local.ThemeStore
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 原点助手 2.0 设计令牌。
 *
 * 全站颜色/圆角/字号/间距从这里取，不再散落魔法数字。
 * 两套底色：深空（默认，深色模式）与晨光（浅色）。
 */
data class OrbitPalette(
    val bgTop: Color,
    val bgBottom: Color,
    val card: Color,
    val cardBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accentStart: Color,
    val accentEnd: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val ringTrack: Color,
    val isDark: Boolean,
)

val OrbitDark = OrbitPalette(
    bgTop = Color(0xFF1A2340),
    bgBottom = Color(0xFF080B14),
    card = Color(0x0DFFFFFF),
    cardBorder = Color(0x17FFFFFF),
    textPrimary = Color(0xFFE9EEFA),
    textSecondary = Color(0xFF8A93B2),
    accentStart = Color(0xFF6C8CFF),
    accentEnd = Color(0xFFA07BFF),
    success = Color(0xFF4CC38A),
    warning = Color(0xFFF2B705),
    danger = Color(0xFFFF6B9D),
    ringTrack = Color(0x14FFFFFF),
    isDark = true,
)

val OrbitLight = OrbitPalette(
    bgTop = Color(0xFFEFF4FF),
    bgBottom = Color(0xFFE3EBFB),
    card = Color(0xF7FFFFFF),
    cardBorder = Color(0xFFD8E2F5),
    textPrimary = Color(0xFF16233C),
    textSecondary = Color(0xFF5D6B87),
    accentStart = Color(0xFF6C8CFF),
    accentEnd = Color(0xFFA07BFF),
    success = Color(0xFF2FA76F),
    warning = Color(0xFFC98A00),
    danger = Color(0xFFE0457B),
    ringTrack = Color(0x1F1B2A4A),
    isDark = false,
)

internal fun OrbitPalette.withAccent(color: Color?): OrbitPalette {
    if (color == null) return this
    val accent = readableAccent(color, isDark)
    return copy(
        accentStart = accent,
        accentEnd = lerp(accent, if (isDark) Color.White else Color.Black, 0.20f),
        bgTop = lerp(bgTop, color, if (isDark) 0.15f else 0.10f),
        bgBottom = lerp(bgBottom, color, 0.045f),
        cardBorder = accent.copy(alpha = 0.20f),
    )
}

internal fun readableAccent(color: Color, dark: Boolean): Color {
    val target = if (dark) Color.White else Color.Black
    val opaque = color.copy(alpha = 1f)
    for (step in 0..20) {
        val candidate = lerp(opaque, target, step / 20f)
        if (if (dark) candidate.luminance() >= 0.36f else candidate.luminance() <= 0.17f) {
            return candidate
        }
    }
    return target
}

internal fun activeAccent(): Color? = ThemeStore.accent.value?.let { Color(it) }
    ?: ThemeStore.active.value?.colors?.get("primary")?.let {
        runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull()
    }

@Composable
fun rememberOrbitPalette(): OrbitPalette {
    val base = if (isAppDarkTheme()) OrbitDark else OrbitLight
    val accent = activeAccent()
    return androidx.compose.runtime.remember(base, accent) { base.withAccent(accent) }
}

object OrbitTokens {
    val radiusCard = 20.dp
    val radiusChip = 999.dp
    val radiusButton = 14.dp

    val gapCard = 12.dp
    val padCard = 16.dp
    val padScreen = 16.dp

    val titleSize = 22.sp
    val bodySize = 14.sp
    val captionSize = 11.sp
}