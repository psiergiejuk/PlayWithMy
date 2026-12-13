package com.sudokuonly.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.sudokuonly.core.model.AppTheme

@Immutable
data class SudokuBoardColors(
    val boardBackground: Color,
    val selectedCell: Color,
    val relatedCell: Color,
    val sameNumberCell: Color,
    val errorCell: Color,
    val hintCell: Color,
    val hintRelatedCell: Color,
    val givenText: Color,
    val userText: Color,
    val errorText: Color,
    val notesText: Color,
    val thinGridLine: Color,
    val thickGridLine: Color,
)

private val LightBoardColors = SudokuBoardColors(
    boardBackground = Color(0xFFFFFFFF),
    selectedCell = Color(0xFFBBDEFB),
    relatedCell = Color(0xFFEAF2FA),
    sameNumberCell = Color(0xFFC5CAE9),
    errorCell = Color(0xFFFFCDD2),
    hintCell = Color(0xFFC8E6C9),
    hintRelatedCell = Color(0xFFE8F5E9),
    givenText = Color(0xFF111827),
    userText = Color(0xFF1D4ED8),
    errorText = Color(0xFFB91C1C),
    notesText = Color(0xFF4B5563),
    thinGridLine = Color(0xFFCBD5E1),
    thickGridLine = Color(0xFF1E293B),
)

private val DarkBoardColors = SudokuBoardColors(
    boardBackground = Color(0xFF1E2430),
    selectedCell = Color(0xFF2B4C7E),
    relatedCell = Color(0xFF263040),
    sameNumberCell = Color(0xFF334155),
    errorCell = Color(0xFF5C2126),
    hintCell = Color(0xFF1E4620),
    hintRelatedCell = Color(0xFF1C3522),
    givenText = Color(0xFFF1F5F9),
    userText = Color(0xFF60A5FA),
    errorText = Color(0xFFF87171),
    notesText = Color(0xFF94A3B8),
    thinGridLine = Color(0xFF334155),
    thickGridLine = Color(0xFF94A3B8),
)

private val SepiaBoardColors = SudokuBoardColors(
    boardBackground = Color(0xFFFDF6E3),
    selectedCell = Color(0xFFE3D0A8),
    relatedCell = Color(0xFFF4EAD2),
    sameNumberCell = Color(0xFFE8D9B5),
    errorCell = Color(0xFFF5C6C6),
    hintCell = Color(0xFFD4E6C3),
    hintRelatedCell = Color(0xFFE9F2DD),
    givenText = Color(0xFF3E2F1C),
    userText = Color(0xFF8C4A19),
    errorText = Color(0xFFB91C1C),
    notesText = Color(0xFF7B6B53),
    thinGridLine = Color(0xFFD5C6A8),
    thickGridLine = Color(0xFF5C4B37),
)

private val AmoledBoardColors = SudokuBoardColors(
    boardBackground = Color(0xFF000000),
    selectedCell = Color(0xFF1E3A5F),
    relatedCell = Color(0xFF121820),
    sameNumberCell = Color(0xFF1F2937),
    errorCell = Color(0xFF4A151B),
    hintCell = Color(0xFF14381A),
    hintRelatedCell = Color(0xFF0E2613),
    givenText = Color(0xFFFFFFFF),
    userText = Color(0xFF60A5FA),
    errorText = Color(0xFFF87171),
    notesText = Color(0xFF9CA3AF),
    thinGridLine = Color(0xFF262626),
    thickGridLine = Color(0xFF737373),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF2563EB),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = Color(0xFF0F766E),
    background = Color(0xFFF8FAFC),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFE2E8F0),
    onBackground = Color(0xFF0F172A),
    onSurface = Color(0xFF0F172A),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF0B1F3A),
    primaryContainer = Color(0xFF1E3A5F),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFF2DD4BF),
    background = Color(0xFF111827),
    surface = Color(0xFF1E2430),
    surfaceVariant = Color(0xFF283141),
    onBackground = Color(0xFFF1F5F9),
    onSurface = Color(0xFFF1F5F9),
)

private val SepiaColors = lightColorScheme(
    primary = Color(0xFF9A501E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFECDEC0),
    onPrimaryContainer = Color(0xFF3E2F1C),
    secondary = Color(0xFF5D7A4F),
    background = Color(0xFFF5ECD7),
    surface = Color(0xFFFDF6E3),
    surfaceVariant = Color(0xFFEAE0C8),
    onBackground = Color(0xFF3E2F1C),
    onSurface = Color(0xFF3E2F1C),
)

private val AmoledColors = darkColorScheme(
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF1E3A5F),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFF2DD4BF),
    background = Color(0xFF000000),
    surface = Color(0xFF0A0A0A),
    surfaceVariant = Color(0xFF171717),
    onBackground = Color(0xFFFFFFFF),
    onSurface = Color(0xFFFFFFFF),
)

val LocalSudokuBoardColors = staticCompositionLocalOf { LightBoardColors }

@Composable
fun SudokuOnlyTheme(
    appTheme: AppTheme,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val (colorScheme, boardColors) = when (appTheme) {
        AppTheme.SYSTEM -> if (systemDark) DarkColors to DarkBoardColors else LightColors to LightBoardColors
        AppTheme.LIGHT -> LightColors to LightBoardColors
        AppTheme.DARK -> DarkColors to DarkBoardColors
        AppTheme.SEPIA -> SepiaColors to SepiaBoardColors
        AppTheme.AMOLED -> AmoledColors to AmoledBoardColors
    }

    CompositionLocalProvider(LocalSudokuBoardColors provides boardColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content,
        )
    }
}
