package com.playwithmy.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
private fun BackToHubChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .statusBarsPadding()
            .padding(start = 12.dp, top = 8.dp),
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.secondaryContainer,
        shadowElevation = 2.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

@Composable
fun SudokuGameHost(
    backLabel: String,
    onExitToHub: () -> Unit,
    viewModel: com.sudokuonly.app.viewmodel.SudokuViewModel = viewModel()
) {
    val settings by viewModel.settings.collectAsState()
    val savedGame by viewModel.savedGame.collectAsState()
    val stats by viewModel.stats.collectAsState()
    val screen by viewModel.currentScreen.collectAsState()
    val gameState by viewModel.gameState.collectAsState()
    val remainingCounts by viewModel.remainingCounts.collectAsState()
    val activeHint by viewModel.activeHint.collectAsState()
    val isGenerating by viewModel.isGenerating.collectAsState()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                viewModel.onAppBackgrounded()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler {
        if (screen == com.sudokuonly.app.viewmodel.Screen.HOME) {
            onExitToHub()
        } else {
            viewModel.navigateBack()
        }
    }

    val strings = com.sudokuonly.app.ui.i18n.stringsFor(settings.language)

    CompositionLocalProvider(com.sudokuonly.app.ui.i18n.LocalAppStrings provides strings) {
        com.sudokuonly.app.ui.theme.SudokuOnlyTheme(appTheme = settings.theme) {
            Box(modifier = Modifier.fillMaxSize()) {
                when (screen) {
                    com.sudokuonly.app.viewmodel.Screen.HOME -> {
                        com.sudokuonly.app.ui.screens.HomeScreen(
                            savedGame = savedGame,
                            isGenerating = isGenerating,
                            onContinue = viewModel::continueSavedGame,
                            onStartNewGame = viewModel::startNewGame,
                            onOpenStats = { viewModel.navigateTo(com.sudokuonly.app.viewmodel.Screen.STATS) },
                            onOpenSettings = { viewModel.navigateTo(com.sudokuonly.app.viewmodel.Screen.SETTINGS) }
                        )
                        BackToHubChip(
                            label = backLabel,
                            onClick = onExitToHub,
                            modifier = Modifier.align(Alignment.TopStart)
                        )
                    }

                    com.sudokuonly.app.viewmodel.Screen.GAME -> {
                        val state = gameState
                        if (state != null) {
                            com.sudokuonly.app.ui.screens.GameScreen(
                                gameState = state,
                                settings = settings,
                                remainingCounts = remainingCounts,
                                activeHint = activeHint,
                                onSelectCell = viewModel::selectCell,
                                onInputNumber = viewModel::inputNumber,
                                onErase = viewModel::eraseSelected,
                                onToggleNotes = viewModel::toggleNotesMode,
                                onUndo = viewModel::undo,
                                onRedo = viewModel::redo,
                                onRequestHint = viewModel::requestHint,
                                onApplyHint = viewModel::applyActiveHint,
                                onDismissHint = viewModel::dismissHint,
                                onTogglePause = viewModel::togglePause,
                                onContinueWithoutLimit = viewModel::continueWithoutMistakeLimit,
                                onNewGameSameDifficulty = { viewModel.startNewGame(state.difficulty) },
                                onOpenSettings = { viewModel.navigateTo(com.sudokuonly.app.viewmodel.Screen.SETTINGS) },
                                onBackHome = viewModel::navigateBack
                            )
                        }
                    }

                    com.sudokuonly.app.viewmodel.Screen.SETTINGS -> {
                        com.sudokuonly.app.ui.screens.SettingsScreen(
                            settings = settings,
                            onUpdateSettings = viewModel::updateSettings,
                            onBack = viewModel::navigateBack
                        )
                    }

                    com.sudokuonly.app.viewmodel.Screen.STATS -> {
                        com.sudokuonly.app.ui.screens.StatsScreen(
                            stats = stats,
                            onResetStats = viewModel::resetStats,
                            onBack = viewModel::navigateBack
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun WordsGameHost(
    backLabel: String,
    onExitToHub: () -> Unit,
    viewModel: com.wordsonly.app.ui.WordsViewModel = viewModel()
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val hasSavedGame by viewModel.hasSavedGame.collectAsStateWithLifecycle()
    val screen by viewModel.screen.collectAsStateWithLifecycle()
    val gameState by viewModel.gameState.collectAsStateWithLifecycle()
    val isGenerating by viewModel.isGenerating.collectAsStateWithLifecycle()

    val strings = com.wordsonly.app.ui.stringsFor(settings.uiLanguage)

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> viewModel.onAppBackground()
                Lifecycle.Event.ON_START -> viewModel.onAppForeground()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler {
        if (screen == com.wordsonly.app.ui.AppScreen.HOME) {
            onExitToHub()
        } else {
            viewModel.navigateBack()
        }
    }

    com.wordsonly.app.ui.theme.WordsOnlyTheme(appTheme = settings.theme) {
        Box(modifier = Modifier.fillMaxSize()) {
            when (screen) {
                com.wordsonly.app.ui.AppScreen.HOME -> {
                    com.wordsonly.app.ui.HomeScreen(
                        strings = strings,
                        defaultPuzzleLanguage = settings.puzzleLanguage,
                        hasSavedGame = hasSavedGame,
                        isGenerating = isGenerating,
                        onContinueGame = { viewModel.continueSavedGame() },
                        onStartNewGame = { diff, cat, lang -> viewModel.startNewGame(diff, cat, lang) },
                        onOpenStats = { viewModel.navigateTo(com.wordsonly.app.ui.AppScreen.STATS) },
                        onOpenSettings = { viewModel.navigateTo(com.wordsonly.app.ui.AppScreen.SETTINGS) }
                    )
                    BackToHubChip(
                        label = backLabel,
                        onClick = onExitToHub,
                        modifier = Modifier.align(Alignment.TopStart)
                    )
                }

                com.wordsonly.app.ui.AppScreen.GAME -> {
                    val activeGame = gameState
                    if (activeGame != null) {
                        com.wordsonly.app.ui.GameScreen(
                            state = activeGame,
                            settings = settings,
                            strings = strings,
                            onBack = { viewModel.navigateBack() },
                            onOpenSettings = { viewModel.navigateTo(com.wordsonly.app.ui.AppScreen.SETTINGS) },
                            onTogglePause = { viewModel.togglePause() },
                            onRequestHint = { viewModel.requestHint() },
                            onRestart = { viewModel.restartCurrentBoard() },
                            onNextPuzzle = {
                                viewModel.startNewGame(
                                    difficulty = activeGame.board.difficulty,
                                    category = activeGame.board.category,
                                    language = settings.puzzleLanguage
                                )
                            },
                            onSubmitSelection = { start, end -> viewModel.submitSelection(start, end) }
                        )
                    }
                }

                com.wordsonly.app.ui.AppScreen.SETTINGS -> {
                    com.wordsonly.app.ui.SettingsScreen(
                        settings = settings,
                        strings = strings,
                        onBack = { viewModel.navigateBack() },
                        onUpdateSettings = { viewModel.updateSettings(it) }
                    )
                }

                com.wordsonly.app.ui.AppScreen.STATS -> {
                    com.wordsonly.app.ui.StatsScreen(
                        stats = stats,
                        strings = strings,
                        onBack = { viewModel.navigateBack() },
                        onResetStats = { viewModel.resetStats() }
                    )
                }
            }
        }
    }
}

@Composable
fun FourGameHost(
    backLabel: String,
    onExitToHub: () -> Unit,
    viewModel: com.fouronly.app.ui.FourViewModel = viewModel()
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val hasSavedGame by viewModel.hasSavedGame.collectAsStateWithLifecycle()
    val screen by viewModel.screen.collectAsStateWithLifecycle()
    val gameState by viewModel.gameState.collectAsStateWithLifecycle()
    val isAiThinking by viewModel.isAiThinking.collectAsStateWithLifecycle()

    val strings = com.fouronly.app.ui.stringsFor(settings.language)

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> viewModel.onAppBackground()
                Lifecycle.Event.ON_START -> viewModel.onAppForeground()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler {
        if (screen == com.fouronly.app.ui.AppScreen.HOME) {
            onExitToHub()
        } else {
            viewModel.navigateBack()
        }
    }

    com.fouronly.app.ui.theme.FourOnlyTheme(appTheme = settings.theme) {
        Box(modifier = Modifier.fillMaxSize()) {
            when (screen) {
                com.fouronly.app.ui.AppScreen.HOME -> {
                    com.fouronly.app.ui.HomeScreen(
                        strings = strings,
                        hasSavedGame = hasSavedGame,
                        onContinueGame = { viewModel.continueSavedGame() },
                        onStartNewGame = { mode, diff -> viewModel.startNewGame(mode, diff) },
                        onOpenStats = { viewModel.navigateTo(com.fouronly.app.ui.AppScreen.STATS) },
                        onOpenSettings = { viewModel.navigateTo(com.fouronly.app.ui.AppScreen.SETTINGS) }
                    )
                    BackToHubChip(
                        label = backLabel,
                        onClick = onExitToHub,
                        modifier = Modifier.align(Alignment.TopStart)
                    )
                }

                com.fouronly.app.ui.AppScreen.GAME -> {
                    val active = gameState
                    if (active != null) {
                        com.fouronly.app.ui.GameScreen(
                            state = active,
                            settings = settings,
                            strings = strings,
                            isAiThinking = isAiThinking,
                            onBack = { viewModel.navigateBack() },
                            onOpenSettings = { viewModel.navigateTo(com.fouronly.app.ui.AppScreen.SETTINGS) },
                            onTogglePause = { viewModel.togglePause() },
                            onColumnTapped = { col -> viewModel.onColumnTapped(col) },
                            onUndo = { viewModel.undo() },
                            onRequestHint = { viewModel.requestHint() },
                            onRestart = { viewModel.restartCurrentGame() }
                        )
                    }
                }

                com.fouronly.app.ui.AppScreen.SETTINGS -> {
                    com.fouronly.app.ui.SettingsScreen(
                        settings = settings,
                        strings = strings,
                        onBack = { viewModel.navigateBack() },
                        onUpdateSettings = { viewModel.updateSettings(it) }
                    )
                }

                com.fouronly.app.ui.AppScreen.STATS -> {
                    com.fouronly.app.ui.StatsScreen(
                        stats = stats,
                        strings = strings,
                        onBack = { viewModel.navigateBack() },
                        onResetStats = { viewModel.resetStats() }
                    )
                }
            }
        }
    }
}

@Composable
fun CheckersGameHost(
    backLabel: String,
    onExitToHub: () -> Unit,
    viewModel: com.checkersonly.app.ui.CheckersViewModel = viewModel()
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val hasSavedGame by viewModel.hasSavedGame.collectAsStateWithLifecycle()
    val screen by viewModel.screen.collectAsStateWithLifecycle()
    val gameState by viewModel.gameState.collectAsStateWithLifecycle()
    val isAiThinking by viewModel.isAiThinking.collectAsStateWithLifecycle()

    val strings = com.checkersonly.app.ui.stringsFor(settings.language)

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> viewModel.onAppBackground()
                Lifecycle.Event.ON_START -> viewModel.onAppForeground()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler {
        if (screen == com.checkersonly.app.ui.AppScreen.HOME) {
            onExitToHub()
        } else {
            viewModel.navigateBack()
        }
    }

    com.checkersonly.app.ui.theme.CheckersOnlyTheme(appTheme = settings.theme) {
        Box(modifier = Modifier.fillMaxSize()) {
            when (screen) {
                com.checkersonly.app.ui.AppScreen.HOME -> {
                    com.checkersonly.app.ui.HomeScreen(
                        strings = strings,
                        hasSavedGame = hasSavedGame,
                        onContinueGame = { viewModel.continueSavedGame() },
                        onStartNewGame = { mode, diff -> viewModel.startNewGame(mode, diff) },
                        onOpenStats = { viewModel.navigateTo(com.checkersonly.app.ui.AppScreen.STATS) },
                        onOpenSettings = { viewModel.navigateTo(com.checkersonly.app.ui.AppScreen.SETTINGS) }
                    )
                    BackToHubChip(
                        label = backLabel,
                        onClick = onExitToHub,
                        modifier = Modifier.align(Alignment.TopStart)
                    )
                }

                com.checkersonly.app.ui.AppScreen.GAME -> {
                    val active = gameState
                    if (active != null) {
                        com.checkersonly.app.ui.GameScreen(
                            state = active,
                            settings = settings,
                            strings = strings,
                            isAiThinking = isAiThinking,
                            onBack = { viewModel.navigateBack() },
                            onOpenSettings = { viewModel.navigateTo(com.checkersonly.app.ui.AppScreen.SETTINGS) },
                            onTogglePause = { viewModel.togglePause() },
                            onSquareTapped = { pos -> viewModel.onSquareTapped(pos) },
                            onUndo = { viewModel.undo() },
                            onRequestHint = { viewModel.requestHint() },
                            onRestart = { viewModel.restartCurrentGame() }
                        )
                    }
                }

                com.checkersonly.app.ui.AppScreen.SETTINGS -> {
                    com.checkersonly.app.ui.SettingsScreen(
                        settings = settings,
                        strings = strings,
                        onBack = { viewModel.navigateBack() },
                        onUpdateSettings = { viewModel.updateSettings(it) }
                    )
                }

                com.checkersonly.app.ui.AppScreen.STATS -> {
                    com.checkersonly.app.ui.StatsScreen(
                        stats = stats,
                        strings = strings,
                        onBack = { viewModel.navigateBack() },
                        onResetStats = { viewModel.resetStats() }
                    )
                }
            }
        }
    }
}

@Composable
fun ChessGameHost(
    backLabel: String,
    onExitToHub: () -> Unit,
    viewModel: com.chessonly.app.ui.ChessViewModel = viewModel()
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val hasSavedGame by viewModel.hasSavedGame.collectAsStateWithLifecycle()
    val screen by viewModel.screen.collectAsStateWithLifecycle()
    val gameState by viewModel.gameState.collectAsStateWithLifecycle()
    val isAiThinking by viewModel.isAiThinking.collectAsStateWithLifecycle()
    val isHintThinking by viewModel.isHintThinking.collectAsStateWithLifecycle()

    val strings = com.chessonly.app.ui.stringsFor(settings.language)

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> viewModel.onAppBackground()
                Lifecycle.Event.ON_START -> viewModel.onAppForeground()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler {
        if (screen == com.chessonly.app.ui.AppScreen.HOME) {
            onExitToHub()
        } else {
            viewModel.navigateBack()
        }
    }

    com.chessonly.app.ui.theme.ChessOnlyTheme(appTheme = settings.theme) {
        Box(modifier = Modifier.fillMaxSize()) {
            when (screen) {
                com.chessonly.app.ui.AppScreen.HOME -> {
                    com.chessonly.app.ui.HomeScreen(
                        strings = strings,
                        hasSavedGame = hasSavedGame,
                        onContinueGame = { viewModel.continueSavedGame() },
                        onStartNewGame = { mode, diff, side -> viewModel.startNewGame(mode, diff, side) },
                        onOpenStats = { viewModel.navigateTo(com.chessonly.app.ui.AppScreen.STATS) },
                        onOpenSettings = { viewModel.navigateTo(com.chessonly.app.ui.AppScreen.SETTINGS) }
                    )
                    BackToHubChip(
                        label = backLabel,
                        onClick = onExitToHub,
                        modifier = Modifier.align(Alignment.TopStart)
                    )
                }

                com.chessonly.app.ui.AppScreen.GAME -> {
                    val active = gameState
                    if (active != null) {
                        com.chessonly.app.ui.GameScreen(
                            state = active,
                            settings = settings,
                            strings = strings,
                            isAiThinking = isAiThinking,
                            isHintThinking = isHintThinking,
                            onBack = { viewModel.navigateBack() },
                            onOpenSettings = { viewModel.navigateTo(com.chessonly.app.ui.AppScreen.SETTINGS) },
                            onTogglePause = { viewModel.togglePause() },
                            onSquareTapped = { sq -> viewModel.onSquareTapped(sq) },
                            onSelectPromotion = { pt -> viewModel.selectPromotion(pt) },
                            onCancelPromotion = { viewModel.cancelPromotion() },
                            onUndo = { viewModel.undo() },
                            onRequestHint = { viewModel.requestHint() },
                            onDismissHint = { viewModel.dismissHint() },
                            onRestart = { viewModel.restartCurrentGame() }
                        )
                    }
                }

                com.chessonly.app.ui.AppScreen.SETTINGS -> {
                    com.chessonly.app.ui.SettingsScreen(
                        settings = settings,
                        strings = strings,
                        onBack = { viewModel.navigateBack() },
                        onUpdateSettings = { viewModel.updateSettings(it) }
                    )
                }

                com.chessonly.app.ui.AppScreen.STATS -> {
                    com.chessonly.app.ui.StatsScreen(
                        stats = stats,
                        strings = strings,
                        onBack = { viewModel.navigateBack() },
                        onResetStats = { viewModel.resetStats() }
                    )
                }
            }
        }
    }
}

@Composable
fun JumpGameHost(
    backLabel: String,
    onExitToHub: () -> Unit,
    viewModel: com.jumponly.app.ui.JumpViewModel = viewModel()
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val screen by viewModel.screen.collectAsStateWithLifecycle()
    val selectedLevel by viewModel.selectedLevel.collectAsStateWithLifecycle()
    val sessionToken by viewModel.sessionToken.collectAsStateWithLifecycle()
    val strings = com.jumponly.app.ui.stringsFor(settings.language)

    BackHandler {
        if (screen == com.jumponly.app.ui.AppScreen.HOME) {
            onExitToHub()
        } else {
            viewModel.navigateBack()
        }
    }

    com.jumponly.app.ui.theme.JumpOnlyTheme(appTheme = settings.theme) {
        Box(modifier = Modifier.fillMaxSize()) {
            when (screen) {
                com.jumponly.app.ui.AppScreen.HOME -> {
                    com.jumponly.app.ui.HomeScreen(
                        strings = strings,
                        language = settings.language,
                        selectedHero = settings.preferredHero,
                        stats = stats,
                        onSelectHero = { viewModel.selectHero(it) },
                        onStartLevel = { viewModel.startLevel(it) },
                        onOpenStats = { viewModel.navigateTo(com.jumponly.app.ui.AppScreen.STATS) },
                        onOpenSettings = { viewModel.navigateTo(com.jumponly.app.ui.AppScreen.SETTINGS) }
                    )
                    BackToHubChip(
                        label = backLabel,
                        onClick = onExitToHub,
                        modifier = Modifier.align(Alignment.TopStart)
                    )
                }

                com.jumponly.app.ui.AppScreen.GAME -> {
                    val engine = androidx.compose.runtime.remember(sessionToken, selectedLevel, settings.preferredHero) {
                        com.jumponly.core.JumpEngine(
                            initialLevelIndex = selectedLevel,
                            mode = com.jumponly.core.GameMode.SOLO,
                            p1Character = settings.preferredHero
                        )
                    }
                    com.jumponly.app.ui.GameScreen(
                        engine = engine,
                        strings = strings,
                        localPlayerId = 1,
                        controlScheme = settings.controls,
                        soundEnabled = settings.soundEnabled,
                        onToggleSound = {
                            viewModel.updateSettings(settings.copy(soundEnabled = !settings.soundEnabled))
                        },
                        onBack = { viewModel.navigateBack() },
                        onRestartLevel = {
                            if (engine.status == com.jumponly.core.GameStatus.VICTORY) {
                                engine.restartFromBeginning()
                            } else {
                                engine.restartRun()
                            }
                        },
                        onNextLevel = { engine.nextLevel() },
                        onLevelCleared = { idx, sc, c, sec ->
                            viewModel.recordLevelClear(idx, sc, c, sec)
                        }
                    )
                }

                com.jumponly.app.ui.AppScreen.SETTINGS -> {
                    com.jumponly.app.ui.SettingsScreen(
                        settings = settings,
                        strings = strings,
                        onBack = { viewModel.navigateBack() },
                        onUpdateSettings = { viewModel.updateSettings(it) }
                    )
                }

                com.jumponly.app.ui.AppScreen.STATS -> {
                    com.jumponly.app.ui.StatsScreen(
                        stats = stats,
                        strings = strings,
                        onBack = { viewModel.navigateBack() },
                        onResetStats = { viewModel.resetStats() }
                    )
                }
            }
        }
    }
}

@Composable
fun DrawingGameHost(
    isPl: Boolean,
    hubTheme: com.playwithmy.app.data.HubTheme,
    onExitToHub: () -> Unit,
    drawingViewModel: com.drawonly.app.ui.DrawingViewModel = viewModel()
) {
    BackHandler(onBack = onExitToHub)

    val controller = drawingViewModel.controller
    var strokes by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(controller.strokes)
    }
    var allPagesStrokes by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(controller.allPagesStrokes)
    }
    var currentPageIndex by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableIntStateOf(controller.currentPageIndex)
    }
    var pageCount by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableIntStateOf(controller.pageCount)
    }
    var canUndo by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(controller.canUndo)
    }
    var canRedo by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(controller.canRedo)
    }

    fun syncState() {
        strokes = controller.strokes
        allPagesStrokes = controller.allPagesStrokes
        currentPageIndex = controller.currentPageIndex
        pageCount = controller.pageCount
        canUndo = controller.canUndo
        canRedo = controller.canRedo
    }

    PlayWithMyTheme(hubTheme) {
        com.drawonly.app.ui.DrawingScreen(
            isPl = isPl,
            strokes = strokes,
            canUndo = canUndo,
            canRedo = canRedo,
            currentPageIndex = currentPageIndex,
            pageCount = pageCount,
            allPagesStrokes = allPagesStrokes,
            isOnlineCoop = false,
            onBack = onExitToHub,
            onCommitStroke = { stroke ->
                controller.addStroke(stroke)
                syncState()
            },
            onUndo = {
                controller.undo()
                syncState()
            },
            onRedo = {
                controller.redo()
                syncState()
            },
            onClear = {
                controller.clear()
                syncState()
            },
            onNewPage = {
                controller.addNewPage()
                syncState()
            },
            onPreviousPage = {
                if (controller.previousPage()) syncState()
            },
            onNextPage = {
                if (controller.nextPage()) syncState()
            }
        )
    }
}

class WowViewModel : androidx.lifecycle.ViewModel() {
    var difficulty: com.wordsonly.core.Difficulty = com.wordsonly.core.Difficulty.MEDIUM
    var seed: Long = kotlin.random.Random.nextLong()
    var lastLang: com.wordsonly.core.Language? = null
    var controller: com.wordsonly.core.WordsOfWondersController? = null

    fun ensureController(lang: com.wordsonly.core.Language): com.wordsonly.core.WordsOfWondersController {
        val existing = controller
        if (existing != null && lastLang == lang) return existing
        val level = com.wordsonly.core.WordsOfWondersGenerator(kotlin.random.Random(seed)).generate(lang, difficulty)
        val created = com.wordsonly.core.WordsOfWondersController(level)
        controller = created
        lastLang = lang
        return created
    }

    fun startNewPuzzle(lang: com.wordsonly.core.Language, newDifficulty: com.wordsonly.core.Difficulty = difficulty): com.wordsonly.core.WordsOfWondersController {
        difficulty = newDifficulty
        seed = kotlin.random.Random.nextLong()
        controller = null
        return ensureController(lang)
    }
}

@Composable
fun WowGameHost(
    isPl: Boolean,
    hubTheme: com.playwithmy.app.data.HubTheme,
    onExitToHub: () -> Unit,
    wowViewModel: WowViewModel = viewModel()
) {
    BackHandler(onBack = onExitToHub)

    val lang = if (isPl) com.wordsonly.core.Language.PL else com.wordsonly.core.Language.EN
    var controller by androidx.compose.runtime.remember(lang) {
        androidx.compose.runtime.mutableStateOf(wowViewModel.ensureController(lang))
    }
    var state by androidx.compose.runtime.remember(controller) {
        androidx.compose.runtime.mutableStateOf(controller.state)
    }

    PlayWithMyTheme(hubTheme) {
        com.wordsonly.app.ui.WordsOfWondersScreen(
            isPl = isPl,
            state = state,
            onBack = onExitToHub,
            onSubmitWord = { word ->
                val res = controller.submitWord(word)
                state = controller.state
                res
            },
            onSelectDifficulty = { newDiff ->
                controller = wowViewModel.startNewPuzzle(lang, newDiff)
                state = controller.state
            },
            onShuffle = {
                controller.shuffleWheel()
                state = controller.state
            },
            onHint = {
                controller.revealHint()
                state = controller.state
            },
            onNextPuzzle = {
                controller = wowViewModel.startNewPuzzle(lang)
                state = controller.state
            }
        )
    }
}

@Composable
fun TicTacToeGameHost(
    isPl: Boolean,
    hubTheme: com.playwithmy.app.data.HubTheme,
    onExitToHub: () -> Unit,
    tttViewModel: com.tictactoeonly.app.ui.TicTacToeViewModel = viewModel()
) {
    BackHandler(onBack = onExitToHub)

    val controller = tttViewModel.controller
    var state by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(controller.state)
    }
    var isAiThinking by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(false)
    }

    androidx.compose.runtime.LaunchedEffect(
        state.mode,
        state.currentTurn,
        state.status,
        state.moveHistory.size
    ) {
        if (state.mode == com.tictactoeonly.app.ui.TttMode.VS_AI &&
            !state.isGameOver &&
            state.currentTurn == com.tictactoeonly.app.ui.TttMark.O
        ) {
            isAiThinking = true
            kotlinx.coroutines.delay(260L)
            controller.playAiTurn()
            state = controller.state
            isAiThinking = false
        } else {
            isAiThinking = false
        }
    }

    PlayWithMyTheme(hubTheme) {
        com.tictactoeonly.app.ui.TicTacToeScreen(
            isPl = isPl,
            state = state,
            isAiThinking = isAiThinking,
            isOnline = false,
            onBack = onExitToHub,
            onCellClick = { idx ->
                if (isAiThinking) return@TicTacToeScreen
                if (state.mode == com.tictactoeonly.app.ui.TttMode.VS_AI &&
                    state.currentTurn != com.tictactoeonly.app.ui.TttMark.X
                ) {
                    return@TicTacToeScreen
                }
                if (controller.playCell(idx)) {
                    state = controller.state
                }
            },
            onUndo = {
                if (!isAiThinking && controller.undo()) {
                    state = controller.state
                }
            },
            onNewRound = {
                isAiThinking = false
                controller.newRound()
                state = controller.state
            },
            onSelectMode = { mode ->
                isAiThinking = false
                controller.setMode(mode)
                state = controller.state
            },
            onSelectDifficulty = { diff ->
                isAiThinking = false
                controller.setDifficulty(diff)
                state = controller.state
            }
        )
    }
}

@Composable
fun BattleshipGameHost(
    isPl: Boolean,
    hubTheme: com.playwithmy.app.data.HubTheme,
    onExitToHub: () -> Unit,
    bsViewModel: com.battleshiponly.app.ui.BattleshipViewModel = viewModel()
) {
    BackHandler(onBack = onExitToHub)

    val controller = bsViewModel.controller
    var state by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(controller.state)
    }

    // Automatic computer firing loop whenever it's CPU's turn (continues on hits!)
    androidx.compose.runtime.LaunchedEffect(state.phase, state.isPlayerTurn, state.playerBoard.shots.size) {
        if (state.phase == com.battleshiponly.app.ui.BsPhase.PLAYING && !state.isPlayerTurn) {
            kotlinx.coroutines.delay(420L)
            controller.playAiShot()
            state = controller.state
        }
    }

    PlayWithMyTheme(hubTheme) {
        com.battleshiponly.app.ui.BattleshipScreen(
            isPl = isPl,
            state = state,
            isOnline = false,
            onBack = onExitToHub,
            onRandomizeFleet = {
                controller.randomizePlayerFleet()
                state = controller.state
            },
            onClearFleet = {
                controller.clearPlayerFleet()
                state = controller.state
            },
            onToggleOrientation = {
                controller.togglePlacementOrientation()
                state = controller.state
            },
            onPlaceShipCell = { pos ->
                if (controller.placeNextShipAt(pos)) {
                    state = controller.state
                }
            },
            onStartOrReady = {
                if (controller.startBattle()) {
                    state = controller.state
                }
            },
            onFireAtEnemy = { pos ->
                if (controller.playerFireAt(pos) != null) {
                    state = controller.state
                }
            },
            onNewMatch = {
                controller.newMatch()
                state = controller.state
            },
            onSelectDifficulty = { diff ->
                controller.setDifficulty(diff)
                state = controller.state
            }
        )
    }
}
