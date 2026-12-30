package com.playwithmy.app.online

import androidx.activity.compose.BackHandler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jumponly.app.data.JumpRepository
import com.jumponly.core.GameSettings
import com.playwithmy.app.data.HubLanguage
import com.playwithmy.app.data.HubTheme
import com.playwithmy.app.ui.PlayWithMyGame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.random.Random

/** How often the host sends the game-state snapshot (~40 times per second — enough for the guest to interpolate smoothly). */
private const val JUMP_SNAPSHOT_INTERVAL_MS = 24L

@Composable
fun OnlineGameHost(
    activeGame: ActiveOnlineGame,
    hubLanguage: HubLanguage,
    hubTheme: HubTheme,
    onlineViewModel: OnlineViewModel
) {
    var showLeaveDialog by remember { mutableStateOf(false) }
    val isPl = hubLanguage == HubLanguage.PL

    BackHandler {
        showLeaveDialog = true
    }

    if (showLeaveDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveDialog = false },
            title = { Text(if (isPl) "Zakończyć grę?" else "Leave game?") },
            text = {
                Text(
                    if (isPl) "Czy na pewno chcesz wrócić do wspólnego salonu?"
                    else "Are you sure you want to return to the shared lobby?"
                )
            },
            confirmButton = {
                Button(onClick = {
                    showLeaveDialog = false
                    onlineViewModel.returnToSharedLobby(notifyPeer = true)
                }) {
                    Text(if (isPl) "Tak, wyjdź" else "Yes, leave")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showLeaveDialog = false }) {
                    Text(if (isPl) "Anuluj" else "Cancel")
                }
            }
        )
    }

    when (activeGame.game) {
        PlayWithMyGame.FOUR -> OnlineFourGame(
            activeGame = activeGame,
            hubLanguage = hubLanguage,
            hubTheme = hubTheme,
            onlineViewModel = onlineViewModel
        )
        PlayWithMyGame.CHECKERS -> OnlineCheckersGame(
            activeGame = activeGame,
            hubLanguage = hubLanguage,
            hubTheme = hubTheme,
            onlineViewModel = onlineViewModel
        )
        PlayWithMyGame.CHESS -> OnlineChessGame(
            activeGame = activeGame,
            hubLanguage = hubLanguage,
            hubTheme = hubTheme,
            onlineViewModel = onlineViewModel
        )
        PlayWithMyGame.JUMP -> OnlineJumpGame(
            activeGame = activeGame,
            hubLanguage = hubLanguage,
            hubTheme = hubTheme,
            onlineViewModel = onlineViewModel
        )
        PlayWithMyGame.WORDS -> OnlineWordsCoopGame(
            activeGame = activeGame,
            hubLanguage = hubLanguage,
            hubTheme = hubTheme,
            onlineViewModel = onlineViewModel
        )
        PlayWithMyGame.SUDOKU -> OnlineSudokuCoopGame(
            activeGame = activeGame,
            hubLanguage = hubLanguage,
            hubTheme = hubTheme,
            onlineViewModel = onlineViewModel
        )
        PlayWithMyGame.DRAW -> OnlineDrawingCoopGame(
            activeGame = activeGame,
            hubLanguage = hubLanguage,
            hubTheme = hubTheme,
            onlineViewModel = onlineViewModel
        )
        PlayWithMyGame.WOW -> OnlineWowCoopGame(
            activeGame = activeGame,
            hubLanguage = hubLanguage,
            hubTheme = hubTheme,
            onlineViewModel = onlineViewModel
        )
        PlayWithMyGame.TICTACTOE -> OnlineTicTacToeGame(
            activeGame = activeGame,
            hubLanguage = hubLanguage,
            hubTheme = hubTheme,
            onlineViewModel = onlineViewModel
        )
        PlayWithMyGame.BATTLESHIP -> OnlineBattleshipGame(
            activeGame = activeGame,
            hubLanguage = hubLanguage,
            hubTheme = hubTheme,
            onlineViewModel = onlineViewModel
        )
    }
}

@Composable
private fun OnlineFourGame(
    activeGame: ActiveOnlineGame,
    hubLanguage: HubLanguage,
    hubTheme: HubTheme,
    onlineViewModel: OnlineViewModel
) {
    val scope = rememberCoroutineScope()
    val coreMode = if (activeGame.mode == OnlinePlayMode.USERS_VS_CPU) {
        com.fouronly.core.GameMode.VS_AI
    } else {
        com.fouronly.core.GameMode.TWO_PLAYERS
    }
    var controller by remember(activeGame) {
        mutableStateOf(
            com.fouronly.core.GameController(
                mode = coreMode,
                aiDifficulty = com.fouronly.core.AiDifficulty.valueOf(activeGame.difficulty.name)
            )
        )
    }
    var state by remember(activeGame) { mutableStateOf(controller.state) }
    var isAiThinking by remember { mutableStateOf(false) }
    var recordedGameOver by remember(activeGame) { mutableStateOf(false) }
    val startedAtMs = remember(activeGame) { System.currentTimeMillis() }

    /** The player whose moves we expect from the other side (to validate incoming moves). */
    val peerPlayer = when (activeGame.mode) {
        OnlinePlayMode.VS_FRIEND ->
            if (activeGame.isHost) com.fouronly.core.Player.PLAYER_2 else com.fouronly.core.Player.PLAYER_1
        else ->
            if (activeGame.isHost) com.fouronly.core.Player.PLAYER_1 else com.fouronly.core.Player.PLAYER_2
    }

    LaunchedEffect(state.isGameOver) {
        if (state.isGameOver && !recordedGameOver) {
            recordedGameOver = true
            val outcome = when (state.status) {
                com.fouronly.core.GameStatus.DRAW -> OnlineGameOutcome.DRAW
                com.fouronly.core.GameStatus.PLAYER_1_WON -> {
                    if (activeGame.mode == OnlinePlayMode.USERS_VS_CPU || activeGame.isHost) {
                        OnlineGameOutcome.WIN
                    } else {
                        OnlineGameOutcome.LOSS
                    }
                }
                com.fouronly.core.GameStatus.PLAYER_2_WON -> {
                    if (activeGame.mode == OnlinePlayMode.VS_FRIEND && !activeGame.isHost) {
                        OnlineGameOutcome.WIN
                    } else {
                        OnlineGameOutcome.LOSS
                    }
                }
                else -> OnlineGameOutcome.DRAW
            }
            val elapsed = ((System.currentTimeMillis() - startedAtMs) / 1000L).coerceAtLeast(1L)
            onlineViewModel.recordOnlineGameResult(
                game = PlayWithMyGame.FOUR,
                mode = activeGame.mode,
                outcome = outcome,
                durationSeconds = elapsed,
                detailCount = state.moveHistory.size
            )
        } else if (!state.isGameOver) {
            recordedGameOver = false
        }
    }

    fun triggerHostAiIfNeeded() {
        if (activeGame.mode == OnlinePlayMode.USERS_VS_CPU &&
            activeGame.isHost &&
            !controller.state.isGameOver &&
            controller.state.currentPlayer == com.fouronly.core.Player.PLAYER_2
        ) {
            isAiThinking = true
            scope.launch {
                delay(280L)
                val aiMove = withContext(Dispatchers.Default) { controller.playAiTurn() }
                state = controller.state
                isAiThinking = false
                if (aiMove != null) {
                    onlineViewModel.sendP2pMessage(
                        JSONObject().put("type", "four_drop").put("col", aiMove.col)
                    )
                }
            }
        }
    }

    LaunchedEffect(activeGame) {
        onlineViewModel.p2pMessages.collect { msg ->
            when (msg.optString("type")) {
                "four_drop" -> {
                    val col = msg.optInt("col", -1)
                    // We guard against inserting moves into a foreign queue (the host may have access to the guest's game).
                    if (col >= 0 && state.currentPlayer == peerPlayer && controller.playColumn(col)) {
                        state = controller.state
                        triggerHostAiIfNeeded()
                    }
                }
                "four_reset" -> {
                    controller.reset()
                    state = controller.state
                }
            }
        }
    }

    val strings = com.fouronly.app.ui.stringsFor(
        if (hubLanguage == HubLanguage.PL) com.fouronly.core.Language.PL else com.fouronly.core.Language.EN
    )
    val fourTheme = com.fouronly.core.AppTheme.valueOf(hubTheme.name)

    com.fouronly.app.ui.theme.FourOnlyTheme(appTheme = fourTheme) {
        com.fouronly.app.ui.GameScreen(
            state = state,
            settings = com.fouronly.core.GameSettings(theme = fourTheme),
            strings = strings,
            isAiThinking = isAiThinking,
            onBack = { onlineViewModel.returnToSharedLobby(notifyPeer = true) },
            onOpenSettings = {},
            onTogglePause = {
                controller.togglePause()
                state = controller.state
            },
            onColumnTapped = { col ->
                val myTurn = when (activeGame.mode) {
                    OnlinePlayMode.VS_FRIEND -> {
                        val myPlayer = if (activeGame.isHost) com.fouronly.core.Player.PLAYER_1 else com.fouronly.core.Player.PLAYER_2
                        state.currentPlayer == myPlayer
                    }
                    else -> state.currentPlayer == com.fouronly.core.Player.PLAYER_1
                }
                if (!myTurn || isAiThinking) return@GameScreen false
                val ok = controller.playColumn(col)
                if (ok) {
                    state = controller.state
                    onlineViewModel.sendP2pMessage(JSONObject().put("type", "four_drop").put("col", col))
                    triggerHostAiIfNeeded()
                }
                ok
            },
            onUndo = {},
            onRequestHint = {
                controller.requestHint()
                state = controller.state
            },
            onRestart = {
                controller.reset()
                state = controller.state
                onlineViewModel.sendP2pMessage(JSONObject().put("type", "four_reset"))
            }
        )
    }
}

@Composable
private fun OnlineCheckersGame(
    activeGame: ActiveOnlineGame,
    hubLanguage: HubLanguage,
    hubTheme: HubTheme,
    onlineViewModel: OnlineViewModel
) {
    val scope = rememberCoroutineScope()
    val coreMode = if (activeGame.mode == OnlinePlayMode.USERS_VS_CPU) {
        com.checkersonly.core.GameMode.VS_AI
    } else {
        com.checkersonly.core.GameMode.TWO_PLAYERS
    }
    var controller by remember(activeGame) {
        mutableStateOf(
            com.checkersonly.core.GameController(
                mode = coreMode,
                aiDifficulty = com.checkersonly.core.AiDifficulty.valueOf(activeGame.difficulty.name)
            )
        )
    }
    var state by remember(activeGame) { mutableStateOf(controller.state) }
    var isAiThinking by remember { mutableStateOf(false) }
    var recordedGameOver by remember(activeGame) { mutableStateOf(false) }
    val startedAtMs = remember(activeGame) { System.currentTimeMillis() }

    /** The player whose moves we expect from the other side (to validate incoming moves). */
    val peerPlayer = when (activeGame.mode) {
        OnlinePlayMode.VS_FRIEND ->
            if (activeGame.isHost) com.checkersonly.core.Player.BLACK else com.checkersonly.core.Player.WHITE
        else ->
            if (activeGame.isHost) com.checkersonly.core.Player.WHITE else com.checkersonly.core.Player.BLACK
    }

    LaunchedEffect(state.isGameOver) {
        if (state.isGameOver && !recordedGameOver) {
            recordedGameOver = true
            val outcome = when (state.status) {
                com.checkersonly.core.GameStatus.DRAW -> OnlineGameOutcome.DRAW
                com.checkersonly.core.GameStatus.WHITE_WON -> {
                    if (activeGame.mode == OnlinePlayMode.USERS_VS_CPU || activeGame.isHost) {
                        OnlineGameOutcome.WIN
                    } else {
                        OnlineGameOutcome.LOSS
                    }
                }
                com.checkersonly.core.GameStatus.BLACK_WON -> {
                    if (activeGame.mode == OnlinePlayMode.VS_FRIEND && !activeGame.isHost) {
                        OnlineGameOutcome.WIN
                    } else {
                        OnlineGameOutcome.LOSS
                    }
                }
                else -> OnlineGameOutcome.DRAW
            }
            val elapsed = ((System.currentTimeMillis() - startedAtMs) / 1000L).coerceAtLeast(1L)
            onlineViewModel.recordOnlineGameResult(
                game = PlayWithMyGame.CHECKERS,
                mode = activeGame.mode,
                outcome = outcome,
                durationSeconds = elapsed,
                detailCount = state.history.size
            )
        } else if (!state.isGameOver) {
            recordedGameOver = false
        }
    }

    fun triggerHostAiIfNeeded() {
        if (activeGame.mode == OnlinePlayMode.USERS_VS_CPU &&
            activeGame.isHost &&
            !controller.state.isGameOver &&
            controller.state.currentPlayer == com.checkersonly.core.Player.BLACK
        ) {
            isAiThinking = true
            scope.launch {
                delay(300L)
                val aiMove = withContext(Dispatchers.Default) { controller.playAiTurn() }
                state = controller.state
                isAiThinking = false
                if (aiMove != null) {
                    onlineViewModel.sendP2pMessage(
                        JSONObject()
                            .put("type", "checkers_move")
                            .put("fr", aiMove.from.row)
                            .put("fc", aiMove.from.col)
                            .put("tr", aiMove.to.row)
                            .put("tc", aiMove.to.col)
                    )
                }
            }
        }
    }

    LaunchedEffect(activeGame) {
        onlineViewModel.p2pMessages.collect { msg ->
            when (msg.optString("type")) {
                "checkers_move" -> {
                    // We guard against inserting moves into a foreign queue (the host may have access to the guest's game).
                    if (state.currentPlayer != peerPlayer) return@collect
                    val from = com.checkersonly.core.Pos(msg.getInt("fr"), msg.getInt("fc"))
                    val to = com.checkersonly.core.Pos(msg.getInt("tr"), msg.getInt("tc"))
                    controller.onSquareTapped(from)
                    controller.onSquareTapped(to)
                    state = controller.state
                    triggerHostAiIfNeeded()
                }
                "checkers_reset" -> {
                    controller.reset()
                    state = controller.state
                }
            }
        }
    }

    val strings = com.checkersonly.app.ui.stringsFor(
        if (hubLanguage == HubLanguage.PL) com.checkersonly.core.Language.PL else com.checkersonly.core.Language.EN
    )
    val checkersTheme = com.checkersonly.core.AppTheme.valueOf(hubTheme.name)

    com.checkersonly.app.ui.theme.CheckersOnlyTheme(appTheme = checkersTheme) {
        com.checkersonly.app.ui.GameScreen(
            state = state,
            settings = com.checkersonly.core.GameSettings(theme = checkersTheme),
            strings = strings,
            isAiThinking = isAiThinking,
            onBack = { onlineViewModel.returnToSharedLobby(notifyPeer = true) },
            onOpenSettings = {},
            onTogglePause = {
                controller.togglePause()
                state = controller.state
            },
            onSquareTapped = { pos ->
                val myTurn = when (activeGame.mode) {
                    OnlinePlayMode.VS_FRIEND -> {
                        val myPlayer = if (activeGame.isHost) com.checkersonly.core.Player.WHITE else com.checkersonly.core.Player.BLACK
                        state.currentPlayer == myPlayer
                    }
                    else -> state.currentPlayer == com.checkersonly.core.Player.WHITE
                }
                if (!myTurn || isAiThinking) return@GameScreen false

                val prevCount = controller.state.history.size
                val handled = controller.onSquareTapped(pos)
                state = controller.state
                if (state.history.size > prevCount) {
                    val last = state.lastMove
                    if (last != null) {
                        onlineViewModel.sendP2pMessage(
                            JSONObject()
                                .put("type", "checkers_move")
                                .put("fr", last.from.row)
                                .put("fc", last.from.col)
                                .put("tr", last.to.row)
                                .put("tc", last.to.col)
                        )
                    }
                    triggerHostAiIfNeeded()
                }
                handled
            },
            onUndo = {},
            onRequestHint = {
                controller.requestHint()
                state = controller.state
            },
            onRestart = {
                controller.reset()
                state = controller.state
                onlineViewModel.sendP2pMessage(JSONObject().put("type", "checkers_reset"))
            }
        )
    }
}

@Composable
private fun OnlineChessGame(
    activeGame: ActiveOnlineGame,
    hubLanguage: HubLanguage,
    hubTheme: HubTheme,
    onlineViewModel: OnlineViewModel
) {
    val scope = rememberCoroutineScope()
    val coreMode = if (activeGame.mode == OnlinePlayMode.USERS_VS_CPU) {
        com.chessonly.core.GameMode.VS_AI
    } else {
        com.chessonly.core.GameMode.TWO_PLAYERS
    }
    var controller by remember(activeGame) {
        mutableStateOf(
            com.chessonly.core.GameController(
                mode = coreMode,
                aiDifficulty = com.chessonly.core.AiDifficulty.valueOf(activeGame.difficulty.name),
                humanColor = com.chessonly.core.PieceColor.WHITE
            )
        )
    }
    var state by remember(activeGame) { mutableStateOf(controller.state) }
    var isAiThinking by remember { mutableStateOf(false) }
    var aiJob by remember(activeGame) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var isHintThinking by remember { mutableStateOf(false) }
    var recordedGameOver by remember(activeGame) { mutableStateOf(false) }
    val startedAtMs = remember(activeGame) { System.currentTimeMillis() }

    LaunchedEffect(state.isGameOver) {
        if (state.isGameOver && !recordedGameOver) {
            recordedGameOver = true
            val outcome = when (state.status) {
                com.chessonly.core.GameStatus.WHITE_WON -> {
                    if (activeGame.mode == OnlinePlayMode.USERS_VS_CPU || activeGame.isHost) {
                        OnlineGameOutcome.WIN
                    } else {
                        OnlineGameOutcome.LOSS
                    }
                }
                com.chessonly.core.GameStatus.BLACK_WON -> {
                    if (activeGame.mode == OnlinePlayMode.VS_FRIEND && !activeGame.isHost) {
                        OnlineGameOutcome.WIN
                    } else {
                        OnlineGameOutcome.LOSS
                    }
                }
                else -> OnlineGameOutcome.DRAW
            }
            val elapsed = ((System.currentTimeMillis() - startedAtMs) / 1000L).coerceAtLeast(1L)
            onlineViewModel.recordOnlineGameResult(
                game = PlayWithMyGame.CHESS,
                mode = activeGame.mode,
                outcome = outcome,
                durationSeconds = elapsed,
                detailCount = state.history.size
            )
        } else if (!state.isGameOver) {
            recordedGameOver = false
        }
    }

    fun sendMove(move: com.chessonly.core.ChessMove) {
        val msg = JSONObject()
            .put("type", "chess_move")
            .put("fr", move.from.row)
            .put("fc", move.from.col)
            .put("tr", move.to.row)
            .put("tc", move.to.col)
        move.promotion?.let { msg.put("promo", it.name) }
        onlineViewModel.sendP2pMessage(msg)
    }

    fun triggerHostAiIfNeeded() {
        if (activeGame.mode == OnlinePlayMode.USERS_VS_CPU &&
            activeGame.isHost &&
            controller.isAiTurn()
        ) {
            aiJob?.cancel()
            isAiThinking = true
            aiJob = scope.launch {
                try {
                    delay(280L)
                    val aiMove = withContext(Dispatchers.Default) { controller.playAiTurn() }
                    state = controller.state
                    if (aiMove != null) {
                        sendMove(aiMove)
                    }
                } finally {
                    isAiThinking = false
                }
            }
        }
    }

    LaunchedEffect(activeGame) {
        onlineViewModel.p2pMessages.collect { msg ->
            when (msg.optString("type")) {
                "chess_move" -> {
                    val from = com.chessonly.core.Square(msg.getInt("fr"), msg.getInt("fc"))
                    val to = com.chessonly.core.Square(msg.getInt("tr"), msg.getInt("tc"))
                    val promo = msg.optString("promo", "")
                        .takeIf { it.isNotBlank() }
                        ?.let { runCatching { com.chessonly.core.PieceType.valueOf(it) }.getOrNull() }
                    controller.applyRemoteMove(from, to, promo)
                    state = controller.state
                    triggerHostAiIfNeeded()
                }
                "chess_reset" -> {
                    aiJob?.cancel()
                    aiJob = null
                    isAiThinking = false
                    controller.reset()
                    state = controller.state
                }
            }
        }
    }

    val isMyTurn: Boolean = when (activeGame.mode) {
        OnlinePlayMode.VS_FRIEND -> {
            val myColor = if (activeGame.isHost) com.chessonly.core.PieceColor.WHITE else com.chessonly.core.PieceColor.BLACK
            state.currentPlayer == myColor
        }
        else -> state.currentPlayer == com.chessonly.core.PieceColor.WHITE
    }

    val strings = com.chessonly.app.ui.stringsFor(
        if (hubLanguage == HubLanguage.PL) com.chessonly.core.Language.PL else com.chessonly.core.Language.EN
    )
    val chessTheme = com.chessonly.core.AppTheme.valueOf(hubTheme.name)

    com.chessonly.app.ui.theme.ChessOnlyTheme(appTheme = chessTheme) {
        com.chessonly.app.ui.GameScreen(
            state = state,
            settings = com.chessonly.core.GameSettings(theme = chessTheme),
            strings = strings,
            isAiThinking = isAiThinking,
            isHintThinking = isHintThinking,
            forceFlipBoard = activeGame.mode == OnlinePlayMode.VS_FRIEND && !activeGame.isHost,
            onBack = { onlineViewModel.returnToSharedLobby(notifyPeer = true) },
            onOpenSettings = {},
            onTogglePause = {
                controller.togglePause()
                state = controller.state
            },
            onSquareTapped = { sq ->
                if (!isMyTurn || isAiThinking || isHintThinking) return@GameScreen false
                val prevCount = controller.state.history.size
                val handled = controller.onSquareTapped(sq)
                state = controller.state
                if (state.history.size > prevCount) {
                    state.lastMove?.let { sendMove(it) }
                    triggerHostAiIfNeeded()
                }
                handled
            },
            onSelectPromotion = { pt ->
                if (!isMyTurn || isAiThinking) return@GameScreen
                val prevCount = controller.state.history.size
                if (controller.selectPromotion(pt)) {
                    state = controller.state
                    if (state.history.size > prevCount) {
                        state.lastMove?.let { sendMove(it) }
                        triggerHostAiIfNeeded()
                    }
                }
            },
            onCancelPromotion = {
                controller.cancelPromotion()
                state = controller.state
            },
            onUndo = {},
            onRequestHint = {
                if (!isMyTurn || isAiThinking || isHintThinking || state.isPaused || state.isGameOver) return@GameScreen
                isHintThinking = true
                scope.launch {
                    withContext(Dispatchers.Default) { controller.requestHint() }
                    state = controller.state
                    isHintThinking = false
                }
            },
            onDismissHint = {
                controller.dismissHint()
                state = controller.state
            },
            onRestart = {
                aiJob?.cancel()
                aiJob = null
                isAiThinking = false
                controller.reset()
                state = controller.state
                onlineViewModel.sendP2pMessage(JSONObject().put("type", "chess_reset"))
            }
        )
    }
}

@Composable
private fun OnlineJumpGame(
    activeGame: ActiveOnlineGame,
    hubLanguage: HubLanguage,
    hubTheme: HubTheme,
    onlineViewModel: OnlineViewModel
) {
    val isHost = activeGame.isHost
    val engine = remember(activeGame) {
        com.jumponly.core.JumpEngine(
            initialLevelIndex = 1,
            mode = com.jumponly.core.GameMode.COOP_ONLINE,
            p1Character = com.jumponly.core.HeroCharacter.MILO,
            p2Character = com.jumponly.core.HeroCharacter.LUMI
        )
    }
    // The control choice (stick / 4 buttons) also applies in co-op — we take it from the Jump Bros settings.
    val jumpContext = LocalContext.current
    val jumpRepo = remember(jumpContext) { JumpRepository(jumpContext.applicationContext) }
    val jumpSettings by jumpRepo.settingsFlow.collectAsStateWithLifecycle(initialValue = GameSettings())

    var remoteGuestInput by remember(activeGame) { mutableStateOf(com.jumponly.core.PlayerInput.IDLE) }
    // We keep the send-timing counter outside Compose state — otherwise it forced recomposition every ~24 ms.
    val snapClock = remember(activeGame) { longArrayOf(0L) }
    val snapSeq = remember(activeGame) { intArrayOf(0) }
    var lastSnapSeqApplied by remember(activeGame) { mutableIntStateOf(-1) }
    var soundEnabled by remember { mutableStateOf(true) }
    var recordedVictory by remember(activeGame) { mutableStateOf(false) }
    val startedAtMs = remember(activeGame) { System.currentTimeMillis() }

    LaunchedEffect(activeGame) {
        onlineViewModel.p2pMessages.collect { msg ->
            when (msg.optString("type")) {
                "jump_in" -> {
                    if (isHost) {
                        remoteGuestInput = com.jumponly.core.PlayerInput.decode(msg.optString("d", "00000"))
                        // new input -> send the state immediately, without waiting for the next send tick
                        snapClock[0] = 0L
                    }
                }
                "jump_snap" -> {
                    if (!isHost) {
                        // Channel without retransmission: packets can overtake each other, so we take only the newer ones.
                        val seq = msg.optInt("q", -1)
                        if (seq < 0 || seq > lastSnapSeqApplied) {
                            lastSnapSeqApplied = seq
                            engine.applySnapshot(msg.optString("s", ""), smooth = true)
                            if (engine.status == com.jumponly.core.GameStatus.PLAYING) {
                                recordedVictory = false
                            }
                        }
                    }
                }
                "jump_tp" -> {
                    if (isHost) {
                        engine.teleportToPartner(msg.optInt("id", 2))
                    }
                }
                "jump_next" -> {
                    if (isHost) engine.nextLevel()
                }
                "jump_reset" -> {
                    if (isHost) {
                        recordedVictory = false
                        if (engine.status == com.jumponly.core.GameStatus.VICTORY) {
                            engine.restartFromBeginning()
                        } else {
                            engine.restartRun()
                        }
                    }
                }
            }
        }
    }

    val strings = com.jumponly.app.ui.stringsFor(
        if (hubLanguage == HubLanguage.PL) com.jumponly.core.Language.PL else com.jumponly.core.Language.EN
    )
    val jumpTheme = com.jumponly.core.AppTheme.valueOf(hubTheme.name)

    com.jumponly.app.ui.theme.JumpOnlyTheme(appTheme = jumpTheme) {
        com.jumponly.app.ui.GameScreen(
            engine = engine,
            strings = strings,
            localPlayerId = if (isHost) 1 else 2,
            isGuestControlled = !isHost,
            controlScheme = jumpSettings.controls,
            soundEnabled = soundEnabled,
            onToggleSound = { soundEnabled = !soundEnabled },
            onBack = { onlineViewModel.returnToSharedLobby(notifyPeer = true) },
            onRestartLevel = {
                if (isHost) {
                    recordedVictory = false
                    if (engine.status == com.jumponly.core.GameStatus.VICTORY) engine.restartFromBeginning()
                    else engine.restartRun()
                } else {
                    // Discrete control message: MUST go over the reliable channel,
                    // otherwise a lost packet leaves host and guest permanently out of sync.
                    onlineViewModel.sendP2pMessage(JSONObject().put("type", "jump_reset"))
                }
            },
            onNextLevel = {
                if (isHost) engine.nextLevel()
                else onlineViewModel.sendP2pMessage(JSONObject().put("type", "jump_next"))
            },
            onTeleportToPartner = {
                if (isHost) {
                    engine.teleportToPartner(1)
                } else {
                    onlineViewModel.sendP2pMessage(JSONObject().put("type", "jump_tp").put("id", 2))
                }
            },
            onLocalInputChanged = { input ->
                if (!isHost) {
                    onlineViewModel.sendP2pGameMessage(
                        JSONObject()
                            .put("type", "jump_in")
                            .put("d", input.encode())
                    )
                }
            },
            remoteInputProvider = { remoteGuestInput },
            onLevelCleared = { idx, _, _, _ ->
                if (!recordedVictory && idx >= com.jumponly.core.Levels.ALL.size &&
                    engine.status == com.jumponly.core.GameStatus.VICTORY
                ) {
                    recordedVictory = true
                    val elapsed = ((System.currentTimeMillis() - startedAtMs) / 1000L).coerceAtLeast(1L)
                    onlineViewModel.recordOnlineGameResult(
                        game = PlayWithMyGame.JUMP,
                        mode = OnlinePlayMode.COOP,
                        outcome = OnlineGameOutcome.WIN,
                        durationSeconds = elapsed,
                        detailCount = engine.coins
                    )
                }
            },
            onHostStepFrame = if (isHost) {
                {
                    val now = System.currentTimeMillis()
                    if (now - snapClock[0] >= JUMP_SNAPSHOT_INTERVAL_MS) {
                        snapClock[0] = now
                        snapSeq[0] += 1
                        // Snapshots are the core of synchronization: they must reach the guest without packet
                        // loss. The gameplay channel (maxRetransmits=0) loses packets and causes
                        // the guest's image to "tear" — so we send through a reliable channel.
                        onlineViewModel.sendP2pMessage(
                            JSONObject()
                                .put("type", "jump_snap")
                                .put("q", snapSeq[0])
                                .put("t", now)
                                .put("s", engine.encodeSnapshot())
                        )
                    }
                }
            } else null
        )
    }
}

@Composable
private fun OnlineWordsCoopGame(
    activeGame: ActiveOnlineGame,
    hubLanguage: HubLanguage,
    hubTheme: HubTheme,
    onlineViewModel: OnlineViewModel
) {
    val lang = if (hubLanguage == HubLanguage.PL) com.wordsonly.core.Language.PL else com.wordsonly.core.Language.EN
    var seed by remember(activeGame) { mutableLongStateOf(if (activeGame.isHost) Random.nextLong() else 42L) }
    val controller = remember(seed, lang, activeGame.difficulty) {
        val board = com.wordsonly.core.WordSearchGenerator(Random(seed)).generate(
            difficulty = com.wordsonly.core.Difficulty.valueOf(activeGame.difficulty.name),
            category = com.wordsonly.core.WordCategory.RANDOM,
            language = lang
        )
        com.wordsonly.core.GameController(board)
    }
    val latestController by rememberUpdatedState(controller)
    var state by remember(activeGame) { mutableStateOf(controller.state) }
    var remoteSelection by remember(activeGame) {
        mutableStateOf<Pair<com.wordsonly.core.GridPos, com.wordsonly.core.GridPos>?>(null)
    }
    var recordedCompleted by remember(controller) { mutableStateOf(false) }
    val startedAtMs = remember(controller) { System.currentTimeMillis() }

    LaunchedEffect(controller) {
        state = controller.state
        remoteSelection = null
    }

    LaunchedEffect(state.isCompleted) {
        if (state.isCompleted && !recordedCompleted) {
            recordedCompleted = true
            val elapsed = ((System.currentTimeMillis() - startedAtMs) / 1000L).coerceAtLeast(1L)
            onlineViewModel.recordOnlineGameResult(
                game = PlayWithMyGame.WORDS,
                mode = activeGame.mode,
                outcome = OnlineGameOutcome.COMPLETED,
                durationSeconds = elapsed,
                detailCount = state.totalWords
            )
        }
    }

    LaunchedEffect(activeGame, seed) {
        if (activeGame.isHost) {
            delay(150L)
            onlineViewModel.sendP2pMessage(JSONObject().put("type", "words_seed").put("seed", seed))
        }
    }

    LaunchedEffect(activeGame) {
        if (!activeGame.isHost) {
            onlineViewModel.sendP2pMessage(JSONObject().put("type", "words_seed_req"))
        }
        onlineViewModel.p2pMessages.collect { msg ->
            when (msg.optString("type")) {
                "words_seed_req" -> {
                    if (activeGame.isHost) {
                        onlineViewModel.sendP2pMessage(JSONObject().put("type", "words_seed").put("seed", seed))
                    }
                }
                "words_seed" -> {
                    remoteSelection = null
                    seed = msg.getLong("seed")
                }
                "words_sel" -> {
                    remoteSelection = null
                    val start = com.wordsonly.core.GridPos(msg.getInt("sr"), msg.getInt("sc"))
                    val end = com.wordsonly.core.GridPos(msg.getInt("er"), msg.getInt("ec"))
                    val ctrl = latestController
                    ctrl.submitSelection(start, end)
                    state = ctrl.state
                }
                "words_drag" -> {
                    val start = com.wordsonly.core.GridPos(msg.getInt("sr"), msg.getInt("sc"))
                    val end = com.wordsonly.core.GridPos(msg.getInt("er"), msg.getInt("ec"))
                    remoteSelection = start to end
                }
                "words_drag_clear" -> {
                    remoteSelection = null
                }
            }
        }
    }

    val strings = com.wordsonly.app.ui.stringsFor(lang)
    val wordsTheme = com.wordsonly.core.AppTheme.valueOf(hubTheme.name)

    com.wordsonly.app.ui.theme.WordsOnlyTheme(appTheme = wordsTheme) {
        com.wordsonly.app.ui.GameScreen(
            state = state,
            settings = com.wordsonly.core.GameSettings(uiLanguage = lang, puzzleLanguage = lang, theme = wordsTheme),
            strings = strings,
            onBack = { onlineViewModel.returnToSharedLobby(notifyPeer = true) },
            onOpenSettings = {},
            onTogglePause = {
                controller.togglePause()
                state = controller.state
            },
            onRequestHint = {
                controller.requestHint()
                state = controller.state
            },
            onRestart = {
                val nextSeed = Random.nextLong()
                seed = nextSeed
                onlineViewModel.sendP2pMessage(JSONObject().put("type", "words_seed").put("seed", nextSeed))
            },
            onNextPuzzle = {
                val nextSeed = Random.nextLong()
                seed = nextSeed
                onlineViewModel.sendP2pMessage(JSONObject().put("type", "words_seed").put("seed", nextSeed))
            },
            onSubmitSelection = { start, end ->
                val res = controller.submitSelection(start, end)
                state = controller.state
                if (res.outcome == com.wordsonly.core.SelectionOutcome.FOUND) {
                    onlineViewModel.sendP2pMessage(
                        JSONObject()
                            .put("type", "words_sel")
                            .put("sr", start.row)
                            .put("sc", start.col)
                            .put("er", end.row)
                            .put("ec", end.col)
                    )
                }
                res
            },
            remoteDragSelection = remoteSelection,
            onActiveSelectionChanged = { start, end ->
                if (start != null && end != null) {
                    onlineViewModel.sendP2pMessage(
                        JSONObject()
                            .put("type", "words_drag")
                            .put("sr", start.row)
                            .put("sc", start.col)
                            .put("er", end.row)
                            .put("ec", end.col)
                    )
                } else {
                    onlineViewModel.sendP2pMessage(JSONObject().put("type", "words_drag_clear"))
                }
            }
        )
    }
}

@Composable
private fun OnlineSudokuCoopGame(
    activeGame: ActiveOnlineGame,
    hubLanguage: HubLanguage,
    hubTheme: HubTheme,
    onlineViewModel: OnlineViewModel
) {
    var seed by remember(activeGame) { mutableLongStateOf(if (activeGame.isHost) Random.nextLong() else 42L) }
    val controller = remember(seed, activeGame.difficulty) {
        val sudokuDiff = com.sudokuonly.core.model.Difficulty.valueOf(activeGame.difficulty.name)
        val generated = com.sudokuonly.core.engine.SudokuGenerator()
            .generate(sudokuDiff, Random(seed))
        com.sudokuonly.core.engine.GameController(
            initialBoard = generated.puzzle,
            solution = generated.solution,
            difficulty = sudokuDiff
        )
    }
    val latestController by rememberUpdatedState(controller)
    var state by remember(activeGame) { mutableStateOf(controller.state) }
    var remoteSelected by remember(activeGame) {
        mutableStateOf<com.sudokuonly.core.model.Position?>(null)
    }
    var recordedCompleted by remember(controller) { mutableStateOf(false) }
    val startedAtMs = remember(controller) { System.currentTimeMillis() }

    LaunchedEffect(controller) {
        state = controller.state
        remoteSelected = null
    }

    LaunchedEffect(state.status) {
        if (state.status == com.sudokuonly.core.model.GameStatus.WON && !recordedCompleted) {
            recordedCompleted = true
            val elapsed = ((System.currentTimeMillis() - startedAtMs) / 1000L).coerceAtLeast(1L)
            onlineViewModel.recordOnlineGameResult(
                game = PlayWithMyGame.SUDOKU,
                mode = activeGame.mode,
                outcome = OnlineGameOutcome.COMPLETED,
                durationSeconds = elapsed,
                detailCount = state.mistakes
            )
        }
    }

    LaunchedEffect(activeGame, seed) {
        if (activeGame.isHost) {
            delay(150L)
            onlineViewModel.sendP2pMessage(JSONObject().put("type", "sudoku_seed").put("seed", seed))
        }
    }

    LaunchedEffect(activeGame) {
        if (!activeGame.isHost) {
            onlineViewModel.sendP2pMessage(JSONObject().put("type", "sudoku_seed_req"))
        }
        onlineViewModel.p2pMessages.collect { msg ->
            when (msg.optString("type")) {
                "sudoku_seed_req" -> {
                    if (activeGame.isHost) {
                        onlineViewModel.sendP2pMessage(JSONObject().put("type", "sudoku_seed").put("seed", seed))
                    }
                }
                "sudoku_seed" -> {
                    remoteSelected = null
                    seed = msg.getLong("seed")
                }
                "sudoku_select" -> {
                    val r = msg.optInt("r", -1)
                    val c = msg.optInt("c", -1)
                    remoteSelected = if (r in 0..8 && c in 0..8) {
                        com.sudokuonly.core.model.Position(r, c)
                    } else {
                        null
                    }
                }
                "sudoku_cell" -> {
                    val pos = com.sudokuonly.core.model.Position(msg.getInt("r"), msg.getInt("c"))
                    val value = msg.getInt("v")
                    val ctrl = latestController
                    val prevSelected = ctrl.state.selectedPosition
                    ctrl.selectCell(pos)
                    if (value == 0) ctrl.eraseSelected() else ctrl.inputNumber(value)
                    if (prevSelected != null) {
                        ctrl.selectCell(prevSelected)
                    }
                    remoteSelected = pos
                    state = ctrl.state
                }
            }
        }
    }

    val sudokuLang = if (hubLanguage == HubLanguage.PL) com.sudokuonly.core.model.AppLanguage.PL else com.sudokuonly.core.model.AppLanguage.EN
    val sudokuTheme = com.sudokuonly.core.model.AppTheme.valueOf(hubTheme.name)
    val strings = com.sudokuonly.app.ui.i18n.stringsFor(sudokuLang)

    CompositionLocalProvider(com.sudokuonly.app.ui.i18n.LocalAppStrings provides strings) {
        com.sudokuonly.app.ui.theme.SudokuOnlyTheme(appTheme = sudokuTheme) {
            com.sudokuonly.app.ui.screens.GameScreen(
                gameState = state,
                settings = com.sudokuonly.core.model.GameSettings(
                    language = sudokuLang,
                    theme = sudokuTheme,
                    mistakeLimitEnabled = false
                ),
                remainingCounts = controller.remainingCounts(),
                activeHint = null,
                onSelectCell = { pos ->
                    controller.selectCell(pos)
                    state = controller.state
                    onlineViewModel.sendP2pMessage(
                        JSONObject()
                            .put("type", "sudoku_select")
                            .put("r", pos.row)
                            .put("c", pos.col)
                    )
                },
                onInputNumber = { num ->
                    val sel = state.selectedPosition
                    controller.inputNumber(num)
                    state = controller.state
                    if (sel != null && !state.notesMode) {
                        onlineViewModel.sendP2pMessage(
                            JSONObject()
                                .put("type", "sudoku_cell")
                                .put("r", sel.row)
                                .put("c", sel.col)
                                .put("v", num)
                        )
                    }
                },
                onErase = {
                    val sel = state.selectedPosition
                    controller.eraseSelected()
                    state = controller.state
                    if (sel != null) {
                        onlineViewModel.sendP2pMessage(
                            JSONObject()
                                .put("type", "sudoku_cell")
                                .put("r", sel.row)
                                .put("c", sel.col)
                                .put("v", 0)
                        )
                    }
                },
                onToggleNotes = {
                    controller.toggleNotesMode()
                    state = controller.state
                },
                onUndo = {
                    controller.undo()
                    state = controller.state
                },
                onRedo = {
                    controller.redo()
                    state = controller.state
                },
                onRequestHint = {},
                onApplyHint = {},
                onDismissHint = {},
                onTogglePause = {
                    controller.togglePause()
                    state = controller.state
                },
                onContinueWithoutLimit = {},
                onNewGameSameDifficulty = {
                    val nextSeed = Random.nextLong()
                    seed = nextSeed
                    onlineViewModel.sendP2pMessage(JSONObject().put("type", "sudoku_seed").put("seed", nextSeed))
                },
                onOpenSettings = {},
                onBackHome = { onlineViewModel.returnToSharedLobby(notifyPeer = true) },
                remoteSelectedPosition = remoteSelected
            )
        }
    }
}

@Composable
private fun OnlineDrawingCoopGame(
    activeGame: ActiveOnlineGame,
    hubLanguage: HubLanguage,
    hubTheme: HubTheme,
    onlineViewModel: OnlineViewModel
) {
    val controller = remember(activeGame) { com.drawonly.app.ui.DrawingBoardController() }
    var strokes by remember(activeGame) { mutableStateOf<List<com.drawonly.app.ui.DrawStroke>>(emptyList()) }
    var allPagesStrokes by remember(activeGame) {
        mutableStateOf<List<List<com.drawonly.app.ui.DrawStroke>>>(listOf(emptyList()))
    }
    var currentPageIndex by remember(activeGame) { androidx.compose.runtime.mutableIntStateOf(0) }
    var pageCount by remember(activeGame) { androidx.compose.runtime.mutableIntStateOf(1) }
    var canUndo by remember(activeGame) { mutableStateOf(false) }
    var canRedo by remember(activeGame) { mutableStateOf(false) }
    var remoteLiveStroke by remember(activeGame) { mutableStateOf<com.drawonly.app.ui.DrawStroke?>(null) }

    fun syncState() {
        strokes = controller.strokes
        allPagesStrokes = controller.allPagesStrokes
        currentPageIndex = controller.currentPageIndex
        pageCount = controller.pageCount
        canUndo = controller.canUndo
        canRedo = controller.canRedo
    }

    LaunchedEffect(activeGame) {
        onlineViewModel.p2pMessages.collect { msg ->
            when (msg.optString("type")) {
                "draw_live" -> {
                    val strokeObj = msg.optJSONObject("stroke")
                    remoteLiveStroke = strokeObj?.let { com.drawonly.app.ui.DrawStroke.fromJson(it) }
                }
                "draw_live_clear" -> {
                    remoteLiveStroke = null
                }
                "draw_stroke" -> {
                    remoteLiveStroke = null
                    val strokeObj = msg.optJSONObject("stroke") ?: return@collect
                    val stroke = com.drawonly.app.ui.DrawStroke.fromJson(strokeObj) ?: return@collect
                    controller.addStroke(stroke)
                    syncState()
                }
                "draw_undo" -> {
                    val strokeId = msg.optString("id")
                    if (strokeId.isNotBlank()) {
                        controller.undoById(strokeId)
                    } else {
                        controller.undo()
                    }
                    syncState()
                }
                "draw_clear" -> {
                    remoteLiveStroke = null
                    controller.clear()
                    syncState()
                }
                "draw_new_page" -> {
                    remoteLiveStroke = null
                    val targetPage = msg.optInt("page", controller.pageCount)
                    controller.ensureAndGoToPage(targetPage)
                    syncState()
                }
                "draw_switch_page" -> {
                    remoteLiveStroke = null
                    val targetPage = msg.optInt("page", 0)
                    controller.ensureAndGoToPage(targetPage)
                    syncState()
                }
            }
        }
    }

    com.playwithmy.app.ui.PlayWithMyTheme(hubTheme) {
        com.drawonly.app.ui.DrawingScreen(
            isPl = hubLanguage == HubLanguage.PL,
            strokes = strokes,
            canUndo = canUndo,
            canRedo = canRedo,
            currentPageIndex = currentPageIndex,
            pageCount = pageCount,
            allPagesStrokes = allPagesStrokes,
            remoteLiveStroke = remoteLiveStroke,
            isOnlineCoop = true,
            onBack = { onlineViewModel.returnToSharedLobby(notifyPeer = true) },
            onCommitStroke = { stroke ->
                controller.addStroke(stroke)
                syncState()
                onlineViewModel.sendP2pMessage(
                    JSONObject()
                        .put("type", "draw_stroke")
                        .put("stroke", stroke.toJson())
                )
            },
            onLiveStrokeChanged = { live ->
                if (live != null) {
                    onlineViewModel.sendP2pMessage(
                        JSONObject()
                            .put("type", "draw_live")
                            .put("stroke", live.toJson())
                    )
                } else {
                    onlineViewModel.sendP2pMessage(JSONObject().put("type", "draw_live_clear"))
                }
            },
            onUndo = {
                val removed = controller.undo()
                syncState()
                if (removed != null) {
                    onlineViewModel.sendP2pMessage(
                        JSONObject()
                            .put("type", "draw_undo")
                            .put("id", removed.id)
                    )
                }
            },
            onRedo = {
                val restored = controller.redo()
                syncState()
                if (restored != null) {
                    onlineViewModel.sendP2pMessage(
                        JSONObject()
                            .put("type", "draw_stroke")
                            .put("stroke", restored.toJson())
                    )
                }
            },
            onClear = {
                controller.clear()
                syncState()
                onlineViewModel.sendP2pMessage(JSONObject().put("type", "draw_clear"))
            },
            onNewPage = {
                remoteLiveStroke = null
                val newIndex = controller.addNewPage()
                syncState()
                onlineViewModel.sendP2pMessage(
                    JSONObject()
                        .put("type", "draw_new_page")
                        .put("page", newIndex)
                )
            },
            onPreviousPage = {
                if (controller.previousPage()) {
                    remoteLiveStroke = null
                    syncState()
                    onlineViewModel.sendP2pMessage(
                        JSONObject()
                            .put("type", "draw_switch_page")
                            .put("page", controller.currentPageIndex)
                    )
                }
            },
            onNextPage = {
                if (controller.nextPage()) {
                    remoteLiveStroke = null
                    syncState()
                    onlineViewModel.sendP2pMessage(
                        JSONObject()
                            .put("type", "draw_switch_page")
                            .put("page", controller.currentPageIndex)
                    )
                }
            }
        )
    }
}

@Composable
private fun OnlineWowCoopGame(
    activeGame: ActiveOnlineGame,
    hubLanguage: HubLanguage,
    hubTheme: HubTheme,
    onlineViewModel: OnlineViewModel
) {
    val lang = if (hubLanguage == HubLanguage.PL) com.wordsonly.core.Language.PL else com.wordsonly.core.Language.EN
    var seed by remember(activeGame) { mutableLongStateOf(if (activeGame.isHost) Random.nextLong() else 42L) }
    val controller = remember(seed, lang, activeGame.difficulty) {
        val wowDiff = com.wordsonly.core.Difficulty.valueOf(activeGame.difficulty.name)
        val level = com.wordsonly.core.WordsOfWondersGenerator(Random(seed)).generate(lang, wowDiff)
        com.wordsonly.core.WordsOfWondersController(level)
    }
    val latestController by rememberUpdatedState(controller)
    var state by remember(activeGame) { mutableStateOf(controller.state) }
    var remotePreview by remember(activeGame) { mutableStateOf("") }
    var recordedCompleted by remember(controller) { mutableStateOf(false) }
    val startedAtMs = remember(controller) { System.currentTimeMillis() }

    LaunchedEffect(controller) {
        state = controller.state
        remotePreview = ""
    }

    LaunchedEffect(state.isCompleted) {
        if (state.isCompleted && !recordedCompleted) {
            recordedCompleted = true
            val elapsed = ((System.currentTimeMillis() - startedAtMs) / 1000L).coerceAtLeast(1L)
            onlineViewModel.recordOnlineGameResult(
                game = PlayWithMyGame.WOW,
                mode = activeGame.mode,
                outcome = OnlineGameOutcome.COMPLETED,
                durationSeconds = elapsed,
                detailCount = state.level.targetWords.size
            )
        }
    }

    LaunchedEffect(activeGame, seed) {
        if (activeGame.isHost) {
            delay(150L)
            onlineViewModel.sendP2pMessage(JSONObject().put("type", "wow_seed").put("seed", seed))
        }
    }

    LaunchedEffect(activeGame) {
        if (!activeGame.isHost) {
            onlineViewModel.sendP2pMessage(JSONObject().put("type", "wow_seed_req"))
        }
        onlineViewModel.p2pMessages.collect { msg ->
            when (msg.optString("type")) {
                "wow_seed_req" -> {
                    if (activeGame.isHost) {
                        onlineViewModel.sendP2pMessage(JSONObject().put("type", "wow_seed").put("seed", seed))
                    }
                }
                "wow_seed" -> {
                    remotePreview = ""
                    seed = msg.getLong("seed")
                }
                "wow_word" -> {
                    remotePreview = ""
                    val ctrl = latestController
                    ctrl.submitWord(msg.optString("word"))
                    state = ctrl.state
                }
                "wow_hint" -> {
                    val ctrl = latestController
                    ctrl.revealHint()
                    state = ctrl.state
                }
                "wow_preview" -> {
                    remotePreview = msg.optString("word", "")
                }
            }
        }
    }

    com.playwithmy.app.ui.PlayWithMyTheme(hubTheme) {
        com.wordsonly.app.ui.WordsOfWondersScreen(
            isPl = hubLanguage == HubLanguage.PL,
            state = state,
            remotePreviewWord = remotePreview,
            onBack = { onlineViewModel.returnToSharedLobby(notifyPeer = true) },
            onSubmitWord = { word ->
                val res = controller.submitWord(word)
                state = controller.state
                if (res == com.wordsonly.core.WowSubmitOutcome.FOUND ||
                    res == com.wordsonly.core.WowSubmitOutcome.BONUS_FOUND
                ) {
                    onlineViewModel.sendP2pMessage(JSONObject().put("type", "wow_word").put("word", word))
                }
                res
            },
            onLivePreviewChanged = { preview ->
                onlineViewModel.sendP2pMessage(JSONObject().put("type", "wow_preview").put("word", preview))
            },
            onShuffle = {
                controller.shuffleWheel()
                state = controller.state
            },
            onHint = {
                if (controller.revealHint() != null) {
                    state = controller.state
                    onlineViewModel.sendP2pMessage(JSONObject().put("type", "wow_hint"))
                }
            },
            onNextPuzzle = {
                val nextSeed = Random.nextLong()
                seed = nextSeed
                onlineViewModel.sendP2pMessage(JSONObject().put("type", "wow_seed").put("seed", nextSeed))
            }
        )
    }
}

@Composable
private fun OnlineTicTacToeGame(
    activeGame: ActiveOnlineGame,
    hubLanguage: HubLanguage,
    hubTheme: HubTheme,
    onlineViewModel: OnlineViewModel
) {
    val scope = rememberCoroutineScope()
    val coreMode = if (activeGame.mode == OnlinePlayMode.USERS_VS_CPU) {
        com.tictactoeonly.app.ui.TttMode.VS_AI
    } else {
        com.tictactoeonly.app.ui.TttMode.TWO_PLAYERS
    }
    val controller = remember(activeGame) {
        com.tictactoeonly.app.ui.TicTacToeController(
            mode = coreMode,
            difficulty = com.tictactoeonly.app.ui.TttDifficulty.valueOf(activeGame.difficulty.name)
        )
    }
    var state by remember(activeGame) { mutableStateOf(controller.state) }
    var isAiThinking by remember { mutableStateOf(false) }
    var recordedGameOver by remember(activeGame) { mutableStateOf(false) }
    val startedAtMs = remember(activeGame) { System.currentTimeMillis() }

    LaunchedEffect(state.isGameOver) {
        if (state.isGameOver && !recordedGameOver) {
            recordedGameOver = true
            val outcome = when (state.status) {
                com.tictactoeonly.app.ui.TttStatus.DRAW -> OnlineGameOutcome.DRAW
                com.tictactoeonly.app.ui.TttStatus.X_WON -> {
                    if (activeGame.mode == OnlinePlayMode.USERS_VS_CPU || activeGame.isHost) {
                        OnlineGameOutcome.WIN
                    } else {
                        OnlineGameOutcome.LOSS
                    }
                }
                com.tictactoeonly.app.ui.TttStatus.O_WON -> {
                    if (activeGame.mode == OnlinePlayMode.VS_FRIEND && !activeGame.isHost) {
                        OnlineGameOutcome.WIN
                    } else {
                        OnlineGameOutcome.LOSS
                    }
                }
                else -> OnlineGameOutcome.DRAW
            }
            val elapsed = ((System.currentTimeMillis() - startedAtMs) / 1000L).coerceAtLeast(1L)
            onlineViewModel.recordOnlineGameResult(
                game = PlayWithMyGame.TICTACTOE,
                mode = activeGame.mode,
                outcome = outcome,
                durationSeconds = elapsed,
                detailCount = state.moveHistory.size
            )
        } else if (!state.isGameOver) {
            recordedGameOver = false
        }
    }

    fun triggerHostAiIfNeeded() {
        if (activeGame.mode == OnlinePlayMode.USERS_VS_CPU &&
            activeGame.isHost &&
            !controller.state.isGameOver &&
            controller.state.currentTurn == com.tictactoeonly.app.ui.TttMark.O
        ) {
            isAiThinking = true
            scope.launch {
                delay(280L)
                val aiMove = withContext(Dispatchers.Default) { controller.playAiTurn() }
                state = controller.state
                isAiThinking = false
                if (aiMove != null) {
                    onlineViewModel.sendP2pMessage(
                        JSONObject().put("type", "ttt_move").put("idx", aiMove)
                    )
                }
            }
        }
    }

    /** The sign whose moves we expect from the other side (to validate incoming moves). */
    val peerMark = when (activeGame.mode) {
        OnlinePlayMode.VS_FRIEND ->
            if (activeGame.isHost) com.tictactoeonly.app.ui.TttMark.O else com.tictactoeonly.app.ui.TttMark.X
        else ->
            if (activeGame.isHost) com.tictactoeonly.app.ui.TttMark.X else com.tictactoeonly.app.ui.TttMark.O
    }

    LaunchedEffect(activeGame) {
        onlineViewModel.p2pMessages.collect { msg ->
            when (msg.optString("type")) {
                "ttt_move" -> {
                    val idx = msg.optInt("idx", -1)
                    // We guard against inserting moves into a foreign queue (the host may have access to the guest's game).
                    if (idx in 0..8 && state.currentTurn == peerMark && controller.playCell(idx)) {
                        state = controller.state
                        triggerHostAiIfNeeded()
                    }
                }
                "ttt_reset" -> {
                    controller.newRound()
                    state = controller.state
                }
            }
        }
    }

    val isPl = hubLanguage == HubLanguage.PL
    val xLabel = when {
        activeGame.mode == OnlinePlayMode.USERS_VS_CPU -> if (isPl) "Wy (X)" else "Team (X)"
        activeGame.isHost -> if (isPl) "Ty (X)" else "You (X)"
        else -> if (isPl) "Znajomy (X)" else "Friend (X)"
    }
    val oLabel = when {
        activeGame.mode == OnlinePlayMode.USERS_VS_CPU -> if (isPl) "Komputer (O)" else "CPU (O)"
        !activeGame.isHost -> if (isPl) "Ty (O)" else "You (O)"
        else -> if (isPl) "Znajomy (O)" else "Friend (O)"
    }

    com.playwithmy.app.ui.PlayWithMyTheme(hubTheme) {
        com.tictactoeonly.app.ui.TicTacToeScreen(
            isPl = isPl,
            state = state,
            isAiThinking = isAiThinking,
            isOnline = true,
            xLabel = xLabel,
            oLabel = oLabel,
            onBack = { onlineViewModel.returnToSharedLobby(notifyPeer = true) },
            onCellClick = { idx ->
                val myTurn = when (activeGame.mode) {
                    OnlinePlayMode.VS_FRIEND -> {
                        val myMark = if (activeGame.isHost) com.tictactoeonly.app.ui.TttMark.X else com.tictactoeonly.app.ui.TttMark.O
                        state.currentTurn == myMark
                    }
                    else -> state.currentTurn == com.tictactoeonly.app.ui.TttMark.X
                }
                if (!myTurn || isAiThinking) return@TicTacToeScreen
                if (controller.playCell(idx)) {
                    state = controller.state
                    onlineViewModel.sendP2pMessage(JSONObject().put("type", "ttt_move").put("idx", idx))
                    triggerHostAiIfNeeded()
                }
            },
            onUndo = null,
            onNewRound = {
                controller.newRound()
                state = controller.state
                onlineViewModel.sendP2pMessage(JSONObject().put("type", "ttt_reset"))
            }
        )
    }
}

@Composable
private fun OnlineBattleshipGame(
    activeGame: ActiveOnlineGame,
    hubLanguage: HubLanguage,
    hubTheme: HubTheme,
    onlineViewModel: OnlineViewModel
) {
    var state by remember(activeGame) {
        mutableStateOf(
            com.battleshiponly.app.ui.BsGameState(
                phase = com.battleshiponly.app.ui.BsPhase.SETUP,
                playerBoard = com.battleshiponly.app.ui.BsBoard.randomFleet(),
                enemyBoard = com.battleshiponly.app.ui.BsBoard(),
                isPlayerTurn = activeGame.isHost,
                lastMessagePl = "Rozstaw flotę i kliknij Gotowy!",
                lastMessageEn = "Place your fleet and tap Ready!"
            )
        )
    }
    var localReady by remember(activeGame) { mutableStateOf(false) }
    var peerReady by remember(activeGame) { mutableStateOf(false) }
    var awaitingShotAck by remember(activeGame) { mutableStateOf(false) }
    var recordedGameOver by remember(activeGame) { mutableStateOf(false) }
    val startedAtMs = remember(activeGame) { System.currentTimeMillis() }

    fun maybeStartOnlineBattle() {
        if (localReady && peerReady && state.phase == com.battleshiponly.app.ui.BsPhase.SETUP) {
            state = state.copy(
                phase = com.battleshiponly.app.ui.BsPhase.PLAYING,
                isPlayerTurn = activeGame.isHost,
                lastMessagePl = if (activeGame.isHost) "Bitwa! Twoja kolej — strzelaj!" else "Bitwa! Kolej znajomego...",
                lastMessageEn = if (activeGame.isHost) "Battle! Your turn — fire!" else "Battle! Friend's turn..."
            )
        }
    }

    LaunchedEffect(state.phase) {
        if (state.isGameOver && !recordedGameOver) {
            recordedGameOver = true
            val outcome = if (state.phase == com.battleshiponly.app.ui.BsPhase.PLAYER_WON) {
                OnlineGameOutcome.WIN
            } else {
                OnlineGameOutcome.LOSS
            }
            val elapsed = ((System.currentTimeMillis() - startedAtMs) / 1000L).coerceAtLeast(1L)
            onlineViewModel.recordOnlineGameResult(
                game = PlayWithMyGame.BATTLESHIP,
                mode = activeGame.mode,
                outcome = outcome,
                durationSeconds = elapsed,
                detailCount = state.playerShots
            )
        } else if (!state.isGameOver) {
            recordedGameOver = false
        }
    }

    LaunchedEffect(activeGame) {
        onlineViewModel.p2pMessages.collect { msg ->
            when (msg.optString("type")) {
                "bs_ready" -> {
                    val wasPeerReady = peerReady
                    peerReady = true
                    if (localReady && !wasPeerReady) {
                        onlineViewModel.sendP2pMessage(JSONObject().put("type", "bs_ready"))
                    }
                    maybeStartOnlineBattle()
                }
                "bs_shot" -> {
                    // A shot from friends only enters their queue — protection against inserting shots into a foreign turn.
                    if (state.isPlayerTurn) return@collect
                    val pos = com.battleshiponly.app.ui.BsPos(msg.optInt("r", -1), msg.optInt("c", -1))
                    val res = state.playerBoard.receiveShot(pos) ?: return@collect
                    val (nextPlayerBoard, outcome) = res
                    val lost = outcome.allSunk
                    state = state.copy(
                        playerBoard = nextPlayerBoard,
                        phase = if (lost) com.battleshiponly.app.ui.BsPhase.ENEMY_WON else state.phase,
                        isPlayerTurn = if (lost) false else !outcome.hit,
                        enemyWins = state.enemyWins + if (lost) 1 else 0,
                        lastMessagePl = when {
                            lost -> "Przegrana — znajomy zatopił Twoją flotę!"
                            outcome.sunk -> "Znajomy zatopił Twój statek! Strzela dalej..."
                            outcome.hit -> "Znajomy trafił! Strzela dalej..."
                            else -> "Znajomy spudłował — Twoja kolej!"
                        },
                        lastMessageEn = when {
                            lost -> "Defeat — friend sank your fleet!"
                            outcome.sunk -> "Friend sank your ship! Shooting again..."
                            outcome.hit -> "Friend hit! Shooting again..."
                            else -> "Friend missed — your turn!"
                        }
                    )
                    val sunkArr = org.json.JSONArray()
                    outcome.sunkShipCells.forEach { c ->
                        sunkArr.put(org.json.JSONArray().put(c.row).put(c.col))
                    }
                    onlineViewModel.sendP2pMessage(
                        JSONObject()
                            .put("type", "bs_result")
                            .put("r", pos.row)
                            .put("c", pos.col)
                            .put("hit", outcome.hit)
                            .put("sunk", outcome.sunk)
                            .put("sunkCells", sunkArr)
                            .put("allSunk", outcome.allSunk)
                    )
                }
                "bs_result" -> {
                    // We activate the score only for our own shot that awaits confirmation.
                    if (!awaitingShotAck) return@collect
                    awaitingShotAck = false
                    val pos = com.battleshiponly.app.ui.BsPos(msg.optInt("r", -1), msg.optInt("c", -1))
                    val hit = msg.optBoolean("hit", false)
                    val sunk = msg.optBoolean("sunk", false)
                    val allSunk = msg.optBoolean("allSunk", false)
                    val sunkCells = mutableListOf<com.battleshiponly.app.ui.BsPos>()
                    val arr = msg.optJSONArray("sunkCells")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val pair = arr.optJSONArray(i) ?: continue
                            if (pair.length() >= 2) {
                                sunkCells.add(com.battleshiponly.app.ui.BsPos(pair.getInt(0), pair.getInt(1)))
                            }
                        }
                    }
                    val outcome = com.battleshiponly.app.ui.BsShotOutcome(
                        pos = pos,
                        hit = hit,
                        sunk = sunk,
                        sunkShipCells = sunkCells,
                        allSunk = allSunk
                    )
                    val nextEnemy = state.enemyBoard.applyRemoteShotResult(outcome)
                    state = state.copy(
                        enemyBoard = nextEnemy,
                        phase = if (allSunk) com.battleshiponly.app.ui.BsPhase.PLAYER_WON else state.phase,
                        isPlayerTurn = if (allSunk) false else hit,
                        playerShots = state.playerShots + 1,
                        playerHits = state.playerHits + if (hit) 1 else 0,
                        playerWins = state.playerWins + if (allSunk) 1 else 0,
                        lastMessagePl = when {
                            allSunk -> "Zwycięstwo! Zatopiłeś całą flotę znajomego!"
                            sunk -> "Trafiony zatopiony! Strzelasz dalej!"
                            hit -> "Trafiony! Strzelasz dalej!"
                            else -> "Pudło! Kolej znajomego..."
                        },
                        lastMessageEn = when {
                            allSunk -> "Victory! You sank your friend's fleet!"
                            sunk -> "Hit & Sunk! Shoot again!"
                            hit -> "Hit! Shoot again!"
                            else -> "Miss! Friend's turn..."
                        }
                    )
                }
                "bs_reset" -> {
                    localReady = false
                    peerReady = false
                    awaitingShotAck = false
                    state = state.copy(
                        phase = com.battleshiponly.app.ui.BsPhase.SETUP,
                        playerBoard = com.battleshiponly.app.ui.BsBoard.randomFleet(),
                        enemyBoard = com.battleshiponly.app.ui.BsBoard(),
                        isPlayerTurn = activeGame.isHost,
                        playerShots = 0,
                        playerHits = 0,
                        lastMessagePl = "Nowa runda — rozstaw flotę i kliknij Gotowy!",
                        lastMessageEn = "New match — place fleet and tap Ready!"
                    )
                }
            }
        }
    }

    val isPl = hubLanguage == HubLanguage.PL
    com.playwithmy.app.ui.PlayWithMyTheme(hubTheme) {
        com.battleshiponly.app.ui.BattleshipScreen(
            isPl = isPl,
            state = state,
            isOnline = true,
            waitingForOpponentReady = localReady && !peerReady,
            opponentLabel = if (isPl) "Znajomy" else "Friend",
            onBack = { onlineViewModel.returnToSharedLobby(notifyPeer = true) },
            onRandomizeFleet = {
                if (state.phase == com.battleshiponly.app.ui.BsPhase.SETUP && !localReady) {
                    state = state.copy(playerBoard = com.battleshiponly.app.ui.BsBoard.randomFleet())
                }
            },
            onClearFleet = {
                if (state.phase == com.battleshiponly.app.ui.BsPhase.SETUP && !localReady) {
                    state = state.copy(playerBoard = com.battleshiponly.app.ui.BsBoard())
                }
            },
            onToggleOrientation = {
                state = state.copy(placementHorizontal = !state.placementHorizontal)
            },
            onPlaceShipCell = { pos ->
                if (state.phase == com.battleshiponly.app.ui.BsPhase.SETUP && !localReady) {
                    val size = state.nextShipSizeToPlace ?: return@BattleshipScreen
                    val placed = state.playerBoard.placeShip(pos, size, state.placementHorizontal)
                    if (placed != null) {
                        state = state.copy(playerBoard = placed)
                    }
                }
            },
            onStartOrReady = {
                if (state.phase == com.battleshiponly.app.ui.BsPhase.SETUP && state.isFleetReady && !localReady) {
                    localReady = true
                    onlineViewModel.sendP2pMessage(JSONObject().put("type", "bs_ready"))
                    maybeStartOnlineBattle()
                }
            },
            onFireAtEnemy = { pos ->
                if (state.phase == com.battleshiponly.app.ui.BsPhase.PLAYING &&
                    state.isPlayerTurn &&
                    !awaitingShotAck &&
                    pos !in state.enemyBoard.shots
                ) {
                    awaitingShotAck = true
                    onlineViewModel.sendP2pMessage(
                        JSONObject()
                            .put("type", "bs_shot")
                            .put("r", pos.row)
                            .put("c", pos.col)
                    )
                }
            },
            onNewMatch = {
                localReady = false
                peerReady = false
                awaitingShotAck = false
                state = state.copy(
                    phase = com.battleshiponly.app.ui.BsPhase.SETUP,
                    playerBoard = com.battleshiponly.app.ui.BsBoard.randomFleet(),
                    enemyBoard = com.battleshiponly.app.ui.BsBoard(),
                    isPlayerTurn = activeGame.isHost,
                    playerShots = 0,
                    playerHits = 0,
                    lastMessagePl = "Nowa runda — rozstaw flotę i kliknij Gotowy!",
                    lastMessageEn = "New match — place fleet and tap Ready!"
                )
                onlineViewModel.sendP2pMessage(JSONObject().put("type", "bs_reset"))
            }
        )
    }
}
