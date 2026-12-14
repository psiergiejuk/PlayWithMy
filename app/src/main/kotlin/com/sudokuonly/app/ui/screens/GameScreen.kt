package com.sudokuonly.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sudokuonly.app.ui.i18n.LocalAppStrings
import com.sudokuonly.app.ui.theme.LocalSudokuBoardColors
import com.sudokuonly.app.viewmodel.formatDuration
import com.sudokuonly.core.model.Cell
import com.sudokuonly.core.model.GameSettings
import com.sudokuonly.core.model.GameState
import com.sudokuonly.core.model.GameStatus
import com.sudokuonly.core.model.Hint
import com.sudokuonly.core.model.Position

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameScreen(
    gameState: GameState,
    settings: GameSettings,
    remainingCounts: Map<Int, Int>,
    activeHint: Hint?,
    onSelectCell: (Position) -> Unit,
    onInputNumber: (Int) -> Unit,
    onErase: () -> Unit,
    onToggleNotes: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onRequestHint: () -> Unit,
    onApplyHint: () -> Unit,
    onDismissHint: () -> Unit,
    onTogglePause: () -> Unit,
    onContinueWithoutLimit: () -> Unit,
    onNewGameSameDifficulty: () -> Unit,
    onOpenSettings: () -> Unit,
    onBackHome: () -> Unit,
    remoteSelectedPosition: Position? = null,
) {
    val strings = LocalAppStrings.current
    val haptic = LocalHapticFeedback.current

    fun performHaptic() {
        if (settings.hapticFeedback) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = strings.difficultyName(gameState.difficulty),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackHome) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.back)
                    }
                },
                actions = {
                    IconButton(onClick = onTogglePause) {
                        Icon(
                            imageVector = if (gameState.status == GameStatus.PAUSED) {
                                Icons.Default.PlayArrow
                            } else {
                                Icons.Default.Pause
                            },
                            contentDescription = strings.pause,
                        )
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = strings.settings)
                    }
                },
            )
        }
    ) { padding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 12.dp, vertical = 4.dp),
        ) {
            val screenMaxWidth = maxWidth
            val isWideTwoPane = screenMaxWidth >= 600.dp && screenMaxWidth >= maxHeight * 0.95f
            val isLargeScreen = screenMaxWidth >= 600.dp

            if (isWideTwoPane) {
                // Two-pane layout for unfolded foldables, landscape tablets, and wide screens
                val boardSize = minOf(maxWidth * 0.56f, maxHeight - 16.dp).coerceAtLeast(240.dp)

                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Left pane: square Sudoku board
                    Box(
                        modifier = Modifier.size(boardSize),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (gameState.status == GameStatus.PAUSED) {
                            PausedBoardPlaceholder(onResume = onTogglePause)
                        } else {
                            SudokuBoardGrid(
                                gameState = gameState,
                                settings = settings,
                                activeHint = activeHint,
                                remoteSelectedPosition = remoteSelectedPosition,
                                onSelectCell = { pos ->
                                    performHaptic()
                                    onSelectCell(pos)
                                },
                            )
                        }
                    }

                    // Right pane: status, hint banner, toolbar, and 3x3 number pad
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .widthIn(max = 380.dp)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        StatusRow(
                            gameState = gameState,
                            settings = settings,
                            isLargeScreen = true,
                        )

                        if (activeHint != null) {
                            HintBanner(
                                hint = activeHint,
                                onApply = {
                                    performHaptic()
                                    onApplyHint()
                                },
                                onDismiss = onDismissHint,
                            )
                        }

                        ActionToolbar(
                            gameState = gameState,
                            isLargeScreen = true,
                            onUndo = {
                                performHaptic()
                                onUndo()
                            },
                            onRedo = {
                                performHaptic()
                                onRedo()
                            },
                            onErase = {
                                performHaptic()
                                onErase()
                            },
                            onToggleNotes = {
                                performHaptic()
                                onToggleNotes()
                            },
                            onRequestHint = {
                                performHaptic()
                                onRequestHint()
                            },
                        )

                        // 3x3 ergonomic keypad for foldables & tablets
                        GridNumberPad(
                            gameState = gameState,
                            settings = settings,
                            remainingCounts = remainingCounts,
                            onInputNumber = { digit ->
                                performHaptic()
                                onInputNumber(digit)
                            },
                        )
                    }
                }
            } else {
                // Portrait / compact layout (smartly bounded so square-ish foldables never clip controls)
                val controlsReserve = if (activeHint != null) 290.dp else 210.dp
                val maxBoardSize = minOf(
                    maxWidth,
                    (maxHeight - controlsReserve).coerceAtLeast(220.dp),
                    600.dp,
                )

                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    StatusRow(
                        gameState = gameState,
                        settings = settings,
                        isLargeScreen = isLargeScreen,
                        modifier = Modifier.widthIn(max = maxBoardSize),
                    )

                    Box(
                        modifier = Modifier
                            .size(maxBoardSize)
                            .padding(vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (gameState.status == GameStatus.PAUSED) {
                            PausedBoardPlaceholder(onResume = onTogglePause)
                        } else {
                            SudokuBoardGrid(
                                gameState = gameState,
                                settings = settings,
                                activeHint = activeHint,
                                remoteSelectedPosition = remoteSelectedPosition,
                                onSelectCell = { pos ->
                                    performHaptic()
                                    onSelectCell(pos)
                                },
                            )
                        }
                    }

                    if (activeHint != null) {
                        HintBanner(
                            hint = activeHint,
                            onApply = {
                                performHaptic()
                                onApplyHint()
                            },
                            onDismiss = onDismissHint,
                            modifier = Modifier.widthIn(max = maxBoardSize),
                        )
                    } else {
                        Spacer(Modifier.height(4.dp))
                    }

                    ActionToolbar(
                        gameState = gameState,
                        isLargeScreen = isLargeScreen,
                        onUndo = {
                            performHaptic()
                            onUndo()
                        },
                        onRedo = {
                            performHaptic()
                            onRedo()
                        },
                        onErase = {
                            performHaptic()
                            onErase()
                        },
                        onToggleNotes = {
                            performHaptic()
                            onToggleNotes()
                        },
                        onRequestHint = {
                            performHaptic()
                            onRequestHint()
                        },
                        modifier = Modifier.widthIn(max = maxBoardSize),
                    )

                    RowNumberPad(
                        gameState = gameState,
                        settings = settings,
                        remainingCounts = remainingCounts,
                        availableWidth = minOf(screenMaxWidth, maxBoardSize),
                        onInputNumber = { digit ->
                            performHaptic()
                            onInputNumber(digit)
                        },
                        modifier = Modifier
                            .widthIn(max = maxBoardSize)
                            .padding(top = 4.dp, bottom = 10.dp),
                    )
                }
            }
        }
    }

    // Victory Dialog
    if (gameState.status == GameStatus.WON) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(strings.victoryTitle, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(strings.victoryMessage)
                    Spacer(Modifier.height(4.dp))
                    Text("${strings.time}: ${formatDuration(gameState.elapsedSeconds)}")
                    Text("${strings.mistakes}: ${gameState.mistakes}")
                    Text("${strings.hintsUsed}: ${gameState.hintsUsed}")
                }
            },
            confirmButton = {
                Button(onClick = onNewGameSameDifficulty) {
                    Text(strings.playAgain)
                }
            },
            dismissButton = {
                TextButton(onClick = onBackHome) {
                    Text(strings.mainMenu)
                }
            },
        )
    }

    // Game Over Dialog (Mistake limit reached)
    if (gameState.status == GameStatus.LOST) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(strings.gameOverTitle, fontWeight = FontWeight.Bold) },
            text = { Text(strings.gameOverMessage) },
            confirmButton = {
                Button(onClick = onContinueWithoutLimit) {
                    Text(strings.continueWithoutLimit)
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = onBackHome) {
                        Text(strings.mainMenu)
                    }
                    TextButton(onClick = onNewGameSameDifficulty) {
                        Text(strings.playAgain)
                    }
                }
            },
        )
    }
}

@Composable
private fun StatusRow(
    gameState: GameState,
    settings: GameSettings,
    isLargeScreen: Boolean,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val textStyle = if (isLargeScreen) {
        MaterialTheme.typography.titleSmall
    } else {
        MaterialTheme.typography.bodyMedium
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val mistakeText = if (settings.mistakeLimitEnabled) {
            "${strings.mistakes}: ${gameState.mistakes}/${settings.maxMistakes}"
        } else {
            "${strings.mistakes}: ${gameState.mistakes}"
        }
        Text(
            text = mistakeText,
            style = textStyle,
            color = if (gameState.mistakes > 0) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
            },
            fontWeight = FontWeight.Medium,
        )

        if (settings.showTimer) {
            Text(
                text = formatDuration(gameState.elapsedSeconds),
                style = textStyle,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
            )
        }
    }
}

@Composable
private fun ActionToolbar(
    gameState: GameState,
    isLargeScreen: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onErase: () -> Unit,
    onToggleNotes: () -> Unit,
    onRequestHint: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val iconSize = if (isLargeScreen) 28.dp else 24.dp

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ToolButton(
            icon = Icons.AutoMirrored.Filled.Undo,
            label = strings.undo,
            iconSize = iconSize,
            enabled = gameState.canUndo && gameState.status == GameStatus.IN_PROGRESS,
            onClick = onUndo,
        )
        ToolButton(
            icon = Icons.AutoMirrored.Filled.Redo,
            label = strings.redo,
            iconSize = iconSize,
            enabled = gameState.canRedo && gameState.status == GameStatus.IN_PROGRESS,
            onClick = onRedo,
        )
        ToolButton(
            icon = Icons.AutoMirrored.Filled.Backspace,
            label = strings.erase,
            iconSize = iconSize,
            enabled = gameState.status == GameStatus.IN_PROGRESS,
            onClick = onErase,
        )
        NotesToolButton(
            isActive = gameState.notesMode,
            iconSize = iconSize,
            enabled = gameState.status == GameStatus.IN_PROGRESS,
            onClick = onToggleNotes,
        )
        ToolButton(
            icon = Icons.Default.Lightbulb,
            label = strings.hint,
            iconSize = iconSize,
            enabled = gameState.status == GameStatus.IN_PROGRESS,
            onClick = onRequestHint,
        )
    }
}

@Composable
private fun RowNumberPad(
    gameState: GameState,
    settings: GameSettings,
    remainingCounts: Map<Int, Int>,
    availableWidth: Dp,
    onInputNumber: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val keyWidth = (availableWidth - 32.dp) / 9f
    val density = LocalDensity.current
    val digitFontSize = with(density) { (keyWidth * 0.52f).coerceIn(16.dp, 30.dp).toSp() }
    val countFontSize = with(density) { (keyWidth * 0.26f).coerceIn(9.dp, 14.dp).toSp() }
    val keyHeight = (keyWidth * 1.45f).coerceIn(50.dp, 72.dp)

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (digit in 1..9) {
            val remaining = remainingCounts[digit] ?: 0
            val isCompleted = remaining == 0 && settings.hideCompletedNumbers
            NumberKeyButton(
                digit = digit,
                remaining = remaining,
                dimmed = isCompleted,
                enabled = gameState.status == GameStatus.IN_PROGRESS && !isCompleted,
                digitFontSize = digitFontSize,
                countFontSize = countFontSize,
                keyHeight = keyHeight,
                onClick = { onInputNumber(digit) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun GridNumberPad(
    gameState: GameState,
    settings: GameSettings,
    remainingCounts: Map<Int, Int>,
    onInputNumber: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (row in 0..2) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (col in 1..3) {
                    val digit = row * 3 + col
                    val remaining = remainingCounts[digit] ?: 0
                    val isCompleted = remaining == 0 && settings.hideCompletedNumbers
                    NumberKeyButton(
                        digit = digit,
                        remaining = remaining,
                        dimmed = isCompleted,
                        enabled = gameState.status == GameStatus.IN_PROGRESS && !isCompleted,
                        digitFontSize = 26.sp,
                        countFontSize = 12.sp,
                        keyHeight = 64.dp,
                        onClick = { onInputNumber(digit) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun SudokuBoardGrid(
    gameState: GameState,
    settings: GameSettings,
    activeHint: Hint?,
    remoteSelectedPosition: Position? = null,
    onSelectCell: (Position) -> Unit,
) {
    val boardColors = LocalSudokuBoardColors.current
    val selected = gameState.selectedPosition
    val selectedValue = selected?.let { gameState.board[it].value }?.takeIf { it != 0 }
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(8.dp))
            .background(boardColors.boardBackground),
    ) {
        // Dynamically scale digit & note fonts proportionally to cell resolution
        val cellSize = minOf(maxWidth, maxHeight) / 9f
        val digitFontSize = with(density) { (cellSize * 0.58f).coerceIn(14.dp, 44.dp).toSp() }
        val noteFontSize = with(density) { (cellSize * 0.24f).coerceIn(7.dp, 16.dp).toSp() }
        val thinStrokeDp = (cellSize * 0.024f).coerceIn(1.dp, 1.5.dp)
        val thickStrokeDp = (cellSize * 0.062f).coerceIn(2.2.dp, 3.5.dp)

        Column(modifier = Modifier.fillMaxSize()) {
            for (r in 0..8) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    for (c in 0..8) {
                        val pos = Position(r, c)
                        val cell = gameState.board[pos]
                        val isSelected = selected == pos
                        val isRelated = settings.highlightRelatedCells && selected != null && !isSelected &&
                            (selected.row == r || selected.col == c || selected.boxIndex == pos.boxIndex)
                        val isSameNumber = settings.highlightSameNumbers && selectedValue != null &&
                            !isSelected && cell.value == selectedValue
                        val isMistake = settings.highlightMistakes && cell.isFilled && !cell.isGiven &&
                            cell.value != gameState.solution[pos].value
                        val isHintTarget = activeHint?.position == pos
                        val isHintRelated = activeHint != null && pos in activeHint.relatedPositions
                        val isRemoteSelected = remoteSelectedPosition == pos

                        val bgColor = when {
                            isMistake -> boardColors.errorCell
                            isHintTarget -> boardColors.hintCell
                            isSelected -> boardColors.selectedCell
                            isRemoteSelected -> Color(0xFF10B981).copy(alpha = 0.24f)
                            isHintRelated -> boardColors.hintRelatedCell
                            isSameNumber -> boardColors.sameNumberCell
                            isRelated -> boardColors.relatedCell
                            else -> Color.Transparent
                        }

                        SudokuCellView(
                            cell = cell,
                            backgroundColor = bgColor,
                            isMistake = isMistake,
                            digitFontSize = digitFontSize,
                            noteFontSize = noteFontSize,
                            onClick = { onSelectCell(pos) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    }
                }
            }
        }

        // Crisp 9x9 Grid Lines overlay
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cellW = size.width / 9f
            val cellH = size.height / 9f
            val thinStroke = thinStrokeDp.toPx()
            val thickStroke = thickStrokeDp.toPx()

            for (i in 0..9) {
                val isThick = i % 3 == 0
                val stroke = if (isThick) thickStroke else thinStroke
                val color = if (isThick) boardColors.thickGridLine else boardColors.thinGridLine

                val x = i * cellW
                drawLine(
                    color = color,
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = stroke,
                )

                val y = i * cellH
                drawLine(
                    color = color,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = stroke,
                )
            }

            // Partner's selected cell indicator (co-op)
            if (remoteSelectedPosition != null) {
                val inset = thickStroke * 0.6f
                drawRect(
                    color = Color(0xFF10B981),
                    topLeft = Offset(
                        x = remoteSelectedPosition.col * cellW + inset,
                        y = remoteSelectedPosition.row * cellH + inset,
                    ),
                    size = Size(
                        width = (cellW - inset * 2f).coerceAtLeast(1f),
                        height = (cellH - inset * 2f).coerceAtLeast(1f),
                    ),
                    style = Stroke(width = thickStroke * 1.15f),
                )
            }
        }
    }
}

@Composable
private fun SudokuCellView(
    cell: Cell,
    backgroundColor: Color,
    isMistake: Boolean,
    digitFontSize: TextUnit,
    noteFontSize: TextUnit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val boardColors = LocalSudokuBoardColors.current

    Box(
        modifier = modifier
            .background(backgroundColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (cell.isFilled) {
            Text(
                text = cell.value.toString(),
                fontSize = digitFontSize,
                lineHeight = digitFontSize,
                fontWeight = if (cell.isGiven) FontWeight.Bold else FontWeight.Medium,
                color = when {
                    isMistake -> boardColors.errorText
                    cell.isGiven -> boardColors.givenText
                    else -> boardColors.userText
                },
            )
        } else if (cell.notes.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(1.dp),
            ) {
                for (nr in 0..2) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    ) {
                        for (nc in 0..2) {
                            val digit = nr * 3 + nc + 1
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (digit in cell.notes) {
                                    Text(
                                        text = digit.toString(),
                                        fontSize = noteFontSize,
                                        lineHeight = noteFontSize,
                                        color = boardColors.notesText,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PausedBoardPlaceholder(onResume: () -> Unit) {
    val strings = LocalAppStrings.current
    Surface(
        modifier = Modifier.fillMaxSize(),
        shape = RoundedCornerShape(12.dp),
        tonalElevation = 4.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = strings.gamePaused,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = strings.gamePausedHint,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))
            Button(onClick = onResume) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(strings.resume)
            }
        }
    }
}

@Composable
private fun HintBanner(
    hint: Hint,
    onApply: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(
                text = strings.hintTitle(hint.type),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = strings.hintBody(hint.type, hint.value),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onDismiss) {
                    Text(strings.hintDismiss)
                }
                Spacer(Modifier.width(4.dp))
                Button(
                    onClick = onApply,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                ) {
                    Text("${strings.hintApply} (${hint.value})")
                }
            }
        }
    }
}

@Composable
private fun ToolButton(
    icon: ImageVector,
    label: String,
    iconSize: Dp,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .alpha(if (enabled) 1f else 0.38f),
    ) {
        Icon(imageVector = icon, contentDescription = label, modifier = Modifier.size(iconSize))
        Spacer(Modifier.height(2.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun NotesToolButton(
    isActive: Boolean,
    iconSize: Dp,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val strings = LocalAppStrings.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .alpha(if (enabled) 1f else 0.38f),
    ) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = if (isActive) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                ) {
                    Text(
                        text = if (isActive) strings.notesOn else strings.notesOff,
                        fontSize = 8.sp,
                    )
                }
            }
        ) {
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = strings.notes,
                tint = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(iconSize),
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = strings.notes,
            style = MaterialTheme.typography.labelSmall,
            color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun NumberKeyButton(
    digit: Int,
    remaining: Int,
    dimmed: Boolean,
    enabled: Boolean,
    digitFontSize: TextUnit,
    countFontSize: TextUnit,
    keyHeight: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .height(keyHeight)
            .alpha(if (dimmed) 0.25f else 1f),
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(vertical = 4.dp, horizontal = 0.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = digit.toString(),
                fontSize = digitFontSize,
                lineHeight = digitFontSize,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = remaining.toString(),
                fontSize = countFontSize,
                lineHeight = countFontSize,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            )
        }
    }
}
