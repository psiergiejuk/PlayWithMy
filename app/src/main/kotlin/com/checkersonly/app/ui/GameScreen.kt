package com.checkersonly.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.checkersonly.app.ui.theme.LocalCheckersPalette
import com.checkersonly.core.CheckersBoard
import com.checkersonly.core.GameMode
import com.checkersonly.core.GameSettings
import com.checkersonly.core.GameState
import com.checkersonly.core.GameStatus
import com.checkersonly.core.Player
import com.checkersonly.core.Pos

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
    onSquareTapped: (Pos) -> Boolean,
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
    val palette = LocalCheckersPalette.current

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
            GameStatus.WHITE_WON -> if (state.mode == GameMode.VS_AI) strings.youWonTitle else strings.whiteWonTitle
            GameStatus.BLACK_WON -> if (state.mode == GameMode.VS_AI) strings.aiWonTitle else strings.blackWonTitle
            GameStatus.DRAW -> strings.drawTitle
            GameStatus.IN_PROGRESS -> ""
        }
        state.mode == GameMode.VS_AI -> {
            if (isAiThinking || state.currentPlayer == Player.BLACK) strings.aiThinking else strings.yourTurn
        }
        else -> {
            if (state.currentPlayer == Player.WHITE) strings.whiteTurn else strings.blackTurn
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
            // Adaptive breakpoint for unfolded foldables, tablets, and landscape mode
            val availableW = maxWidth
            val availableH = maxHeight
            val isWideLayout = availableW >= 600.dp || availableW > availableH * 1.15f

            val boardSlot: @Composable (Modifier) -> Unit = { boardModifier ->
                if (state.isPaused) {
                    Surface(
                        modifier = boardModifier.aspectRatio(1f),
                        shape = RoundedCornerShape(16.dp),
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
                    CheckersBoardView(
                        state = state,
                        modifier = boardModifier,
                        onSquareTapped = { pos ->
                            val handled = onSquareTapped(pos)
                            if (handled && settings.hapticFeedback) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                    )
                }
            }

            if (isWideLayout) {
                // 2-pane adaptive layout for tablets, unfolded foldables, and landscape
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val boardSize = minOf(availableH, availableW * 0.62f)
                    Box(
                        modifier = Modifier.size(boardSize),
                        contentAlignment = Alignment.Center
                    ) {
                        boardSlot(Modifier.fillMaxSize())
                    }

                    Card(
                        modifier = Modifier
                            .widthIn(min = 240.dp, max = 340.dp)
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
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            TurnBadge(
                                turnText = turnText,
                                isWhite = state.currentPlayer == Player.WHITE,
                                palette = palette,
                                modifier = Modifier.fillMaxWidth()
                            )

                            if (state.hasMandatoryCapture && !state.isPaused && !state.isGameOver) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = strings.mandatoryCaptureBanner,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }

                            PieceCounterRow(
                                strings = strings,
                                whiteCount = state.whitePiecesCount,
                                blackCount = state.blackPiecesCount,
                                palette = palette
                            )

                            Spacer(Modifier.weight(1f))

                            OutlinedButton(
                                onClick = onUndo,
                                enabled = !state.isPaused && !isAiThinking && state.history.isNotEmpty(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(strings.undo)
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
                                Text("${strings.hint} (${state.hintsUsed})")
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
                                Text(strings.restart)
                            }
                        }
                    }
                }
            } else {
                // Compact portrait layout for phones
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TurnBadge(
                            turnText = turnText,
                            isWhite = state.currentPlayer == Player.WHITE,
                            palette = palette
                        )
                        if (state.hasMandatoryCapture && !state.isPaused && !state.isGameOver) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.errorContainer
                            ) {
                                Text(
                                    text = strings.mandatoryCaptureBanner,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    PieceCounterRow(
                        strings = strings,
                        whiteCount = state.whitePiecesCount,
                        blackCount = state.blackPiecesCount,
                        palette = palette
                    )

                    val maxBoard = minOf(availableW, availableH - 170.dp)
                    boardSlot(Modifier.size(maxBoard))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onUndo,
                            enabled = !state.isPaused && !isAiThinking && state.history.isNotEmpty(),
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
            title = { Text(text = turnText, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${strings.timeLabel}: ${formatTime(state.elapsedSeconds)}")
                    Text("${strings.movesLabel}: ${state.history.size}")
                    Text("${strings.hintsUsedLabel}: ${state.hintsUsed}")
                }
            },
            confirmButton = {
                Button(onClick = onRestart) { Text(strings.rematch) }
            },
            dismissButton = {
                OutlinedButton(onClick = onBack) { Text(strings.backHome) }
            }
        )
    }
}

@Composable
private fun TurnBadge(
    turnText: String,
    isWhite: Boolean,
    palette: com.checkersonly.app.ui.theme.CheckersPalette,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(if (isWhite) palette.whitePieceFill else palette.blackPieceFill)
                    .border(1.5.dp, if (isWhite) palette.whitePieceRim else palette.blackPieceRim, CircleShape)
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

@Composable
private fun PieceCounterRow(
    strings: AppStrings,
    whiteCount: Int,
    blackCount: Int,
    palette: com.checkersonly.app.ui.theme.CheckersPalette
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(palette.whitePieceFill)
                    .border(1.5.dp, palette.whitePieceRim, CircleShape)
            )
            Text(
                text = "${strings.whitePiecesLabel}: $whiteCount",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(palette.blackPieceFill)
                    .border(1.5.dp, palette.blackPieceRim, CircleShape)
            )
            Text(
                text = "${strings.blackPiecesLabel}: $blackCount",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun CheckersBoardView(
    state: GameState,
    modifier: Modifier = Modifier,
    onSquareTapped: (Pos) -> Unit
) {
    val palette = LocalCheckersPalette.current
    val board = state.board
    val size = CheckersBoard.SIZE
    val selectedMoves = state.movesForSelected
    val movableOrigins = state.legalMoves.map { it.from }.toSet()

    Surface(
        modifier = modifier.aspectRatio(1f),
        shape = RoundedCornerShape(16.dp),
        color = palette.boardBorder,
        border = BorderStroke(3.dp, palette.boardBorder),
        shadowElevation = 4.dp
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp)
                .pointerInput(board, state.selectedPos, state.currentPlayer) {
                    detectTapGestures { offset ->
                        val cellW = this.size.width.toFloat() / size
                        val cellH = this.size.height.toFloat() / size
                        val col = (offset.x / cellW).toInt().coerceIn(0, size - 1)
                        val row = (offset.y / cellH).toInt().coerceIn(0, size - 1)
                        onSquareTapped(Pos(row, col))
                    }
                }
        ) {
            val cellW = this.size.width / size
            val cellH = this.size.height / size
            val pieceRadius = minOf(cellW, cellH) * 0.38f

            fun cellCenter(pos: Pos) = Offset(
                x = (pos.col + 0.5f) * cellW,
                y = (pos.row + 0.5f) * cellH
            )

            // Draw 8x8 checkerboard squares
            for (r in 0 until size) {
                for (c in 0 until size) {
                    val isDark = (r + c) % 2 == 1
                    drawRect(
                        color = if (isDark) palette.darkSquare else palette.lightSquare,
                        topLeft = Offset(c * cellW, r * cellH),
                        size = Size(cellW, cellH)
                    )
                }
            }

            // Highlight last move
            state.lastMove?.let { last ->
                for (pos in listOf(last.from, last.to)) {
                    drawRect(
                        color = palette.lastMoveTint,
                        topLeft = Offset(pos.col * cellW, pos.row * cellH),
                        size = Size(cellW, cellH)
                    )
                }
            }

            // Highlight selected square
            state.selectedPos?.let { sel ->
                drawRect(
                    color = palette.selectedHighlight,
                    topLeft = Offset(sel.col * cellW, sel.row * cellH),
                    size = Size(cellW, cellH)
                )
            }

            // Hint line
            state.hintMove?.let { hint ->
                for (i in 0 until hint.path.size - 1) {
                    drawLine(
                        color = palette.hintHighlight,
                        start = cellCenter(hint.path[i]),
                        end = cellCenter(hint.path[i + 1]),
                        strokeWidth = pieceRadius * 0.35f,
                        cap = StrokeCap.Round
                    )
                }
            }

            // Draw pieces
            for (r in 0 until size) {
                for (c in 0 until size) {
                    val pos = Pos(r, c)
                    val piece = board.pieceAt(pos) ?: continue
                    val center = cellCenter(pos)
                    val fill = if (piece.owner == Player.WHITE) palette.whitePieceFill else palette.blackPieceFill
                    val rim = if (piece.owner == Player.WHITE) palette.whitePieceRim else palette.blackPieceRim

                    // Subtle ring on pieces that MUST capture
                    if (state.hasMandatoryCapture && pos in movableOrigins && !state.isGameOver) {
                        drawCircle(
                            color = palette.captureTargetRing,
                            radius = pieceRadius * 1.12f,
                            center = center,
                            style = Stroke(width = pieceRadius * 0.14f)
                        )
                    }

                    drawCircle(color = fill, radius = pieceRadius, center = center)
                    drawCircle(
                        color = rim,
                        radius = pieceRadius * 0.80f,
                        center = center,
                        style = Stroke(width = pieceRadius * 0.14f)
                    )

                    if (piece.isKing) {
                        val cr = pieceRadius * 0.45f
                        val crown = Path().apply {
                            moveTo(center.x - cr, center.y + cr * 0.6f)
                            lineTo(center.x - cr * 0.85f, center.y - cr * 0.5f)
                            lineTo(center.x - cr * 0.3f, center.y + cr * 0.05f)
                            lineTo(center.x, center.y - cr * 0.7f)
                            lineTo(center.x + cr * 0.3f, center.y + cr * 0.05f)
                            lineTo(center.x + cr * 0.85f, center.y - cr * 0.5f)
                            lineTo(center.x + cr, center.y + cr * 0.6f)
                            close()
                        }
                        drawPath(crown, color = palette.kingCrown)
                    }
                }
            }

            // Draw legal destination markers for selected piece
            for (move in selectedMoves) {
                val destCenter = cellCenter(move.to)
                drawCircle(
                    color = if (move.isCapture) palette.captureTargetRing else palette.legalTargetDot,
                    radius = pieceRadius * 0.36f,
                    center = destCenter
                )
            }
        }
    }
}
