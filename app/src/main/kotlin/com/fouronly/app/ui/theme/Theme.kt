package com.fouronly.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.fouronly.core.AppTheme

data class FourPalette(
    val boardFrame: Color,
    val boardFrameBorder: Color,
    val emptySlot: Color,
    val player1Disc: Color,
    val player1Rim: Color,
    val player2Disc: Color,
    val player2Rim: Color,
    val winningRing: Color,
    val hintColumnTint: Color
)

private val LightFourPalette = FourPalette(
    boardFrame = Color(0xFF1D4ED8),
    boardFrameBorder = Color(0xFF1E3A8A),
    emptySlot = Color(0xFFF1F5F9),
    player1Disc = Color(0xFFEF4444),
    player1Rim = Color(0xFFB91C1C),
    player2Disc = Color(0xFFFACC15),
    player2Rim = Color(0xFFCA8A04),
    winningRing = Color(0xFFFFFFFF),
    hintColumnTint = Color(0x44FFFFFF)
)

private val DarkFourPalette = FourPalette(
    boardFrame = Color(0xFF1E3A8A),
    boardFrameBorder = Color(0xFF3B82F6),
    emptySlot = Color(0xFF0F172A),
    player1Disc = Color(0xFFF87171),
    player1Rim = Color(0xFFDC2626),
    player2Disc = Color(0xFFFDE047),
    player2Rim = Color(0xFFCA8A04),
    winningRing = Color(0xFFFFFFFF),
    hintColumnTint = Color(0x33FFFFFF)
)

private val SepiaFourPalette = FourPalette(
    boardFrame = Color(0xFF3F5E78),
    boardFrameBorder = Color(0xFF2B4257),
    emptySlot = Color(0xFFF4ECD8),
    player1Disc = Color(0xFFC2410C),
    player1Rim = Color(0xFF9A3412),
    player2Disc = Color(0xFFEAB308),
    player2Rim = Color(0xFFA16207),
    winningRing = Color(0xFFFFFBF2),
    hintColumnTint = Color(0x38FFFBF2)
)

private val AmoledFourPalette = FourPalette(
    boardFrame = Color(0xFF172554),
    boardFrameBorder = Color(0xFF2563EB),
    emptySlot = Color(0xFF000000),
    player1Disc = Color(0xFFEF4444),
    player1Rim = Color(0xFF991B1B),
    player2Disc = Color(0xFFFACC15),
    player2Rim = Color(0xFFA16207),
    winningRing = Color(0xFFFFFFFF),
    hintColumnTint = Color(0x33FFFFFF)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF1D4ED8),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = Color(0xFFEF4444),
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
    secondary = Color(0xFFF87171),
    onSecondary = Color(0xFF450A0A),
    background = Color(0xFF0F172A),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF1E293B),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF334155),
    onSurfaceVariant = Color(0xFFCBD5E1)
)

private val SepiaColorScheme = lightColorScheme(
    primary = Color(0xFF3F5E78),
    onPrimary = Color(0xFFFFFBF2),
    primaryContainer = Color(0xFFE7DAC2),
    onPrimaryContainer = Color(0xFF3B2F20),
    secondary = Color(0xFFC2410C),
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
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF172554),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFFF87171),
    onSecondary = Color(0xFF000000),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF8FAFC),
    surface = Color(0xFF0A0A0A),
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = Color(0xFF171717),
    onSurfaceVariant = Color(0xFFA3A3A3)
)

val LocalFourPalette = staticCompositionLocalOf { LightFourPalette }

@Composable
fun FourOnlyTheme(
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
        AppTheme.LIGHT -> LightColorScheme to LightFourPalette
        AppTheme.DARK -> DarkColorScheme to DarkFourPalette
        AppTheme.SEPIA -> SepiaColorScheme to SepiaFourPalette
        AppTheme.AMOLED -> AmoledColorScheme to AmoledFourPalette
        AppTheme.SYSTEM -> LightColorScheme to LightFourPalette
    }

    CompositionLocalProvider(LocalFourPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
