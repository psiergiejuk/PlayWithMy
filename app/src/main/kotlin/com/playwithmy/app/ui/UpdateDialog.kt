package com.playwithmy.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.playwithmy.app.update.UpdateInfo

/** Stan okna aktualizacji. */
sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data class Available(val info: UpdateInfo) : UpdateUiState
    data class Downloading(val info: UpdateInfo, val percent: Int) : UpdateUiState
    data class Failed(val info: UpdateInfo, val message: String) : UpdateUiState
    data class NeedsPermission(val info: UpdateInfo) : UpdateUiState
}

/**
 * "A new version is available" window: shows the version number, a release-notes fragment and lets
 * download the APK and run the system installer.
 */
@Composable
fun UpdateDialog(
    state: UpdateUiState,
    isPolish: Boolean,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onOpenPermissionSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    if (state is UpdateUiState.Idle) return
    val t = { pl: String, en: String -> if (isPolish) pl else en }

    val info = when (state) {
        is UpdateUiState.Available -> state.info
        is UpdateUiState.Downloading -> state.info
        is UpdateUiState.Failed -> state.info
        is UpdateUiState.NeedsPermission -> state.info
        UpdateUiState.Idle -> return
    }

    AlertDialog(
        onDismissRequest = { if (state !is UpdateUiState.Downloading) onDismiss() },
        title = {
            Text(
                text = t("Nowa wersja ${info.version}", "Version ${info.version} available"),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column {
                val notes = info.notes.trim().take(420)
                Text(
                    text = when (state) {
                        is UpdateUiState.Downloading ->
                            t("Pobieranie aktualizacji… ${state.percent}%", "Downloading update… ${state.percent}%")
                        is UpdateUiState.Failed ->
                            t("Nie udało się pobrać: ${state.message}", "Download failed: ${state.message}")
                        is UpdateUiState.NeedsPermission ->
                            t(
                                "Żeby zainstalować, zezwól tej aplikacji na instalowanie aplikacji " +
                                    "(Ustawienia → Instaluj nieznane aplikacje), a potem wróć i kliknij „Zainstaluj\".",
                                "To install, allow this app to install unknown apps " +
                                    "(Settings → Install unknown apps), then come back and tap “Install”."
                            )
                        else -> if (notes.isBlank()) {
                            t("Dostępna jest nowsza wersja aplikacji.", "A newer version is available.")
                        } else {
                            notes
                        }
                    },
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (state is UpdateUiState.Downloading) {
                    Spacer(modifier = Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { state.percent / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            when (state) {
                is UpdateUiState.Available -> {
                    Button(onClick = onDownload) {
                        Text(t("Pobierz i zainstaluj", "Download and install"))
                    }
                }
                is UpdateUiState.Downloading -> {
                    Button(onClick = {}, enabled = false) {
                        Text(t("Pobieranie…", "Downloading…"))
                    }
                }
                is UpdateUiState.NeedsPermission -> {
                    Button(onClick = onOpenPermissionSettings) {
                        Text(t("Otwórz ustawienia", "Open settings"))
                    }
                }
                is UpdateUiState.Failed -> {
                    Button(onClick = onDownload) {
                        Text(t("Spróbuj ponownie", "Try again"))
                    }
                }
                UpdateUiState.Idle -> Unit
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state is UpdateUiState.NeedsPermission) {
                    TextButton(onClick = onInstall) {
                        Text(t("Zainstaluj", "Install"))
                    }
                }
                if (state !is UpdateUiState.Downloading) {
                    TextButton(
                        onClick = onDismiss,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Text(t("Później", "Later"))
                    }
                }
            }
        }
    )
}
