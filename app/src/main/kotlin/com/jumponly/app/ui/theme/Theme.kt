package com.jumponly.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.jumponly.core.AppTheme

@Immutable
data class JumpPalette(
    val background: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val accentOn: Color,
    val cardBorder: Color,
    val miloPrimary: Color,
    val lumiPrimary: Color
)

private val LightJumpPalette = JumpPalette(
    background = Color(0xFFF0F9FF),
    surface = Color(0xFFFFFFFF),
    surfaceAlt = Color(0xFFE0F2FE),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF475569),
    accent = Color(0xFFEF4444),
    accentOn = Color(0xFFFFFFFF),
    cardBorder = Color(0xFFBAE6FD),
    miloPrimary = Color(0xFFEF4444),
    lumiPrimary = Color(0xFF16A34A)
)

private val DarkJumpPalette = JumpPalette(
    background = Color(0xFF0F172A),
    surface = Color(0xFF1E293B),
    surfaceAlt = Color(0xFF334155),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFF94A3B8),
    accent = Color(0xFFF97316),
    accentOn = Color(0xFFFFFFFF),
    cardBorder = Color(0xFF334155),
    miloPrimary = Color(0xFFF87171),
    lumiPrimary = Color(0xFF4ADE80)
)

private val SepiaJumpPalette = JumpPalette(
    background = Color(0xFFF6EFE2),
    surface = Color(0xFFFFFBF2),
    surfaceAlt = Color(0xFFEBDFCB),
    textPrimary = Color(0xFF2D241C),
    textSecondary = Color(0xFF6B5B4A),
    accent = Color(0xFFD97706),
    accentOn = Color(0xFFFFFFFF),
    cardBorder = Color(0xFFD6C3A5),
    miloPrimary = Color(0xFFDC2626),
    lumiPrimary = Color(0xFF15803D)
)

private val AmoledJumpPalette = JumpPalette(
    background = Color(0xFF000000),
    surface = Color(0xFF111111),
    surfaceAlt = Color(0xFF1F1F1F),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFA1A1AA),
    accent = Color(0xFFFB923C),
    accentOn = Color(0xFF000000),
    cardBorder = Color(0xFF27272A),
    miloPrimary = Color(0xFFF87171),
    lumiPrimary = Color(0xFF4ADE80)
)

val LocalJumpPalette = staticCompositionLocalOf { LightJumpPalette }

@Composable
fun JumpOnlyTheme(
    appTheme: AppTheme,
    content: @Composable () -> Unit
) {
    val useDark = when (appTheme) {
        AppTheme.SYSTEM -> isSystemInDarkTheme()
        AppTheme.DARK, AppTheme.AMOLED -> true
        AppTheme.LIGHT, AppTheme.SEPIA -> false
    }
    val palette = when (appTheme) {
        AppTheme.SYSTEM -> if (useDark) DarkJumpPalette else LightJumpPalette
        AppTheme.LIGHT -> LightJumpPalette
        AppTheme.DARK -> DarkJumpPalette
        AppTheme.SEPIA -> SepiaJumpPalette
        AppTheme.AMOLED -> AmoledJumpPalette
    }
    val colors = if (useDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.accentOn,
            background = palette.background,
            surface = palette.surface,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.accentOn,
            background = palette.background,
            surface = palette.surface,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary
        )
    }

    CompositionLocalProvider(LocalJumpPalette provides palette) {
        MaterialTheme(colorScheme = colors, content = content)
    }
}
