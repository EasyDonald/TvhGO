package com.easydonald.tvhgo.ui.theme

import android.app.Activity
import android.graphics.drawable.ColorDrawable
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat

@Immutable
data class TvhColors(
    val isDark: Boolean,
    val bg: Color,
    val card: Color,
    val surfaceAlt: Color,
    val text: Color,
    val dim: Color,
    val accent: Color,
    val accentSoft: Color,
    val warn: Color,
    val warnSoft: Color,
    val success: Color,
    val successSoft: Color,
    val line: Color,
    val tabBg: Color,
    val rowA: Color,
    val rowB: Color,
    val labelBg: Color,
    val rulerBg: Color,
    val channelColors: List<Color>
)

/** 非绿色系 Material 3 蓝灰回退配色（Android < 12 或系统无动态取色时使用） */
private val FallbackDarkColorScheme = darkColorScheme(
    primary = Color(0xFF7CB3FF),
    onPrimary = Color(0xFF062E6F),
    primaryContainer = Color(0xFF1A3A63),
    onPrimaryContainer = Color(0xFFD6E6FF),
    secondary = Color(0xFF94A3B8),
    onSecondary = Color(0xFF0F172A),
    background = Color(0xFF0F1217),
    onBackground = Color(0xFFECEFF4),
    surface = Color(0xFF171B22),
    onSurface = Color(0xFFECEFF4),
    surfaceVariant = Color(0xFF212731),
    onSurfaceVariant = Color(0xFF96A0AE),
    outline = Color(0xFF2E3643),
    outlineVariant = Color(0xFF272E3A),
    error = Color(0xFFFF7A6B),
    onError = Color(0xFF3B0906)
)

private val FallbackLightColorScheme = lightColorScheme(
    primary = Color(0xFF1D63DC),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF0A2E6E),
    secondary = Color(0xFF475569),
    onSecondary = Color.White,
    background = Color(0xFFF2F5F9),
    onBackground = Color(0xFF111827),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111827),
    surfaceVariant = Color(0xFFE7ECF3),
    onSurfaceVariant = Color(0xFF5B6678),
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFD8E0EA),
    error = Color(0xFFDC2626),
    onError = Color.White
)

private val DarkChannelColors = listOf(
    Color(0xFF1D5BBF), Color(0xFF4F46B5), Color(0xFF7B3FA0),
    Color(0xFFA83268), Color(0xFF2C6E8F), Color(0xFFD46A1A),
    Color(0xFF3D52A0), Color(0xFF52637A), Color(0xFF2E7D6F)
)

private val LightChannelColors = listOf(
    Color(0xFF2563EB), Color(0xFF4F46E5), Color(0xFF7C3AED),
    Color(0xFFDB2777), Color(0xFF0284C7), Color(0xFFEA580C),
    Color(0xFF4338CA), Color(0xFF475569), Color(0xFF0D9488)
)

private fun tvhColorsFromScheme(scheme: ColorScheme, isDark: Boolean): TvhColors {
    val bg = scheme.background
    val card = if (isDark) scheme.surfaceContainerLow else scheme.surface
    val surfaceAlt = if (isDark) scheme.surfaceContainerHigh else scheme.surfaceContainerLow
    val accent = scheme.primary
    val warn = scheme.error
    val success = if (isDark) Color(0xFF5EC27F) else Color(0xFF2E7D4A)
    val line = scheme.outlineVariant
    val rowA = if (isDark) bg else scheme.surface
    val rowB = if (isDark) card else scheme.surfaceContainerLowest.let {
        if (it == scheme.surface) surfaceAlt.copy(alpha = 0.55f) else it
    }
    return TvhColors(
        isDark = isDark,
        bg = bg,
        card = card,
        surfaceAlt = surfaceAlt,
        text = scheme.onSurface,
        dim = scheme.onSurfaceVariant,
        accent = accent,
        accentSoft = accent.copy(alpha = if (isDark) 0.18f else 0.13f),
        warn = warn,
        warnSoft = warn.copy(alpha = if (isDark) 0.18f else 0.12f),
        success = success,
        successSoft = success.copy(alpha = if (isDark) 0.18f else 0.12f),
        line = line,
        tabBg = if (isDark) Color(0xFF0A0C10) else scheme.surface,
        rowA = rowA,
        rowB = rowB,
        labelBg = if (isDark) Color(0xFF0C0F14) else surfaceAlt,
        rulerBg = if (isDark) Color(0xFF090B0F) else scheme.surfaceContainer,
        channelColors = if (isDark) DarkChannelColors else LightChannelColors
    )
}

val LocalTvhColors = staticCompositionLocalOf {
    tvhColorsFromScheme(FallbackDarkColorScheme, isDark = true)
}

/**
 * TvhGO 主题容器：
 * - 支持跟随系统 / 深色 / 浅色（themeMode: 0=系统, 1=深色, 2=浅色）
 * - Android 12+ 自动启用原生 Material You 动态取色，跟随系统莫奈主题色
 * - Android < 12 使用克制的蓝灰 Material 3 配色
 */
@Composable
fun TvhTheme(
    themeMode: Int,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = themeMode == 1 || (themeMode == 0 && systemDark)
    val ctx = LocalContext.current
    val view = LocalView.current

    val m3Scheme = remember(useDark, dynamicColor, ctx) {
        when {
            dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                if (useDark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
            }
            useDark -> FallbackDarkColorScheme
            else -> FallbackLightColorScheme
        }
    }
    val colors = remember(m3Scheme, useDark) { tvhColorsFromScheme(m3Scheme, useDark) }

    SideEffect {
        val act = view.context as? Activity ?: return@SideEffect
        val win = act.window ?: return@SideEffect
        WindowCompat.setDecorFitsSystemWindows(win, false)
        win.setBackgroundDrawable(ColorDrawable(colors.bg.toArgb()))
        @Suppress("DEPRECATION")
        run {
            win.statusBarColor = android.graphics.Color.TRANSPARENT
            win.navigationBarColor = android.graphics.Color.TRANSPARENT
        }
        if (Build.VERSION.SDK_INT >= 29) {
            win.isNavigationBarContrastEnforced = false
        }
        val ctrl = WindowInsetsControllerCompat(win, win.decorView)
        ctrl.isAppearanceLightStatusBars = !useDark
        ctrl.isAppearanceLightNavigationBars = !useDark
    }

    CompositionLocalProvider(LocalTvhColors provides colors) {
        MaterialTheme(
            colorScheme = m3Scheme,
            content = content
        )
    }
}
