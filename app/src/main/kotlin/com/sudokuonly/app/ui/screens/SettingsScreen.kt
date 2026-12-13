package com.sudokuonly.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.playwithmy.app.BuildConfig
import com.sudokuonly.app.ui.components.AboutDialog
import com.sudokuonly.app.ui.i18n.LocalAppStrings
import com.sudokuonly.core.model.AppLanguage
import com.sudokuonly.core.model.AppTheme
import com.sudokuonly.core.model.GameSettings

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: GameSettings,
    onUpdateSettings: ((GameSettings) -> GameSettings) -> Unit,
    onBack: () -> Unit,
) {
    val strings = LocalAppStrings.current
    var showAbout by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.settings) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.back)
                    }
                },
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
            SectionHeader(strings.settingsGameplay)

            SettingSwitchRow(
                title = strings.highlightMistakes,
                description = strings.highlightMistakesDesc,
                checked = settings.highlightMistakes,
                onCheckedChange = { v -> onUpdateSettings { it.copy(highlightMistakes = v) } },
            )
            SettingSwitchRow(
                title = strings.highlightRelated,
                description = strings.highlightRelatedDesc,
                checked = settings.highlightRelatedCells,
                onCheckedChange = { v -> onUpdateSettings { it.copy(highlightRelatedCells = v) } },
            )
            SettingSwitchRow(
                title = strings.highlightSameNumbers,
                description = strings.highlightSameNumbersDesc,
                checked = settings.highlightSameNumbers,
                onCheckedChange = { v -> onUpdateSettings { it.copy(highlightSameNumbers = v) } },
            )
            SettingSwitchRow(
                title = strings.autoRemoveNotes,
                description = strings.autoRemoveNotesDesc,
                checked = settings.autoRemoveNotes,
                onCheckedChange = { v -> onUpdateSettings { it.copy(autoRemoveNotes = v) } },
            )
            SettingSwitchRow(
                title = strings.mistakeLimit,
                description = strings.mistakeLimitDesc,
                checked = settings.mistakeLimitEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(mistakeLimitEnabled = v) } },
            )
            SettingSwitchRow(
                title = strings.showTimer,
                description = strings.showTimerDesc,
                checked = settings.showTimer,
                onCheckedChange = { v -> onUpdateSettings { it.copy(showTimer = v) } },
            )
            SettingSwitchRow(
                title = strings.hideCompletedNumbers,
                description = strings.hideCompletedNumbersDesc,
                checked = settings.hideCompletedNumbers,
                onCheckedChange = { v -> onUpdateSettings { it.copy(hideCompletedNumbers = v) } },
            )
            SettingSwitchRow(
                title = strings.hapticFeedback,
                description = strings.hapticFeedbackDesc,
                checked = settings.hapticFeedback,
                onCheckedChange = { v -> onUpdateSettings { it.copy(hapticFeedback = v) } },
            )

            Spacer(Modifier.height(8.dp))
            HorizontalDivider()
            Spacer(Modifier.height(8.dp))

            SectionHeader(strings.settingsAppearance)

            Text(
                text = strings.themeLabel,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                AppTheme.entries.forEach { theme ->
                    FilterChip(
                        selected = settings.theme == theme,
                        onClick = { onUpdateSettings { it.copy(theme = theme) } },
                        label = { Text(strings.themeName(theme)) },
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            Text(
                text = strings.languageLabel,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(bottom = 6.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = settings.language == AppLanguage.PL,
                    onClick = { onUpdateSettings { it.copy(language = AppLanguage.PL) } },
                    label = { Text("Polski") },
                )
                FilterChip(
                    selected = settings.language == AppLanguage.EN,
                    onClick = { onUpdateSettings { it.copy(language = AppLanguage.EN) } },
                    label = { Text("English") },
                )
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { showAbout = true }
                    .padding(vertical = 12.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(text = strings.aboutApp, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = "${strings.versionLabel} ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                    )
                }
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = strings.aboutApp,
                    tint = MaterialTheme.colorScheme.primary,
                )
            }

            Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showAbout) {
        AboutDialog(onDismiss = { showAbout = false })
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(vertical = 8.dp),
    )
}

@Composable
private fun SettingSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 16.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
