package com.checkersonly.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.checkersonly.core.AppTheme

data class CheckersPalette(
    val lightSquare: Color,
    val darkSquare: Color,
    val boardBorder: Color,
    val whitePieceFill: Color,
    val whitePieceRim: Color,
    val blackPieceFill: Color,
    val blackPieceRim: Color,
    val kingCrown: Color,
    val selectedHighlight: Color,
    val legalTargetDot: Color,
    val captureTargetRing: Color,
    val lastMoveTint: Color,
    val hintHighlight: Color
)

private val LightCheckersPalette = CheckersPalette(
    lightSquare = Color(0xFFFEF3C7),
    darkSquare = Color(0xFF92400E),
    boardBorder = Color(0xFF78350F),
    whitePieceFill = Color(0xFFF8FAFC),
    whitePieceRim = Color(0xFFCBD5E1),
    blackPieceFill = Color(0xFF1E293B),
    blackPieceRim = Color(0xFF475569),
    kingCrown = Color(0xFFF59E0B),
    selectedHighlight = Color(0x6638BDF8),
    legalTargetDot = Color(0xCC22C55E),
    captureTargetRing = Color(0xDDEF4444),
    lastMoveTint = Color(0x44FACC15),
    hintHighlight = Color(0x9938BDF8)
)

private val DarkCheckersPalette = CheckersPalette(
    lightSquare = Color(0xFF475569),
    darkSquare = Color(0xFF1E293B),
    boardBorder = Color(0xFF64748B),
    whitePieceFill = Color(0xFFF1F5F9),
    whitePieceRim = Color(0xFF94A3B8),
    blackPieceFill = Color(0xFF0F172A),
    blackPieceRim = Color(0xFF64748B),
    kingCrown = Color(0xFFFBBF24),
    selectedHighlight = Color(0x6638BDF8),
    legalTargetDot = Color(0xCC4ADE80),
    captureTargetRing = Color(0xDDF87171),
    lastMoveTint = Color(0x44FDE047),
    hintHighlight = Color(0x9938BDF8)
)

private val SepiaCheckersPalette = CheckersPalette(
    lightSquare = Color(0xFFF4E4C1),
    darkSquare = Color(0xFF7C4D2B),
    boardBorder = Color(0xFF5C371C),
    whitePieceFill = Color(0xFFFFFBF2),
    whitePieceRim = Color(0xFFD6C3A5),
    blackPieceFill = Color(0xFF2D1E14),
    blackPieceRim = Color(0xFF6B4C35),
    kingCrown = Color(0xFFD97706),
    selectedHighlight = Color(0x660EA5E9),
    legalTargetDot = Color(0xCC16A34A),
    captureTargetRing = Color(0xDDDC2626),
    lastMoveTint = Color(0x44EAB308),
    hintHighlight = Color(0x990EA5E9)
)

private val AmoledCheckersPalette = CheckersPalette(
    lightSquare = Color(0xFF262626),
    darkSquare = Color(0xFF0A0A0A),
    boardBorder = Color(0xFF404040),
    whitePieceFill = Color(0xFFF8FAFC),
    whitePieceRim = Color(0xFF94A3B8),
    blackPieceFill = Color(0xFF171717),
    blackPieceRim = Color(0xFF737373),
    kingCrown = Color(0xFFFBBF24),
    selectedHighlight = Color(0x6638BDF8),
    legalTargetDot = Color(0xCC4ADE80),
    captureTargetRing = Color(0xDDF87171),
    lastMoveTint = Color(0x44FDE047),
    hintHighlight = Color(0x9938BDF8)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF92400E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFEF3C7),
    onPrimaryContainer = Color(0xFF78350F),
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
    primary = Color(0xFFF59E0B),
    onPrimary = Color(0xFF1E1B18),
    primaryContainer = Color(0xFF78350F),
    onPrimaryContainer = Color(0xFFFEF3C7),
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
    primary = Color(0xFF7C4D2B),
    onPrimary = Color(0xFFFFFBF2),
    primaryContainer = Color(0xFFE7DAC2),
    onPrimaryContainer = Color(0xFF3B2F20),
    secondary = Color(0xFFB45309),
    onSecondary = Color.White,
    background = Color(0xFFF4ECD8),
    onBackground = Color(0xFF3B2F20),
    surface = Color(0xFFFBF5E6),
    onSurface = Color(0xFF3B2F20),
    surfaceVariant = Color(0xFFE7DAC2),
    onSurfaceVariant = Color(0xFF6B5A45)
)

private val AmoledColorScheme = darkColorScheme(
    primary = Color(0xFFFBBF24),
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF451A03),
    onPrimaryContainer = Color(0xFFFEF3C7),
    secondary = Color(0xFF38BDF8),
    onSecondary = Color(0xFF000000),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF8FAFC),
    surface = Color(0xFF0A0A0A),
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = Color(0xFF171717),
    onSurfaceVariant = Color(0xFFA3A3A3)
)

val LocalCheckersPalette = staticCompositionLocalOf { LightCheckersPalette }

@Composable
fun CheckersOnlyTheme(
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
        AppTheme.LIGHT -> LightColorScheme to LightCheckersPalette
        AppTheme.DARK -> DarkColorScheme to DarkCheckersPalette
        AppTheme.SEPIA -> SepiaColorScheme to SepiaCheckersPalette
        AppTheme.AMOLED -> AmoledColorScheme to AmoledCheckersPalette
        AppTheme.SYSTEM -> LightColorScheme to LightCheckersPalette
    }

    CompositionLocalProvider(LocalCheckersPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
