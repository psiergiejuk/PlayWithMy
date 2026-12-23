package com.chessonly.app.ui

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
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessonly.app.ui.theme.ChessPalette
import com.chessonly.app.ui.theme.LocalChessPalette
import com.chessonly.core.ChessBoard
import com.chessonly.core.ChessPiece
import com.chessonly.core.GameMode
import com.chessonly.core.GameSettings
import com.chessonly.core.GameState
import com.chessonly.core.GameStatus
import com.chessonly.core.HintSuggestion
import com.chessonly.core.PieceColor
import com.chessonly.core.PieceType
import com.chessonly.core.Square
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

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
    isHintThinking: Boolean = false,
    forceFlipBoard: Boolean? = null,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onTogglePause: () -> Unit,
    onSquareTapped: (Square) -> Boolean,
    onSelectPromotion: (PieceType) -> Unit,
    onCancelPromotion: () -> Unit,
    onUndo: () -> Unit,
    onRequestHint: () -> Unit,
    onDismissHint: () -> Unit,
    onRestart: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val palette = LocalChessPalette.current

    val flipBoard = forceFlipBoard ?: when (state.mode) {
        GameMode.VS_AI -> state.humanColor == PieceColor.BLACK
        GameMode.TWO_PLAYERS -> settings.flipBoardInTwoPlayer && state.currentPlayer == PieceColor.BLACK
    }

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
            GameStatus.WHITE_WON -> when {
                state.mode == GameMode.VS_AI && state.humanColor == PieceColor.WHITE -> strings.youWonTitle
                state.mode == GameMode.VS_AI -> strings.aiWonTitle
                else -> strings.whiteWonTitle
            }
            GameStatus.BLACK_WON -> when {
                state.mode == GameMode.VS_AI && state.humanColor == PieceColor.BLACK -> strings.youWonTitle
                state.mode == GameMode.VS_AI -> strings.aiWonTitle
                else -> strings.blackWonTitle
            }
            GameStatus.DRAW_STALEMATE -> strings.drawStalemateTitle
            GameStatus.DRAW_FIFTY_MOVE -> strings.drawFiftyMoveTitle
            GameStatus.DRAW_INSUFFICIENT -> strings.drawInsufficientTitle
            GameStatus.DRAW_REPETITION -> strings.drawRepetitionTitle
            GameStatus.IN_PROGRESS -> ""
        }
        state.mode == GameMode.VS_AI -> {
            if (isAiThinking || state.currentPlayer != state.humanColor) strings.aiThinking else strings.yourTurn
        }
        else -> {
            if (state.currentPlayer == PieceColor.WHITE) strings.whiteTurn else strings.blackTurn
        }
    }

    val recentMovesText = state.history.takeLast(6).joinToString("  ") { it.san }
    val balance = state.materialBalancePawns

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
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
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
                    ChessBoardView(
                        state = state,
                        palette = palette,
                        flipBoard = flipBoard,
                        showCoordinates = settings.showCoordinates,
                        modifier = boardModifier,
                        onSquareTapped = { sq ->
                            val handled = onSquareTapped(sq)
                            if (handled && settings.hapticFeedback) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                    )
                }
            }

            if (isWideLayout) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val boardSize = minOf(availableH, availableW * 0.60f)
                    Box(
                        modifier = Modifier.size(boardSize),
                        contentAlignment = Alignment.Center
                    ) {
                        boardSlot(Modifier.fillMaxSize())
                    }

                    Card(
                        modifier = Modifier
                            .widthIn(min = 240.dp, max = 340.dp)
                            .fillMaxHeight(0.92f),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            TurnBadge(
                                turnText = turnText,
                                isWhite = state.currentPlayer == PieceColor.WHITE,
                                palette = palette,
                                modifier = Modifier.fillMaxWidth()
                            )

                            if (state.isInCheck && !state.isPaused && !state.isGameOver) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = strings.checkBanner,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    )
                                }
                            }

                            state.hint?.let { hint ->
                                HintBannerCard(
                                    title = "${strings.hintTitlePrefix}: ${strings.hintText(hint)}",
                                    onDismiss = onDismissHint
                                )
                            }

                            CapturedRow(
                                label = strings.whiteLabel,
                                isWhite = true,
                                pieces = state.capturedByWhite,
                                advantage = if (balance > 0) balance else 0,
                                palette = palette
                            )
                            CapturedRow(
                                label = strings.blackLabel,
                                isWhite = false,
                                pieces = state.capturedByBlack,
                                advantage = if (balance < 0) -balance else 0,
                                palette = palette
                            )

                            if (recentMovesText.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                        Text(
                                            text = strings.recentMovesLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = recentMovesText,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.weight(1f))

                            OutlinedButton(
                                onClick = onUndo,
                                enabled = !state.isPaused && !isAiThinking && !isHintThinking && state.history.isNotEmpty(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(strings.undo)
                            }
                            FilledTonalButton(
                                onClick = onRequestHint,
                                enabled = !state.isPaused && !isAiThinking && !isHintThinking && !state.isGameOver &&
                                    !(state.mode == GameMode.VS_AI && state.currentPlayer != state.humanColor),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.Lightbulb, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (isHintThinking) "…" else "${strings.hint} (${state.hintsUsed})"
                                )
                            }
                            OutlinedButton(
                                onClick = onRestart,
                                enabled = !state.isPaused,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp),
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
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TurnBadge(
                            turnText = turnText,
                            isWhite = state.currentPlayer == PieceColor.WHITE,
                            palette = palette
                        )
                        if (state.isInCheck && !state.isPaused && !state.isGameOver) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.errorContainer
                            ) {
                                Text(
                                    text = strings.checkBanner,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    state.hint?.let { hint ->
                        HintBannerCard(
                            title = "${strings.hintTitlePrefix}: ${strings.hintText(hint)}",
                            onDismiss = onDismissHint
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CapturedRow(
                            label = strings.whiteLabel,
                            isWhite = true,
                            pieces = state.capturedByWhite,
                            advantage = if (balance > 0) balance else 0,
                            palette = palette,
                            modifier = Modifier.weight(1f)
                        )
                        CapturedRow(
                            label = strings.blackLabel,
                            isWhite = false,
                            pieces = state.capturedByBlack,
                            advantage = if (balance < 0) -balance else 0,
                            palette = palette,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    val overhead = if (state.hint != null) 215.dp else 168.dp
                    val maxBoard = minOf(availableW, (availableH - overhead).coerceAtLeast(180.dp))
                    boardSlot(Modifier.size(maxBoard))

                    if (recentMovesText.isNotEmpty()) {
                        Text(
                            text = recentMovesText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onUndo,
                            enabled = !state.isPaused && !isAiThinking && !isHintThinking && state.history.isNotEmpty(),
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.undo, maxLines = 1)
                        }
                        FilledTonalButton(
                            onClick = onRequestHint,
                            enabled = !state.isPaused && !isAiThinking && !isHintThinking && !state.isGameOver &&
                                !(state.mode == GameMode.VS_AI && state.currentPlayer != state.humanColor),
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Lightbulb, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                if (isHintThinking) "…" else "${strings.hint} (${state.hintsUsed})",
                                maxLines = 1
                            )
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

    if (state.pendingPromotion != null) {
        AlertDialog(
            onDismissRequest = onCancelPromotion,
            title = { Text(strings.promotionTitle, fontWeight = FontWeight.Bold) },
            text = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    for (choice in PieceType.PROMOTION_CHOICES) {
                        Surface(
                            onClick = { onSelectPromotion(choice) },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Canvas(modifier = Modifier.size(38.dp)) {
                                    drawChessPiece(
                                        piece = ChessPiece(state.currentPlayer, choice),
                                        topLeft = Offset.Zero,
                                        cellSize = size.minDimension,
                                        palette = palette
                                    )
                                }
                                Text(
                                    text = strings.pieceName(choice),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                OutlinedButton(onClick = onCancelPromotion) {
                    Text(strings.cancel)
                }
            }
        )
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
private fun HintBannerCard(
    title: String,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Lightbulb,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun TurnBadge(
    turnText: String,
    isWhite: Boolean,
    palette: ChessPalette,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(if (isWhite) palette.whitePieceFill else palette.blackPieceFill)
                    .border(1.5.dp, if (isWhite) palette.whitePieceStroke else palette.blackPieceStroke, CircleShape)
            )
            Text(
                text = turnText,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CapturedRow(
    label: String,
    isWhite: Boolean,
    pieces: List<PieceType>,
    advantage: Int,
    palette: ChessPalette,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(11.dp)
                .clip(CircleShape)
                .background(if (isWhite) palette.whitePieceFill else palette.blackPieceFill)
                .border(1.dp, if (isWhite) palette.whitePieceStroke else palette.blackPieceStroke, CircleShape)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
        if (advantage > 0) {
            Text(
                text = "+$advantage",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy((-2).dp)) {
            val capturedColor = if (isWhite) PieceColor.BLACK else PieceColor.WHITE
            for (pt in pieces.take(6)) {
                Canvas(modifier = Modifier.size(14.dp)) {
                    drawChessPiece(
                        piece = ChessPiece(capturedColor, pt),
                        topLeft = Offset.Zero,
                        cellSize = size.minDimension,
                        palette = palette
                    )
                }
            }
            if (pieces.size > 6) {
                Text(
                    text = "+${pieces.size - 6}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ChessBoardView(
    state: GameState,
    palette: ChessPalette,
    flipBoard: Boolean,
    showCoordinates: Boolean,
    modifier: Modifier = Modifier,
    onSquareTapped: (Square) -> Unit
) {
    val board = state.board
    val size = ChessBoard.SIZE
    val selectedMoves = state.movesForSelected
    val checkedKingSquare = if (state.isInCheck) board.findKing(state.currentPlayer) else null

    fun boardToDisplay(sq: Square): Pair<Int, Int> =
        if (flipBoard) (7 - sq.row) to (7 - sq.col) else sq.row to sq.col

    fun displayToBoard(dRow: Int, dCol: Int): Square =
        if (flipBoard) Square(7 - dRow, 7 - dCol) else Square(dRow, dCol)

    Surface(
        modifier = modifier.aspectRatio(1f),
        shape = RoundedCornerShape(14.dp),
        color = palette.boardBorder,
        border = BorderStroke(3.dp, palette.boardBorder),
        shadowElevation = 4.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(board, state.selectedSquare, state.currentPlayer, flipBoard) {
                        detectTapGestures { offset ->
                            val cellW = this.size.width.toFloat() / size
                            val cellH = this.size.height.toFloat() / size
                            val dCol = (offset.x / cellW).toInt().coerceIn(0, size - 1)
                            val dRow = (offset.y / cellH).toInt().coerceIn(0, size - 1)
                            onSquareTapped(displayToBoard(dRow, dCol))
                        }
                    }
            ) {
                val cellW = this.size.width / size
                val cellH = this.size.height / size
                val cellMin = minOf(cellW, cellH)

                fun squareCenter(sq: Square): Offset {
                    val (dr, dc) = boardToDisplay(sq)
                    return Offset((dc + 0.5f) * cellW, (dr + 0.5f) * cellH)
                }

                // 1. Squares
                for (dr in 0 until size) {
                    for (dc in 0 until size) {
                        val sq = displayToBoard(dr, dc)
                        drawRect(
                            color = if (sq.isDarkSquare()) palette.darkSquare else palette.lightSquare,
                            topLeft = Offset(dc * cellW, dr * cellH),
                            size = Size(cellW, cellH)
                        )
                    }
                }

                // 2. Last move highlight
                state.lastMove?.let { last ->
                    for (sq in listOf(last.from, last.to)) {
                        val (dr, dc) = boardToDisplay(sq)
                        drawRect(
                            color = palette.lastMoveTint,
                            topLeft = Offset(dc * cellW, dr * cellH),
                            size = Size(cellW, cellH)
                        )
                    }
                }

                // 3. Hint source tint
                state.hint?.let { hint ->
                    val (dr, dc) = boardToDisplay(hint.move.from)
                    drawRect(
                        color = palette.hintSourceTint,
                        topLeft = Offset(dc * cellW, dr * cellH),
                        size = Size(cellW, cellH)
                    )
                }

                // 4. Selected square highlight
                state.selectedSquare?.let { sel ->
                    val (dr, dc) = boardToDisplay(sel)
                    drawRect(
                        color = palette.selectedHighlight,
                        topLeft = Offset(dc * cellW, dr * cellH),
                        size = Size(cellW, cellH)
                    )
                }

                // 5. Check highlight on king
                checkedKingSquare?.let { ksq ->
                    val (dr, dc) = boardToDisplay(ksq)
                    drawRect(
                        color = palette.checkHighlight,
                        topLeft = Offset(dc * cellW, dr * cellH),
                        size = Size(cellW, cellH)
                    )
                }

                // 6. Pieces
                for (dr in 0 until size) {
                    for (dc in 0 until size) {
                        val sq = displayToBoard(dr, dc)
                        val piece = board.pieceAt(sq) ?: continue
                        drawChessPiece(
                            piece = piece,
                            topLeft = Offset(dc * cellW, dr * cellH),
                            cellSize = cellMin,
                            palette = palette
                        )
                    }
                }

                // 7. Legal target indicators for selected piece
                val drawnTargets = HashSet<Square>()
                for (move in selectedMoves) {
                    if (!drawnTargets.add(move.to)) continue
                    val center = squareCenter(move.to)
                    if (move.isCapture) {
                        drawCircle(
                            color = palette.captureTargetRing,
                            radius = cellMin * 0.43f,
                            center = center,
                            style = Stroke(width = cellMin * 0.085f)
                        )
                    } else {
                        drawCircle(
                            color = palette.legalTargetDot,
                            radius = cellMin * 0.16f,
                            center = center
                        )
                    }
                }

                // 8. Hint arrow (drawn above pieces for clarity)
                state.hint?.let { hint: HintSuggestion ->
                    val start = squareCenter(hint.move.from)
                    val end = squareCenter(hint.move.to)
                    val angle = atan2(end.y - start.y, end.x - start.x)
                    val headLen = cellMin * 0.34f
                    val shaftEnd = Offset(
                        x = end.x - cos(angle) * (headLen * 0.65f),
                        y = end.y - sin(angle) * (headLen * 0.65f)
                    )
                    drawLine(
                        color = palette.hintArrow,
                        start = start,
                        end = shaftEnd,
                        strokeWidth = cellMin * 0.13f,
                        cap = StrokeCap.Round
                    )
                    val arrowHead = Path().apply {
                        moveTo(end.x, end.y)
                        lineTo(
                            end.x - headLen * cos(angle - 0.55f),
                            end.y - headLen * sin(angle - 0.55f)
                        )
                        lineTo(
                            end.x - headLen * cos(angle + 0.55f),
                            end.y - headLen * sin(angle + 0.55f)
                        )
                        close()
                    }
                    drawPath(arrowHead, color = palette.hintArrow, style = Fill)
                }
            }

            if (showCoordinates) {
                // Rank labels in top-left corner of each square along left edge
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(start = 2.dp, top = 1.dp)
                ) {
                    for (dr in 0 until size) {
                        val sq = displayToBoard(dr, 0)
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.TopStart) {
                            Text(
                                text = (8 - sq.row).toString(),
                                fontSize = 9.sp,
                                lineHeight = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (sq.isDarkSquare()) palette.coordTextDark else palette.coordTextLight
                            )
                        }
                    }
                }
                // File labels in bottom-right corner of each square along bottom edge
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 1.dp, end = 2.dp)
                ) {
                    for (dc in 0 until size) {
                        val sq = displayToBoard(size - 1, dc)
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.BottomEnd) {
                            Text(
                                text = ('a' + sq.col).toString(),
                                fontSize = 9.sp,
                                lineHeight = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (sq.isDarkSquare()) palette.coordTextDark else palette.coordTextLight
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Draws clean, scalable geometric chess piece silhouettes on Canvas (zero font/emoji dependency). */
private fun DrawScope.drawChessPiece(
    piece: ChessPiece,
    topLeft: Offset,
    cellSize: Float,
    palette: ChessPalette
) {
    val fill = if (piece.color == PieceColor.WHITE) palette.whitePieceFill else palette.blackPieceFill
    val strokeColor = if (piece.color == PieceColor.WHITE) palette.whitePieceStroke else palette.blackPieceStroke
    val outline = Stroke(
        width = (cellSize * 0.055f).coerceAtLeast(1.1f),
        cap = StrokeCap.Round,
        join = StrokeJoin.Round
    )

    val ox = topLeft.x
    val oy = topLeft.y
    val s = cellSize

    fun px(nx: Float) = ox + nx * s
    fun py(ny: Float) = oy + ny * s

    fun drawPedestal() {
        drawRoundRect(
            color = fill,
            topLeft = Offset(px(0.20f), py(0.79f)),
            size = Size(s * 0.60f, s * 0.10f),
            cornerRadius = CornerRadius(s * 0.04f, s * 0.04f),
            style = Fill
        )
        drawRoundRect(
            color = strokeColor,
            topLeft = Offset(px(0.20f), py(0.79f)),
            size = Size(s * 0.60f, s * 0.10f),
            cornerRadius = CornerRadius(s * 0.04f, s * 0.04f),
            style = outline
        )
    }

    when (piece.type) {
        PieceType.PAWN -> {
            val body = Path().apply {
                moveTo(px(0.26f), py(0.79f))
                lineTo(px(0.35f), py(0.56f))
                lineTo(px(0.41f), py(0.44f))
                lineTo(px(0.59f), py(0.44f))
                lineTo(px(0.65f), py(0.56f))
                lineTo(px(0.74f), py(0.79f))
                close()
            }
            drawPath(body, fill, style = Fill)
            drawPath(body, strokeColor, style = outline)
            drawCircle(fill, radius = s * 0.13f, center = Offset(px(0.50f), py(0.30f)), style = Fill)
            drawCircle(strokeColor, radius = s * 0.13f, center = Offset(px(0.50f), py(0.30f)), style = outline)
            drawPedestal()
        }

        PieceType.ROOK -> {
            val tower = Path().apply {
                moveTo(px(0.26f), py(0.79f))
                lineTo(px(0.31f), py(0.40f))
                lineTo(px(0.24f), py(0.34f))
                lineTo(px(0.24f), py(0.18f))
                lineTo(px(0.35f), py(0.18f))
                lineTo(px(0.35f), py(0.27f))
                lineTo(px(0.44f), py(0.27f))
                lineTo(px(0.44f), py(0.18f))
                lineTo(px(0.56f), py(0.18f))
                lineTo(px(0.56f), py(0.27f))
                lineTo(px(0.65f), py(0.27f))
                lineTo(px(0.65f), py(0.18f))
                lineTo(px(0.76f), py(0.18f))
                lineTo(px(0.76f), py(0.34f))
                lineTo(px(0.69f), py(0.40f))
                lineTo(px(0.74f), py(0.79f))
                close()
            }
            drawPath(tower, fill, style = Fill)
            drawPath(tower, strokeColor, style = outline)
            drawPedestal()
        }

        PieceType.KNIGHT -> {
            val knight = Path().apply {
                moveTo(px(0.25f), py(0.79f))
                lineTo(px(0.34f), py(0.56f))
                lineTo(px(0.24f), py(0.52f))
                lineTo(px(0.20f), py(0.43f))
                lineTo(px(0.36f), py(0.24f))
                lineTo(px(0.38f), py(0.14f))
                lineTo(px(0.48f), py(0.21f))
                lineTo(px(0.64f), py(0.24f))
                lineTo(px(0.76f), py(0.44f))
                lineTo(px(0.74f), py(0.79f))
                close()
            }
            drawPath(knight, fill, style = Fill)
            drawPath(knight, strokeColor, style = outline)
            val eyeColor = if (piece.color == PieceColor.WHITE) palette.whitePieceStroke else Color(0xFFE2E8F0)
            drawCircle(color = eyeColor, radius = (s * 0.035f).coerceAtLeast(0.8f), center = Offset(px(0.42f), py(0.34f)))
            drawPedestal()
        }

        PieceType.BISHOP -> {
            val mitre = Path().apply {
                moveTo(px(0.28f), py(0.79f))
                lineTo(px(0.38f), py(0.54f))
                quadraticTo(px(0.27f), py(0.38f), px(0.50f), py(0.19f))
                quadraticTo(px(0.73f), py(0.38f), px(0.62f), py(0.54f))
                lineTo(px(0.72f), py(0.79f))
                close()
            }
            drawPath(mitre, fill, style = Fill)
            drawPath(mitre, strokeColor, style = outline)
            drawLine(
                color = strokeColor,
                start = Offset(px(0.56f), py(0.31f)),
                end = Offset(px(0.45f), py(0.44f)),
                strokeWidth = (s * 0.05f).coerceAtLeast(1f),
                cap = StrokeCap.Round
            )
            drawCircle(fill, radius = s * 0.055f, center = Offset(px(0.50f), py(0.15f)), style = Fill)
            drawCircle(strokeColor, radius = s * 0.055f, center = Offset(px(0.50f), py(0.15f)), style = outline)
            drawPedestal()
        }

        PieceType.QUEEN -> {
            val crown = Path().apply {
                moveTo(px(0.25f), py(0.79f))
                lineTo(px(0.18f), py(0.34f))
                lineTo(px(0.34f), py(0.50f))
                lineTo(px(0.35f), py(0.22f))
                lineTo(px(0.46f), py(0.46f))
                lineTo(px(0.50f), py(0.17f))
                lineTo(px(0.54f), py(0.46f))
                lineTo(px(0.65f), py(0.22f))
                lineTo(px(0.66f), py(0.50f))
                lineTo(px(0.82f), py(0.34f))
                lineTo(px(0.75f), py(0.79f))
                close()
            }
            drawPath(crown, fill, style = Fill)
            drawPath(crown, strokeColor, style = outline)
            for (pt in listOf(0.18f to 0.30f, 0.35f to 0.19f, 0.50f to 0.14f, 0.65f to 0.19f, 0.82f to 0.30f)) {
                drawCircle(fill, radius = s * 0.045f, center = Offset(px(pt.first), py(pt.second)), style = Fill)
                drawCircle(strokeColor, radius = s * 0.045f, center = Offset(px(pt.first), py(pt.second)), style = outline)
            }
            drawPedestal()
        }

        PieceType.KING -> {
            // Cross on top
            val crossStroke = (s * 0.065f).coerceAtLeast(1.2f)
            drawLine(strokeColor, Offset(px(0.50f), py(0.10f)), Offset(px(0.50f), py(0.28f)), strokeWidth = crossStroke, cap = StrokeCap.Round)
            drawLine(strokeColor, Offset(px(0.40f), py(0.17f)), Offset(px(0.60f), py(0.17f)), strokeWidth = crossStroke, cap = StrokeCap.Round)

            val body = Path().apply {
                moveTo(px(0.25f), py(0.79f))
                lineTo(px(0.20f), py(0.44f))
                quadraticTo(px(0.22f), py(0.26f), px(0.42f), py(0.31f))
                quadraticTo(px(0.50f), py(0.34f), px(0.50f), py(0.40f))
                quadraticTo(px(0.50f), py(0.34f), px(0.58f), py(0.31f))
                quadraticTo(px(0.78f), py(0.26f), px(0.80f), py(0.44f))
                lineTo(px(0.75f), py(0.79f))
                close()
            }
            drawPath(body, fill, style = Fill)
            drawPath(body, strokeColor, style = outline)
            drawPedestal()
        }
    }
}
