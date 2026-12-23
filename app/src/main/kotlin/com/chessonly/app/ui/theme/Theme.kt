package com.chessonly.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.chessonly.core.AppTheme

data class ChessPalette(
    val lightSquare: Color,
    val darkSquare: Color,
    val boardBorder: Color,
    val coordTextLight: Color,
    val coordTextDark: Color,
    val whitePieceFill: Color,
    val whitePieceStroke: Color,
    val blackPieceFill: Color,
    val blackPieceStroke: Color,
    val selectedHighlight: Color,
    val legalTargetDot: Color,
    val captureTargetRing: Color,
    val lastMoveTint: Color,
    val checkHighlight: Color,
    val hintArrow: Color,
    val hintSourceTint: Color
)

private val LightChessPalette = ChessPalette(
    lightSquare = Color(0xFFF0D9B5),
    darkSquare = Color(0xFFB58863),
    boardBorder = Color(0xFF5D4037),
    coordTextLight = Color(0xFFB58863),
    coordTextDark = Color(0xFFF0D9B5),
    whitePieceFill = Color(0xFFFFFFFF),
    whitePieceStroke = Color(0xFF1E293B),
    blackPieceFill = Color(0xFF1E293B),
    blackPieceStroke = Color(0xFF0F172A),
    selectedHighlight = Color(0x8838BDF8),
    legalTargetDot = Color(0xAA16A34A),
    captureTargetRing = Color(0xCCDC2626),
    lastMoveTint = Color(0x66FACC15),
    checkHighlight = Color(0xAAEF4444),
    hintArrow = Color(0xDD0284C7),
    hintSourceTint = Color(0x550EA5E9)
)

private val DarkChessPalette = ChessPalette(
    lightSquare = Color(0xFF64748B),
    darkSquare = Color(0xFF334155),
    boardBorder = Color(0xFF475569),
    coordTextLight = Color(0xFF1E293B),
    coordTextDark = Color(0xFFCBD5E1),
    whitePieceFill = Color(0xFFF8FAFC),
    whitePieceStroke = Color(0xFF0F172A),
    blackPieceFill = Color(0xFF0F172A),
    blackPieceStroke = Color(0xFF94A3B8),
    selectedHighlight = Color(0x8838BDF8),
    legalTargetDot = Color(0xBB4ADE80),
    captureTargetRing = Color(0xDDF87171),
    lastMoveTint = Color(0x55FDE047),
    checkHighlight = Color(0xBBEF4444),
    hintArrow = Color(0xEE38BDF8),
    hintSourceTint = Color(0x5538BDF8)
)

private val SepiaChessPalette = ChessPalette(
    lightSquare = Color(0xFFF4E4C1),
    darkSquare = Color(0xFF9A6B43),
    boardBorder = Color(0xFF5C371C),
    coordTextLight = Color(0xFF7C4D2B),
    coordTextDark = Color(0xFFF4E4C1),
    whitePieceFill = Color(0xFFFFFBF2),
    whitePieceStroke = Color(0xFF3B2F20),
    blackPieceFill = Color(0xFF2D1E14),
    blackPieceStroke = Color(0xFF1A110B),
    selectedHighlight = Color(0x770EA5E9),
    legalTargetDot = Color(0xBB16A34A),
    captureTargetRing = Color(0xCCDC2626),
    lastMoveTint = Color(0x55EAB308),
    checkHighlight = Color(0xBBDC2626),
    hintArrow = Color(0xDD0284C7),
    hintSourceTint = Color(0x550284C7)
)

private val AmoledChessPalette = ChessPalette(
    lightSquare = Color(0xFF3A3A3A),
    darkSquare = Color(0xFF141414),
    boardBorder = Color(0xFF525252),
    coordTextLight = Color(0xFF141414),
    coordTextDark = Color(0xFFA3A3A3),
    whitePieceFill = Color(0xFFF8FAFC),
    whitePieceStroke = Color(0xFF0A0A0A),
    blackPieceFill = Color(0xFF050505),
    blackPieceStroke = Color(0xFFA3A3A3),
    selectedHighlight = Color(0x8838BDF8),
    legalTargetDot = Color(0xCC4ADE80),
    captureTargetRing = Color(0xDDF87171),
    lastMoveTint = Color(0x55FDE047),
    checkHighlight = Color(0xCCEF4444),
    hintArrow = Color(0xEE38BDF8),
    hintSourceTint = Color(0x5538BDF8)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF1E3A5F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = Color(0xFF0284C7),
    onSecondary = Color.White,
    background = Color(0xFFF8FAFC),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = Color(0xFF475569)
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF0F172A),
    primaryContainer = Color(0xFF1E3A8A),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFF38BDF8),
    onSecondary = Color(0xFF082F49),
    background = Color(0xFF0F172A),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF1E293B),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF334155),
    onSurfaceVariant = Color(0xFFCBD5E1)
)

private val SepiaColorScheme = lightColorScheme(
    primary = Color(0xFF5C371C),
    onPrimary = Color(0xFFFFFBF2),
    primaryContainer = Color(0xFFE7DAC2),
    onPrimaryContainer = Color(0xFF3B2F20),
    secondary = Color(0xFF0F766E),
    onSecondary = Color.White,
    background = Color(0xFFF4ECD8),
    onBackground = Color(0xFF3B2F20),
    surface = Color(0xFFFBF5E6),
    onSurface = Color(0xFF3B2F20),
    surfaceVariant = Color(0xFFE7DAC2),
    onSurfaceVariant = Color(0xFF6B5A45)
)

private val AmoledColorScheme = darkColorScheme(
    primary = Color(0xFF60A5FA),
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF172554),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFF38BDF8),
    onSecondary = Color.Black,
    background = Color.Black,
    onBackground = Color(0xFFF8FAFC),
    surface = Color(0xFF0A0A0A),
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = Color(0xFF171717),
    onSurfaceVariant = Color(0xFFA3A3A3)
)

val LocalChessPalette = staticCompositionLocalOf { LightChessPalette }

@Composable
fun ChessOnlyTheme(
    appTheme: AppTheme,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val effective = if (appTheme == AppTheme.SYSTEM) {
        if (systemDark) AppTheme.DARK else AppTheme.LIGHT
    } else {
        appTheme
    }

    val (colorScheme, palette) = when (effective) {
        AppTheme.LIGHT -> LightColorScheme to LightChessPalette
        AppTheme.DARK -> DarkColorScheme to DarkChessPalette
        AppTheme.SEPIA -> SepiaColorScheme to SepiaChessPalette
        AppTheme.AMOLED -> AmoledColorScheme to AmoledChessPalette
        AppTheme.SYSTEM -> LightColorScheme to LightChessPalette
    }

    CompositionLocalProvider(LocalChessPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
