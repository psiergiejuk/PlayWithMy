package com.playwithmy.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.playwithmy.app.data.HubRepository
import com.playwithmy.app.data.HubSettings
import com.playwithmy.app.online.InviteNotificationHelper
import com.playwithmy.app.online.OnlineFamilyScreen
import com.playwithmy.app.online.OnlineGameHost
import com.playwithmy.app.online.OnlineViewModel
import com.playwithmy.app.online.P2pConnectionState
import com.playwithmy.app.online.VideoPipOverlay
import com.playwithmy.app.ui.CheckersGameHost
import com.playwithmy.app.ui.DrawingGameHost
import com.playwithmy.app.ui.FourGameHost
import com.playwithmy.app.ui.WowGameHost
import com.playwithmy.app.ui.HubSettingsScreen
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
    CHECKERS,
    DRAW,
    WOW
}

class MainActivity : ComponentActivity() {
    private var openOnlineLobbyTrigger by mutableIntStateOf(0)
    private var pendingChatPeerId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleLaunchIntent(intent)
        setContent {
            PlayWithMyApp(
                openOnlineLobbyTrigger = openOnlineLobbyTrigger,
                pendingChatPeerId = pendingChatPeerId,
                onConsumePendingChatPeer = { pendingChatPeerId = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(InviteNotificationHelper.EXTRA_OPEN_ONLINE_LOBBY, false) == true) {
            intent.removeExtra(InviteNotificationHelper.EXTRA_OPEN_ONLINE_LOBBY)
            val chatPeer = intent.getStringExtra(InviteNotificationHelper.EXTRA_CHAT_PEER_ID)
            if (!chatPeer.isNullOrBlank()) {
                intent.removeExtra(InviteNotificationHelper.EXTRA_CHAT_PEER_ID)
                pendingChatPeerId = chatPeer
            }
            openOnlineLobbyTrigger++
        }
    }
}

@Composable
private fun PlayWithMyApp(
    openOnlineLobbyTrigger: Int = 0,
    pendingChatPeerId: String? = null,
    onConsumePendingChatPeer: () -> Unit = {},
    onlineViewModel: OnlineViewModel = viewModel()
) {
    val context = LocalContext.current
    val repo = remember(context) { HubRepository(context.applicationContext) }
    val hubSettings by repo.settingsFlow.collectAsStateWithLifecycle(initialValue = HubSettings())
    val scope = rememberCoroutineScope()

    val p2pState by onlineViewModel.p2pManager.connectionState.collectAsStateWithLifecycle()
    val remoteVideo by onlineViewModel.p2pManager.remoteVideoTrack.collectAsStateWithLifecycle()
    val localVideo by onlineViewModel.p2pManager.localVideoTrack.collectAsStateWithLifecycle()
    val remoteCameraEnabled by onlineViewModel.p2pManager.remoteCameraEnabled.collectAsStateWithLifecycle()
    val micEnabled by onlineViewModel.p2pManager.micEnabled.collectAsStateWithLifecycle()
    val cameraEnabled by onlineViewModel.p2pManager.cameraEnabled.collectAsStateWithLifecycle()
    val peerName by onlineViewModel.peerName.collectAsStateWithLifecycle()
    val activeOnlineGame by onlineViewModel.activeOnlineGame.collectAsStateWithLifecycle()

    var destination by rememberSaveable { mutableStateOf(HubDestination.HUB) }
    val strings = hubStringsFor(hubSettings.language)

    LaunchedEffect(openOnlineLobbyTrigger, pendingChatPeerId) {
        if (openOnlineLobbyTrigger > 0) {
            destination = HubDestination.ONLINE_LOBBY
            onlineViewModel.refreshAll()
            if (!pendingChatPeerId.isNullOrBlank()) {
                onlineViewModel.openChat(pendingChatPeerId)
                onConsumePendingChatPeer()
            }
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onlineViewModel.p2pManager.setMicEnabled(true)
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onlineViewModel.p2pManager.setCameraEnabled(true)
    }

    fun toggleMic() {
        if (micEnabled) {
            onlineViewModel.p2pManager.setMicEnabled(false)
        } else {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            if (granted) onlineViewModel.p2pManager.setMicEnabled(true)
            else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun toggleCamera() {
        if (cameraEnabled) {
            onlineViewModel.p2pManager.setCameraEnabled(false)
        } else {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
            if (granted) onlineViewModel.p2pManager.setCameraEnabled(true)
            else cameraPermLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    BackHandler(enabled = destination == HubDestination.ONLINE_LOBBY || destination == HubDestination.SETTINGS) {
        destination = HubDestination.HUB
    }

    Box(modifier = Modifier.fillMaxSize()) {
        val onlineGame = activeOnlineGame
        if (onlineGame != null && p2pState == P2pConnectionState.CONNECTED) {
            OnlineGameHost(
                activeGame = onlineGame,
                hubLanguage = hubSettings.language,
                hubTheme = hubSettings.theme,
                onlineViewModel = onlineViewModel
            )
        } else {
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
                                PlayWithMyGame.DRAW -> HubDestination.DRAW
                                PlayWithMyGame.WOW -> HubDestination.WOW
                            }
                        },
                        onOpenOnlineLobby = { destination = HubDestination.ONLINE_LOBBY },
                        onOpenSettings = { destination = HubDestination.SETTINGS }
                    )
                }

                HubDestination.ONLINE_LOBBY -> PlayWithMyTheme(hubSettings.theme) {
                    OnlineFamilyScreen(
                        language = hubSettings.language,
                        viewModel = onlineViewModel,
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

                HubDestination.DRAW -> DrawingGameHost(
                    isPl = hubSettings.language == com.playwithmy.app.data.HubLanguage.PL,
                    hubTheme = hubSettings.theme,
                    onExitToHub = { destination = HubDestination.HUB }
                )

                HubDestination.WOW -> WowGameHost(
                    isPl = hubSettings.language == com.playwithmy.app.data.HubLanguage.PL,
                    hubTheme = hubSettings.theme,
                    onExitToHub = { destination = HubDestination.HUB }
                )
            }
        }

        // Persistent draggable P2P Video/Audio PiP overlay whenever connected!
        if (p2pState == P2pConnectionState.CONNECTED) {
            PlayWithMyTheme(hubSettings.theme) {
                VideoPipOverlay(
                    peerName = peerName,
                    eglBaseContext = onlineViewModel.p2pManager.eglBase.eglBaseContext,
                    remoteVideoTrack = remoteVideo,
                    localVideoTrack = localVideo,
                    remoteCameraEnabled = remoteCameraEnabled,
                    micEnabled = micEnabled,
                    cameraEnabled = cameraEnabled,
                    onToggleMic = ::toggleMic,
                    onToggleCamera = ::toggleCamera,
                    onDisconnect = { onlineViewModel.disconnectP2p() }
                )
            }
        }
    }
}
