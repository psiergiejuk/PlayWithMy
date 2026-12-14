package com.fouronly.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fouronly.app.ui.theme.LocalFourPalette
import com.fouronly.core.BoardPos
import com.fouronly.core.GameMode
import com.fouronly.core.GameSettings
import com.fouronly.core.GameState
import com.fouronly.core.GameStatus
import com.fouronly.core.Player

fun formatTime(seconds: Long): String {
    val mins = seconds / 60
    val secs = seconds % 60
    return "%02d:%02d".format(mins, secs)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameScreen(
    state: GameState,
    settings: GameSettings,
    strings: AppStrings,
    isAiThinking: Boolean,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onTogglePause: () -> Unit,
    onColumnTapped: (Int) -> Boolean,
    onUndo: () -> Unit,
    onRequestHint: () -> Unit,
    onRestart: () -> Unit
) {
    val view = LocalView.current
    DisposableEffect(settings.keepScreenOn, state.isPaused, state.isGameOver) {
        view.keepScreenOn = settings.keepScreenOn && !state.isPaused && !state.isGameOver
        onDispose { view.keepScreenOn = false }
    }

    val haptic = LocalHapticFeedback.current
    val palette = LocalFourPalette.current

    val subtitle = buildString {
        append(strings.modeName(state.mode))
        if (state.mode == GameMode.VS_AI) {
            append(" • ")
            append(strings.difficultyName(state.aiDifficulty))
        }
        if (settings.showTimer) {
            append("  •  ")
            append(formatTime(state.elapsedSeconds))
        }
    }

    val turnText = when {
        state.isGameOver -> when (state.status) {
            GameStatus.PLAYER_1_WON -> if (state.mode == GameMode.VS_AI) strings.youWonTitle else strings.player1WonTitle
            GameStatus.PLAYER_2_WON -> if (state.mode == GameMode.VS_AI) strings.aiWonTitle else strings.player2WonTitle
            GameStatus.DRAW -> strings.drawTitle
            GameStatus.IN_PROGRESS -> ""
        }
        state.mode == GameMode.VS_AI -> {
            if (isAiThinking || state.currentPlayer == Player.PLAYER_2) strings.aiThinking else strings.yourTurn
        }
        else -> {
            if (state.currentPlayer == Player.PLAYER_1) strings.player1Turn else strings.player2Turn
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.back)
                    }
                },
                title = {
                    Column {
                        Text(
                            text = strings.appTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onTogglePause, enabled = !state.isGameOver) {
                        Icon(
                            imageVector = if (state.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = if (state.isPaused) strings.resume else strings.pause
                        )
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = strings.settings)
                    }
                }
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            val availableW = maxWidth
            val availableH = maxHeight
            val isWideLayout = availableW >= 600.dp || availableW > availableH * 1.15f
            val boardAspect = state.board.cols.toFloat() / state.board.rows.toFloat()

            val discColor = when {
                state.status == GameStatus.PLAYER_1_WON -> palette.player1Disc
                state.status == GameStatus.PLAYER_2_WON -> palette.player2Disc
                state.currentPlayer == Player.PLAYER_1 -> palette.player1Disc
                else -> palette.player2Disc
            }

            val turnBanner: @Composable (Modifier) -> Unit = { bannerModifier ->
                Surface(
                    modifier = bannerModifier,
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(discColor)
                        )
                        Text(
                            text = turnText,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }

            val hintArrows: @Composable (Modifier) -> Unit = { arrowsModifier ->
                Row(
                    modifier = arrowsModifier.height(24.dp)
                ) {
                    for (c in 0 until state.board.cols) {
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            if (state.hintColumn == c && !state.isPaused && !state.isGameOver) {
                                Icon(
                                    imageVector = Icons.Default.ArrowDownward,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }

            val boardSlot: @Composable (Modifier) -> Unit = { boardModifier ->
                if (state.isPaused) {
                    Surface(
                        modifier = boardModifier.aspectRatio(boardAspect),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = strings.gamePausedTitle,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = strings.gamePausedBody,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(16.dp))
                            Button(onClick = onTogglePause) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(strings.resume)
                            }
                        }
                    }
                } else {
                    ConnectFourBoardView(
                        state = state,
                        modifier = boardModifier,
                        onColumnTapped = { col ->
                            val ok = onColumnTapped(col)
                            if (ok && settings.hapticFeedback) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                    )
                }
            }

            if (isWideLayout) {
                // 2-pane adaptive layout for unfolded foldables, tablets, and landscape
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val boardWidth = minOf(
                        availableW * 0.62f,
                        (availableH - 32.dp).coerceAtLeast(180.dp) * boardAspect
                    ).coerceAtLeast(220.dp)

                    Column(
                        modifier = Modifier.width(boardWidth),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        hintArrows(Modifier.fillMaxWidth())
                        boardSlot(Modifier.fillMaxWidth())
                    }

                    Card(
                        modifier = Modifier
                            .widthIn(min = 220.dp, max = 320.dp)
                            .fillMaxHeight(0.9f),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            turnBanner(Modifier.fillMaxWidth())

                            Spacer(Modifier.weight(1f))

                            OutlinedButton(
                                onClick = onUndo,
                                enabled = !state.isPaused && !isAiThinking && state.moveHistory.isNotEmpty(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(strings.undo, maxLines = 1)
                            }
                            FilledTonalButton(
                                onClick = onRequestHint,
                                enabled = !state.isPaused && !isAiThinking && !state.isGameOver,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.Lightbulb, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("${strings.hint} (${state.hintsUsed})", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onRestart,
                                enabled = !state.isPaused,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(strings.restart, maxLines = 1)
                            }
                        }
                    }
                }
            } else {
                // Compact portrait layout with bounded board height so square-ish screens never clip controls
                val boardWidth = minOf(
                    availableW,
                    (availableH - 160.dp).coerceAtLeast(180.dp) * boardAspect
                ).coerceAtLeast(200.dp)

                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    turnBanner(Modifier)

                    hintArrows(Modifier.width(boardWidth))

                    boardSlot(Modifier.width(boardWidth))

                    Spacer(Modifier.height(4.dp))

                    // Action toolbar: Undo, Hint, Restart
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onUndo,
                            enabled = !state.isPaused && !isAiThinking && state.moveHistory.isNotEmpty(),
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.undo, maxLines = 1)
                        }
                        FilledTonalButton(
                            onClick = onRequestHint,
                            enabled = !state.isPaused && !isAiThinking && !state.isGameOver,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Lightbulb, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("${strings.hint} (${state.hintsUsed})", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onRestart,
                            enabled = !state.isPaused,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.restart, maxLines = 1)
                        }
                    }
                }
            }
        }
    }

    if (state.isGameOver) {
        AlertDialog(
            onDismissRequest = {},
            title = {
                Text(text = turnText, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${strings.timeLabel}: ${formatTime(state.elapsedSeconds)}")
                    Text("${strings.movesLabel}: ${state.moveHistory.size}")
                    Text("${strings.hintsUsedLabel}: ${state.hintsUsed}")
                }
            },
            confirmButton = {
                Button(onClick = onRestart) {
                    Text(strings.rematch)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = onBack) {
                    Text(strings.backHome)
                }
            }
        )
    }
}

@Composable
private fun ConnectFourBoardView(
    state: GameState,
    modifier: Modifier = Modifier,
    onColumnTapped: (Int) -> Unit
) {
    val palette = LocalFourPalette.current
    val board = state.board
    val winningSet = remember(state.winningCells) { state.winningCells.toSet() }
    val lastMove = state.lastMove

    // Animate the most recently dropped disc from top (-1f) to its landing row
    val dropProgress = remember(lastMove) { Animatable(if (lastMove != null) 0f else 1f) }
    LaunchedEffect(lastMove) {
        if (lastMove != null) {
            dropProgress.snapTo(0f)
            dropProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 220)
            )
        }
    }

    Surface(
        modifier = modifier
            .aspectRatio(board.cols.toFloat() / board.rows.toFloat()),
        shape = RoundedCornerShape(18.dp),
        color = palette.boardFrame,
        border = BorderStroke(2.5.dp, palette.boardFrameBorder),
        shadowElevation = 4.dp
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp)
                .pointerInput(board) {
                    detectTapGestures { offset ->
                        val colWidth = size.width.toFloat() / board.cols
                        val tappedCol = (offset.x / colWidth).toInt().coerceIn(0, board.cols - 1)
                        onColumnTapped(tappedCol)
                    }
                }
        ) {
            val cellW = size.width / board.cols
            val cellH = size.height / board.rows
            val radius = minOf(cellW, cellH) * 0.40f

            // Highlight hint column
            val hintCol = state.hintColumn
            if (hintCol != null && hintCol in 0 until board.cols) {
                drawRect(
                    color = palette.hintColumnTint,
                    topLeft = Offset(hintCol * cellW, 0f),
                    size = Size(cellW, size.height)
                )
            }

            // Draw empty slots first
            for (r in 0 until board.rows) {
                for (c in 0 until board.cols) {
                    val center = Offset((c + 0.5f) * cellW, (r + 0.5f) * cellH)
                    drawCircle(
                        color = palette.emptySlot,
                        radius = radius,
                        center = center
                    )
                }
            }

            // Draw placed discs
            for (r in 0 until board.rows) {
                for (c in 0 until board.cols) {
                    val disc = board.cellAt(r, c) ?: continue
                    val isLast = lastMove != null && lastMove.row == r && lastMove.col == c
                    val targetY = (r + 0.5f) * cellH
                    val startY = -radius
                    val cy = if (isLast) {
                        startY + (targetY - startY) * dropProgress.value
                    } else {
                        targetY
                    }
                    val cx = (c + 0.5f) * cellW
                    val center = Offset(cx, cy)

                    val fill = if (disc == Player.PLAYER_1) palette.player1Disc else palette.player2Disc
                    val rim = if (disc == Player.PLAYER_1) palette.player1Rim else palette.player2Rim

                    drawCircle(color = fill, radius = radius, center = center)
                    drawCircle(
                        color = rim,
                        radius = radius * 0.78f,
                        center = center,
                        style = Stroke(width = radius * 0.14f)
                    )

                    if (BoardPos(r, c) in winningSet) {
                        drawCircle(
                            color = palette.winningRing,
                            radius = radius * 0.96f,
                            center = center,
                            style = Stroke(width = radius * 0.18f)
                        )
                    }
                }
            }
        }
    }
}
