package com.playwithmy.app.online

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.playwithmy.app.data.HubLanguage
import com.playwithmy.app.data.HubTheme
import com.playwithmy.app.ui.PlayWithMyGame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.random.Random

@Composable
fun OnlineGameHost(
    activeGame: ActiveOnlineGame,
    hubLanguage: HubLanguage,
    hubTheme: HubTheme,
    onlineViewModel: OnlineViewModel
) {
    BackHandler {
        onlineViewModel.returnToSharedLobby(notifyPeer = true)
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
                aiDifficulty = com.fouronly.core.AiDifficulty.MEDIUM
            )
        )
    }
    var state by remember(activeGame) { mutableStateOf(controller.state) }
    var isAiThinking by remember { mutableStateOf(false) }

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
        onlineViewModel.p2pMessages.collectLatest { msg ->
            when (msg.optString("type")) {
                "four_drop" -> {
                    val col = msg.optInt("col", -1)
                    if (col >= 0 && controller.playColumn(col)) {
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
                aiDifficulty = com.checkersonly.core.AiDifficulty.MEDIUM
            )
        )
    }
    var state by remember(activeGame) { mutableStateOf(controller.state) }
    var isAiThinking by remember { mutableStateOf(false) }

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
        onlineViewModel.p2pMessages.collectLatest { msg ->
            when (msg.optString("type")) {
                "checkers_move" -> {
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
private fun OnlineWordsCoopGame(
    activeGame: ActiveOnlineGame,
    hubLanguage: HubLanguage,
    hubTheme: HubTheme,
    onlineViewModel: OnlineViewModel
) {
    val lang = if (hubLanguage == HubLanguage.PL) com.wordsonly.core.Language.PL else com.wordsonly.core.Language.EN
    var seed by remember(activeGame) { mutableLongStateOf(if (activeGame.isHost) Random.nextLong() else 42L) }
    var controller by remember(seed, lang) {
        val board = com.wordsonly.core.WordSearchGenerator(Random(seed)).generate(
            difficulty = com.wordsonly.core.Difficulty.MEDIUM,
            category = com.wordsonly.core.WordCategory.RANDOM,
            language = lang
        )
        mutableStateOf(com.wordsonly.core.GameController(board))
    }
    var state by remember(controller) { mutableStateOf(controller.state) }

    LaunchedEffect(activeGame, seed) {
        if (activeGame.isHost) {
            delay(150L)
            onlineViewModel.sendP2pMessage(JSONObject().put("type", "words_seed").put("seed", seed))
        }
    }

    LaunchedEffect(activeGame) {
        onlineViewModel.p2pMessages.collectLatest { msg ->
            when (msg.optString("type")) {
                "words_seed" -> {
                    seed = msg.getLong("seed")
                }
                "words_sel" -> {
                    val start = com.wordsonly.core.GridPos(msg.getInt("sr"), msg.getInt("sc"))
                    val end = com.wordsonly.core.GridPos(msg.getInt("er"), msg.getInt("ec"))
                    controller.submitSelection(start, end)
                    state = controller.state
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
    var controller by remember(seed) {
        val generated = com.sudokuonly.core.engine.SudokuGenerator()
            .generate(com.sudokuonly.core.model.Difficulty.EASY, Random(seed))
        mutableStateOf(
            com.sudokuonly.core.engine.GameController(
                initialBoard = generated.puzzle,
                solution = generated.solution,
                difficulty = com.sudokuonly.core.model.Difficulty.EASY
            )
        )
    }
    var state by remember(controller) { mutableStateOf(controller.state) }

    LaunchedEffect(activeGame, seed) {
        if (activeGame.isHost) {
            delay(150L)
            onlineViewModel.sendP2pMessage(JSONObject().put("type", "sudoku_seed").put("seed", seed))
        }
    }

    LaunchedEffect(activeGame) {
        onlineViewModel.p2pMessages.collectLatest { msg ->
            when (msg.optString("type")) {
                "sudoku_seed" -> {
                    seed = msg.getLong("seed")
                }
                "sudoku_cell" -> {
                    val pos = com.sudokuonly.core.model.Position(msg.getInt("r"), msg.getInt("c"))
                    val value = msg.getInt("v")
                    controller.selectCell(pos)
                    if (value == 0) controller.eraseSelected() else controller.inputNumber(value)
                    state = controller.state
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
                onBackHome = { onlineViewModel.returnToSharedLobby(notifyPeer = true) }
            )
        }
    }
}
