package com.playwithmy.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import com.playwithmy.app.ui.UpdateDialog
import com.playwithmy.app.ui.UpdateUiState
import com.playwithmy.app.update.AppUpdater
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.playwithmy.app.data.HubRepository
import com.playwithmy.app.data.HubSettings
import com.playwithmy.app.online.DockedCallContainer
import com.playwithmy.app.online.DockedCallPanel
import com.playwithmy.app.online.InviteNotificationHelper
import com.playwithmy.app.online.OnlineFamilyScreen
import com.playwithmy.app.online.OnlineGameHost
import com.playwithmy.app.online.OnlineViewModel
import com.playwithmy.app.online.P2pConnectionState
import com.playwithmy.app.ui.BattleshipGameHost
import com.playwithmy.app.ui.CheckersGameHost
import com.playwithmy.app.ui.ChessGameHost
import com.playwithmy.app.ui.DrawingGameHost
import com.playwithmy.app.ui.JumpGameHost
import com.playwithmy.app.ui.FourGameHost
import com.playwithmy.app.ui.WowGameHost
import com.playwithmy.app.ui.HubSettingsScreen
import com.playwithmy.app.ui.PlayWithMyGame
import com.playwithmy.app.ui.PlayWithMyHubScreen
import com.playwithmy.app.ui.PlayWithMyTheme
import com.playwithmy.app.ui.SudokuGameHost
import com.playwithmy.app.ui.TicTacToeGameHost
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
    CHESS,
    JUMP,
    DRAW,
    WOW,
    TICTACTOE,
    BATTLESHIP
}

class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_DEBUG_PREVIEW_CALL = "com.playwithmy.app.DEBUG_PREVIEW_CALL"
        const val EXTRA_DEBUG_DESTINATION = "com.playwithmy.app.DEBUG_DESTINATION"
    }

    private var openOnlineLobbyTrigger by mutableIntStateOf(0)
    private var pendingChatPeerId by mutableStateOf<String?>(null)
    private var debugPreviewCall by mutableStateOf(false)
    private var debugDestinationName by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge()
        handleLaunchIntent(intent)
        setContent {
            PlayWithMyApp(
                openOnlineLobbyTrigger = openOnlineLobbyTrigger,
                pendingChatPeerId = pendingChatPeerId,
                onConsumePendingChatPeer = { pendingChatPeerId = null },
                debugPreviewCall = debugPreviewCall,
                onDismissDebugPreviewCall = { debugPreviewCall = false },
                debugDestinationName = debugDestinationName,
                onConsumeDebugDestination = { debugDestinationName = null }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(intent: Intent?) {
        if (BuildConfig.DEBUG && intent != null) {
            if (intent.getBooleanExtra(EXTRA_DEBUG_PREVIEW_CALL, false)) {
                debugPreviewCall = true
            }
            val dest = intent.getStringExtra(EXTRA_DEBUG_DESTINATION)
            if (!dest.isNullOrBlank()) {
                debugDestinationName = dest
            }
        }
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
    debugPreviewCall: Boolean = false,
    onDismissDebugPreviewCall: () -> Unit = {},
    debugDestinationName: String? = null,
    onConsumeDebugDestination: () -> Unit = {},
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

    // --- Auto-update z GitHub Releases ---
    val updater = remember(context) { AppUpdater(context.applicationContext) }
    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    var updateState by remember { mutableStateOf<UpdateUiState>(UpdateUiState.Idle) }
    val pendingApk = remember { arrayOfNulls<java.io.File>(1) }

    LaunchedEffect(Unit) {
        if (!updater.shouldCheck()) return@LaunchedEffect
        val currentVersion = runCatching { BuildConfig.VERSION_NAME }.getOrDefault("0.0.0")
        val info = updater.checkForUpdate(currentVersion)
        updater.markCheckedNow()
        if (info != null) updateState = UpdateUiState.Available(info)
    }

    fun startUpdateDownload(info: com.playwithmy.app.update.UpdateInfo) {
        updateState = UpdateUiState.Downloading(info, 0)
        scope.launch {
            val file = updater.download(info) { percent ->
                mainHandler.post { updateState = UpdateUiState.Downloading(info, percent) }
            }
            if (file == null) {
                updateState = UpdateUiState.Failed(info, "network")
                return@launch
            }
            pendingApk[0] = file
            if (!updater.canInstallPackages()) {
                updateState = UpdateUiState.NeedsPermission(info)
            } else if (!updater.install(file)) {
                updateState = UpdateUiState.Failed(info, "install")
            } else {
                updateState = UpdateUiState.Idle
            }
        }
    }

    var destination by rememberSaveable { mutableStateOf(HubDestination.HUB) }
    var showExitConfirm by remember { mutableStateOf(false) }
    var debugPreviewMic by rememberSaveable { mutableStateOf(true) }
    var debugPreviewCamera by rememberSaveable { mutableStateOf(true) }
    val strings = hubStringsFor(hubSettings.language)
    val isPl = hubSettings.language == com.playwithmy.app.data.HubLanguage.PL

    LaunchedEffect(debugDestinationName) {
        if (BuildConfig.DEBUG && !debugDestinationName.isNullOrBlank()) {
            runCatching { HubDestination.valueOf(debugDestinationName) }
                .onSuccess { destination = it }
            onConsumeDebugDestination()
        }
    }

    // Safely pause/resume WebRTC camera when app goes to background (Home / phone call)
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, onlineViewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    onlineViewModel.p2pManager.pauseCameraForBackground()
                    onlineViewModel.onAppBackgrounded()
                }
                Lifecycle.Event.ON_START -> {
                    onlineViewModel.p2pManager.resumeCameraForForeground()
                    onlineViewModel.onAppForegrounded()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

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

    BackHandler(enabled = destination == HubDestination.HUB && activeOnlineGame == null) {
        showExitConfirm = true
    }

    if (showExitConfirm) {
        PlayWithMyTheme(hubSettings.theme) {
            AlertDialog(
                onDismissRequest = { showExitConfirm = false },
                title = { Text(if (isPl) "Wyjść z aplikacji?" else "Exit PlayWithMy?") },
                text = {
                    Text(
                        if (isPl) "Czy na pewno chcesz zamknąć PlayWithMy?"
                        else "Are you sure you want to close PlayWithMy?"
                    )
                },
                confirmButton = {
                    Button(onClick = {
                        showExitConfirm = false
                        (context as? Activity)?.finish()
                    }) {
                        Text(if (isPl) "Tak, wyjdź" else "Yes, exit")
                    }
                },
                dismissButton = {
                    OutlinedButton(onClick = { showExitConfirm = false }) {
                        Text(if (isPl) "Anuluj" else "Cancel")
                    }
                }
            )
        }
    }

    val isP2pConnected = p2pState == P2pConnectionState.CONNECTED
    val isDebugCallPreview = BuildConfig.DEBUG && debugPreviewCall && !isP2pConnected
    val showDockedCallPanel = isP2pConnected || isDebugCallPreview
    DockedCallContainer(
        showCallPanel = showDockedCallPanel,
        callPanel = { isSidePanel ->
            PlayWithMyTheme(hubSettings.theme) {
                DockedCallPanel(
                    peerName = if (isDebugCallPreview) "Anna (P2P)" else peerName,
                    eglBaseContext = if (isDebugCallPreview) null else onlineViewModel.p2pManager.eglBase.eglBaseContext,
                    remoteVideoTrack = if (isDebugCallPreview) null else remoteVideo,
                    localVideoTrack = if (isDebugCallPreview) null else localVideo,
                    remoteCameraEnabled = if (isDebugCallPreview) false else remoteCameraEnabled,
                    micEnabled = if (isDebugCallPreview) debugPreviewMic else micEnabled,
                    cameraEnabled = if (isDebugCallPreview) debugPreviewCamera else cameraEnabled,
                    isSidePanel = isSidePanel,
                    previewVideoPlaceholder = isDebugCallPreview,
                    onToggleMic = {
                        if (isDebugCallPreview) debugPreviewMic = !debugPreviewMic else toggleMic()
                    },
                    onToggleCamera = {
                        if (isDebugCallPreview) debugPreviewCamera = !debugPreviewCamera else toggleCamera()
                    },
                    onDisconnect = {
                        if (isDebugCallPreview) onDismissDebugPreviewCall() else onlineViewModel.disconnectP2p()
                    }
                )
            }
        },
        modifier = Modifier.fillMaxSize()
    ) {
        val onlineGame = activeOnlineGame
        if (onlineGame != null && isP2pConnected) {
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
                                PlayWithMyGame.CHESS -> HubDestination.CHESS
                                PlayWithMyGame.JUMP -> HubDestination.JUMP
                                PlayWithMyGame.DRAW -> HubDestination.DRAW
                                PlayWithMyGame.WOW -> HubDestination.WOW
                                PlayWithMyGame.TICTACTOE -> HubDestination.TICTACTOE
                                PlayWithMyGame.BATTLESHIP -> HubDestination.BATTLESHIP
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

                HubDestination.CHESS -> ChessGameHost(
                    backLabel = strings.backToHub,
                    onExitToHub = { destination = HubDestination.HUB }
                )

                HubDestination.JUMP -> JumpGameHost(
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

                HubDestination.TICTACTOE -> TicTacToeGameHost(
                    isPl = hubSettings.language == com.playwithmy.app.data.HubLanguage.PL,
                    hubTheme = hubSettings.theme,
                    onExitToHub = { destination = HubDestination.HUB }
                )

                HubDestination.BATTLESHIP -> BattleshipGameHost(
                    isPl = hubSettings.language == com.playwithmy.app.data.HubLanguage.PL,
                    hubTheme = hubSettings.theme,
                    onExitToHub = { destination = HubDestination.HUB }
                )
            }
        }

        // Aktualizacja z GitHuba: okno z przyciskiem, pobranie APK i systemowy instalator.
        PlayWithMyTheme(hubSettings.theme) {
            UpdateDialog(
                state = updateState,
                isPolish = isPl,
                onDownload = {
                    val current = updateState
                    val info = when (current) {
                        is UpdateUiState.Available -> current.info
                        is UpdateUiState.Failed -> current.info
                        else -> null
                    }
                    if (info != null) startUpdateDownload(info)
                },
                onInstall = {
                    val apk = pendingApk[0]
                    if (apk != null && updater.canInstallPackages() && updater.install(apk)) {
                        updateState = UpdateUiState.Idle
                    }
                },
                onOpenPermissionSettings = { updater.openInstallPermissionSettings() },
                onDismiss = { updateState = UpdateUiState.Idle }
            )
        }
    }
}
