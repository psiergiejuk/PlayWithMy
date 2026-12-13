package com.playwithmy.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.playwithmy.app.data.HubRepository
import com.playwithmy.app.data.HubSettings
import com.playwithmy.app.ui.CheckersGameHost
import com.playwithmy.app.ui.FourGameHost
import com.playwithmy.app.ui.HubSettingsScreen
import com.playwithmy.app.ui.OnlineLobbyScreen
import com.playwithmy.app.ui.PlayWithMyGame
import com.playwithmy.app.ui.PlayWithMyHubScreen
import com.playwithmy.app.ui.PlayWithMyTheme
import com.playwithmy.app.ui.SudokuGameHost
import com.playwithmy.app.ui.WordsGameHost
import com.playwithmy.app.ui.hubStringsFor
import kotlinx.coroutines.launch

private enum class HubDestination {
    HUB,
    ONLINE_LOBBY,
    SETTINGS,
    SUDOKU,
    WORDS,
    FOUR,
    CHECKERS
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PlayWithMyApp()
        }
    }
}

@Composable
private fun PlayWithMyApp() {
    val context = LocalContext.current
    val repo = remember(context) { HubRepository(context.applicationContext) }
    val hubSettings by repo.settingsFlow.collectAsStateWithLifecycle(initialValue = HubSettings())
    val scope = rememberCoroutineScope()

    var destination by rememberSaveable { mutableStateOf(HubDestination.HUB) }
    val strings = hubStringsFor(hubSettings.language)

    BackHandler(enabled = destination == HubDestination.ONLINE_LOBBY || destination == HubDestination.SETTINGS) {
        destination = HubDestination.HUB
    }

    when (destination) {
        HubDestination.HUB -> PlayWithMyTheme(hubSettings.theme) {
            PlayWithMyHubScreen(
                strings = strings,
                onSelectGame = { game ->
                    destination = when (game) {
                        PlayWithMyGame.SUDOKU -> HubDestination.SUDOKU
                        PlayWithMyGame.WORDS -> HubDestination.WORDS
                        PlayWithMyGame.FOUR -> HubDestination.FOUR
                        PlayWithMyGame.CHECKERS -> HubDestination.CHECKERS
                    }
                },
                onOpenOnlineLobby = { destination = HubDestination.ONLINE_LOBBY },
                onOpenSettings = { destination = HubDestination.SETTINGS }
            )
        }

        HubDestination.ONLINE_LOBBY -> PlayWithMyTheme(hubSettings.theme) {
            OnlineLobbyScreen(
                strings = strings,
                onBack = { destination = HubDestination.HUB }
            )
        }

        HubDestination.SETTINGS -> PlayWithMyTheme(hubSettings.theme) {
            HubSettingsScreen(
                settings = hubSettings,
                strings = strings,
                onBack = { destination = HubDestination.HUB },
                onUpdateSettings = { updated ->
                    scope.launch { repo.updateSettings(updated) }
                }
            )
        }

        HubDestination.SUDOKU -> SudokuGameHost(
            backLabel = strings.backToHub,
            onExitToHub = { destination = HubDestination.HUB }
        )

        HubDestination.WORDS -> WordsGameHost(
            backLabel = strings.backToHub,
            onExitToHub = { destination = HubDestination.HUB }
        )

        HubDestination.FOUR -> FourGameHost(
            backLabel = strings.backToHub,
            onExitToHub = { destination = HubDestination.HUB }
        )

        HubDestination.CHECKERS -> CheckersGameHost(
            backLabel = strings.backToHub,
            onExitToHub = { destination = HubDestination.HUB }
        )
    }
}
