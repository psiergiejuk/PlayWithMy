package com.wordsonly.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.wordsonly.core.AppTheme

data class WordsPalette(
    val boardBackground: Color,
    val boardBorder: Color,
    val gridLine: Color,
    val letterColor: Color,
    val activeDragColor: Color,
    val hintHighlightColor: Color,
    val foundPillColors: List<Color>,
    val singleFoundColor: Color
)

private val LightWordsPalette = WordsPalette(
    boardBackground = Color(0xFFFFFFFF),
    boardBorder = Color(0xFFCBD5E1),
    gridLine = Color(0xFFE2E8F0),
    letterColor = Color(0xFF0F172A),
    activeDragColor = Color(0x660D9488),
    hintHighlightColor = Color(0x88F59E0B),
    foundPillColors = listOf(
        Color(0x550D9488),
        Color(0x553B82F6),
        Color(0x55EC4899),
        Color(0x55F97316),
        Color(0x558B5CF6),
        Color(0x5522C55E),
        Color(0x55EAB308),
        Color(0x5506B6D4)
    ),
    singleFoundColor = Color(0x550D9488)
)

private val DarkWordsPalette = WordsPalette(
    boardBackground = Color(0xFF1E293B),
    boardBorder = Color(0xFF475569),
    gridLine = Color(0xFF334155),
    letterColor = Color(0xFFF1F5F9),
    activeDragColor = Color(0x7714B8A6),
    hintHighlightColor = Color(0x99FBBF24),
    foundPillColors = listOf(
        Color(0x6614B8A6),
        Color(0x6660A5FA),
        Color(0x66F472B6),
        Color(0x66FB923C),
        Color(0x66A78BFA),
        Color(0x664ADE80),
        Color(0x66FACC15),
        Color(0x6622D3EE)
    ),
    singleFoundColor = Color(0x6614B8A6)
)

private val SepiaWordsPalette = WordsPalette(
    boardBackground = Color(0xFFFBF5E6),
    boardBorder = Color(0xFFCBBBA0),
    gridLine = Color(0xFFE7DAC2),
    letterColor = Color(0xFF3B2F20),
    activeDragColor = Color(0x66B45309),
    hintHighlightColor = Color(0x88D97706),
    foundPillColors = listOf(
        Color(0x550F766E),
        Color(0x55B45309),
        Color(0x55BE185D),
        Color(0x554D7C0F),
        Color(0x556D28D9),
        Color(0x551D4ED8),
        Color(0x55C2410C),
        Color(0x550369A1)
    ),
    singleFoundColor = Color(0x550F766E)
)

private val AmoledWordsPalette = WordsPalette(
    boardBackground = Color(0xFF0A0A0A),
    boardBorder = Color(0xFF262626),
    gridLine = Color(0xFF171717),
    letterColor = Color(0xFFF8FAFC),
    activeDragColor = Color(0x772DD4BF),
    hintHighlightColor = Color(0x99FBBF24),
    foundPillColors = listOf(
        Color(0x662DD4BF),
        Color(0x6660A5FA),
        Color(0x66F472B6),
        Color(0x66FB923C),
        Color(0x66A78BFA),
        Color(0x664ADE80),
        Color(0x66FACC15),
        Color(0x6622D3EE)
    ),
    singleFoundColor = Color(0x662DD4BF)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF0D9488),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCCFBF1),
    onPrimaryContainer = Color(0xFF134E4A),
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
    primary = Color(0xFF2DD4BF),
    onPrimary = Color(0xFF042F2E),
    primaryContainer = Color(0xFF115E59),
    onPrimaryContainer = Color(0xFFCCFBF1),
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
    primary = Color(0xFF0F766E),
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
    primary = Color(0xFF2DD4BF),
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF134E4A),
    onPrimaryContainer = Color(0xFFCCFBF1),
    secondary = Color(0xFF38BDF8),
    onSecondary = Color(0xFF000000),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF8FAFC),
    surface = Color(0xFF0A0A0A),
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = Color(0xFF171717),
    onSurfaceVariant = Color(0xFFA3A3A3)
)

val LocalWordsPalette = staticCompositionLocalOf { LightWordsPalette }

@Composable
fun WordsOnlyTheme(
    appTheme: AppTheme,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val effectiveTheme = if (appTheme == AppTheme.SYSTEM) {
        if (systemDark) AppTheme.DARK else AppTheme.LIGHT
    } else {
        appTheme
    }

    val (colorScheme, palette) = when (effectiveTheme) {
        AppTheme.LIGHT -> LightColorScheme to LightWordsPalette
        AppTheme.DARK -> DarkColorScheme to DarkWordsPalette
        AppTheme.SEPIA -> SepiaColorScheme to SepiaWordsPalette
        AppTheme.AMOLED -> AmoledColorScheme to AmoledWordsPalette
        AppTheme.SYSTEM -> LightColorScheme to LightWordsPalette
    }

    CompositionLocalProvider(LocalWordsPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
