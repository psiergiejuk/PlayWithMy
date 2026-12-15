package com.tictactoeonly.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

private val MarkXColor = Color(0xFFEF4444) // Coral red
private val MarkOColor = Color(0xFF2563EB) // Vibrant blue
private val WinHighlightColor = Color(0xFF10B981) // Emerald green

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TicTacToeScreen(
    isPl: Boolean,
    state: TttState,
    isAiThinking: Boolean = false,
    isOnline: Boolean = false,
    xLabel: String? = null,
    oLabel: String? = null,
    onBack: () -> Unit,
    onCellClick: (Int) -> Unit,
    onUndo: (() -> Unit)? = null,
    onNewRound: () -> Unit,
    onSelectMode: ((TttMode) -> Unit)? = null,
    onSelectDifficulty: ((TttDifficulty) -> Unit)? = null
) {
    val resolvedXLabel = xLabel ?: when {
        state.mode == TttMode.VS_AI -> if (isPl) "Ty (X)" else "You (X)"
        else -> if (isPl) "Gracz X" else "Player X"
    }
    val resolvedOLabel = oLabel ?: when {
        state.mode == TttMode.VS_AI -> if (isPl) "Komputer (O)" else "Computer (O)"
        else -> if (isPl) "Gracz O" else "Player O"
    }

    val statusText = when (state.status) {
        TttStatus.X_WON -> if (isPl) "Wygrywa $resolvedXLabel!" else "$resolvedXLabel wins!"
        TttStatus.O_WON -> if (isPl) "Wygrywa $resolvedOLabel!" else "$resolvedOLabel wins!"
        TttStatus.DRAW -> if (isPl) "Remis!" else "It's a draw!"
        TttStatus.IN_PROGRESS -> when {
            isAiThinking -> if (isPl) "Komputer myśli..." else "Computer is thinking..."
            state.currentTurn == TttMark.X -> if (isPl) "Ruch: $resolvedXLabel" else "Turn: $resolvedXLabel"
            else -> if (isPl) "Ruch: $resolvedOLabel" else "Turn: $resolvedOLabel"
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (isPl) "Wróć" else "Back"
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = if (isPl) "Kółko i Krzyżyk" else "Tic-Tac-Toe",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        val sub = when {
                            isOnline -> if (isPl) "Gra Online P2P" else "Online P2P game"
                            state.mode == TttMode.VS_AI -> {
                                val diffName = difficultyLabel(state.difficulty, isPl)
                                if (isPl) "Z komputerem • $diffName" else "vs Computer • $diffName"
                            }
                            else -> if (isPl) "2 graczy lokalnie" else "2 players local"
                        }
                        Text(
                            text = sub,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                },
                actions = {
                    if (onUndo != null) {
                        IconButton(onClick = onUndo, enabled = state.canUndo && !isAiThinking) {
                            Icon(
                                Icons.AutoMirrored.Filled.Undo,
                                contentDescription = if (isPl) "Cofnij" else "Undo"
                            )
                        }
                    }
                    IconButton(onClick = onNewRound) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = if (isPl) "Nowa runda" else "New round"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            val screenMaxWidth = maxWidth
            val isWide = screenMaxWidth >= 600.dp || screenMaxWidth > maxHeight * 1.15f

            val controlsPanel: @Composable (Modifier) -> Unit = { mod ->
                Column(
                    modifier = mod,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Scoreboard
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ScorePill(
                            label = resolvedXLabel,
                            score = state.xWins,
                            accent = MarkXColor,
                            active = !state.isGameOver && state.currentTurn == TttMark.X,
                            modifier = Modifier.weight(1f)
                        )
                        ScorePill(
                            label = if (isPl) "Remisy" else "Draws",
                            score = state.draws,
                            accent = MaterialTheme.colorScheme.secondary,
                            active = state.status == TttStatus.DRAW,
                            modifier = Modifier.weight(1f)
                        )
                        ScorePill(
                            label = resolvedOLabel,
                            score = state.oWins,
                            accent = MarkOColor,
                            active = !state.isGameOver && state.currentTurn == TttMark.O,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Status banner
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = when (state.status) {
                            TttStatus.X_WON -> MarkXColor.copy(alpha = 0.14f)
                            TttStatus.O_WON -> MarkOColor.copy(alpha = 0.14f)
                            TttStatus.DRAW -> MaterialTheme.colorScheme.secondaryContainer
                            TttStatus.IN_PROGRESS -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                        }
                    ) {
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }

                    // Mode & AI difficulty controls (offline mode)
                    if (onSelectMode != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = state.mode == TttMode.VS_AI,
                                onClick = { onSelectMode(TttMode.VS_AI) },
                                leadingIcon = {
                                    Icon(Icons.Default.Computer, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text(if (isPl) "Komputer" else "Computer", maxLines = 1) },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = state.mode == TttMode.TWO_PLAYERS,
                                onClick = { onSelectMode(TttMode.TWO_PLAYERS) },
                                leadingIcon = {
                                    Icon(Icons.Default.Groups, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text(if (isPl) "2 graczy" else "2 players", maxLines = 1) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (state.mode == TttMode.VS_AI && onSelectDifficulty != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            for (diff in TttDifficulty.entries) {
                                FilterChip(
                                    selected = state.difficulty == diff,
                                    onClick = { onSelectDifficulty(diff) },
                                    label = { Text(difficultyLabel(diff, isPl), maxLines = 1) }
                                )
                            }
                        }
                    }

                    if (state.isGameOver) {
                        Button(
                            onClick = onNewRound,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (isPl) "Zagraj ponownie" else "Play again")
                        }
                    }
                }
            }

            if (isWide) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        TicTacToeBoard(
                            state = state,
                            enabled = !state.isGameOver && !isAiThinking,
                            onCellClick = onCellClick,
                            modifier = Modifier
                                .widthIn(max = 420.dp)
                                .fillMaxHeight()
                        )
                    }

                    controlsPanel(
                        Modifier
                            .width(minOf(300.dp, screenMaxWidth * 0.44f))
                            .verticalScroll(rememberScrollState())
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    controlsPanel(Modifier.fillMaxWidth())

                    TicTacToeBoard(
                        state = state,
                        enabled = !state.isGameOver && !isAiThinking,
                        onCellClick = onCellClick,
                        modifier = Modifier
                            .widthIn(max = 380.dp)
                            .fillMaxWidth()
                    )

                    Spacer(Modifier.height(4.dp))
                }
            }
        }
    }
}

@Composable
private fun ScorePill(
    label: String,
    score: Int,
    accent: Color,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (active) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            width = if (active) 2.dp else 1.dp,
            color = if (active) accent else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = score.toString(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = accent
            )
        }
    }
}

@Composable
private fun TicTacToeBoard(
    state: TttState,
    enabled: Boolean,
    onCellClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val gridLineColor = MaterialTheme.colorScheme.outlineVariant

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 3.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .padding(14.dp)
        ) {
            // 3x3 interactive grid
            Column(modifier = Modifier.fillMaxSize()) {
                for (row in 0..2) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        for (col in 0..2) {
                            val idx = row * 3 + col
                            val mark = state.cells[idx]
                            val isWinningCell = idx in state.winningLine
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .padding(4.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .semantics { contentDescription = "cell_$idx" }
                                    .clickable(enabled = enabled && mark == null) { onCellClick(idx) },
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    if (isWinningCell) {
                                        drawRoundRect(
                                            color = WinHighlightColor.copy(alpha = 0.20f),
                                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(24f, 24f)
                                        )
                                    }
                                    val pad = minOf(size.width, size.height) * 0.22f
                                    val strokeW = (minOf(size.width, size.height) * 0.12f).coerceIn(6f, 18f)
                                    when (mark) {
                                        TttMark.X -> {
                                            drawLine(
                                                color = MarkXColor,
                                                start = Offset(pad, pad),
                                                end = Offset(size.width - pad, size.height - pad),
                                                strokeWidth = strokeW,
                                                cap = StrokeCap.Round
                                            )
                                            drawLine(
                                                color = MarkXColor,
                                                start = Offset(size.width - pad, pad),
                                                end = Offset(pad, size.height - pad),
                                                strokeWidth = strokeW,
                                                cap = StrokeCap.Round
                                            )
                                        }
                                        TttMark.O -> {
                                            val radius = (minOf(size.width, size.height) * 0.5f - pad).coerceAtLeast(4f)
                                            drawCircle(
                                                color = MarkOColor,
                                                radius = radius,
                                                center = Offset(size.width * 0.5f, size.height * 0.5f),
                                                style = Stroke(width = strokeW)
                                            )
                                        }
                                        null -> Unit
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Crisp grid lines + winning strike-through overlay
            Canvas(modifier = Modifier.fillMaxSize()) {
                val thirdW = size.width / 3f
                val thirdH = size.height / 3f
                val lineStroke = (minOf(size.width, size.height) * 0.016f).coerceIn(3f, 7f)

                for (i in 1..2) {
                    val x = thirdW * i
                    drawLine(
                        color = gridLineColor,
                        start = Offset(x, 8f),
                        end = Offset(x, size.height - 8f),
                        strokeWidth = lineStroke,
                        cap = StrokeCap.Round
                    )
                    val y = thirdH * i
                    drawLine(
                        color = gridLineColor,
                        start = Offset(8f, y),
                        end = Offset(size.width - 8f, y),
                        strokeWidth = lineStroke,
                        cap = StrokeCap.Round
                    )
                }

                if (state.winningLine.size == 3) {
                    val first = state.winningLine.first()
                    val last = state.winningLine.last()
                    fun centerOf(idx: Int) = Offset(
                        x = ((idx % 3) + 0.5f) * thirdW,
                        y = ((idx / 3) + 0.5f) * thirdH
                    )
                    drawLine(
                        color = WinHighlightColor,
                        start = centerOf(first),
                        end = centerOf(last),
                        strokeWidth = lineStroke * 2.2f,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

private fun difficultyLabel(difficulty: TttDifficulty, isPl: Boolean): String = when (difficulty) {
    TttDifficulty.EASY -> if (isPl) "Łatwy" else "Easy"
    TttDifficulty.MEDIUM -> if (isPl) "Średni" else "Medium"
    TttDifficulty.HARD -> if (isPl) "Trudny" else "Hard"
    TttDifficulty.EXPERT -> if (isPl) "Ekspert" else "Expert"
}
