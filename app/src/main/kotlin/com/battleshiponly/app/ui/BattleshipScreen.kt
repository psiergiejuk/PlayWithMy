package com.battleshiponly.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val OceanCellBg = Color(0xFFE0F2FE)
private val OceanGridLine = Color(0xFF7DD3FC)
private val ShipHullColor = Color(0xFF334155)
private val HitColor = Color(0xFFEF4444)
private val SunkColor = Color(0xFF991B1B)
private val MissDotColor = Color(0xFF0369A1)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BattleshipScreen(
    isPl: Boolean,
    state: BsGameState,
    isOnline: Boolean = false,
    waitingForOpponentReady: Boolean = false,
    opponentLabel: String? = null,
    onBack: () -> Unit,
    onRandomizeFleet: () -> Unit,
    onClearFleet: () -> Unit,
    onToggleOrientation: () -> Unit,
    onPlaceShipCell: (BsPos) -> Unit,
    onStartOrReady: () -> Unit,
    onFireAtEnemy: (BsPos) -> Unit,
    onNewMatch: () -> Unit,
    onSelectDifficulty: ((BsDifficulty) -> Unit)? = null
) {
    // On portrait phones during battle, automatically switch between Enemy Waters (my turn)
    // and Own Fleet (opponent's turn), while still letting the player peek manually via tabs.
    var showOwnBoardOnPortrait by remember {
        mutableStateOf(state.phase == BsPhase.PLAYING && !state.isPlayerTurn)
    }

    LaunchedEffect(state.phase, state.isPlayerTurn) {
        when (state.phase) {
            BsPhase.PLAYING -> {
                if (!state.isPlayerTurn) {
                    showOwnBoardOnPortrait = true
                } else {
                    if (showOwnBoardOnPortrait && state.playerBoard.shots.isNotEmpty()) {
                        delay(500L)
                    }
                    showOwnBoardOnPortrait = false
                }
            }
            BsPhase.PLAYER_WON -> showOwnBoardOnPortrait = false
            BsPhase.ENEMY_WON -> showOwnBoardOnPortrait = true
            BsPhase.SETUP -> showOwnBoardOnPortrait = false
        }
    }

    val enemyName = opponentLabel ?: if (isPl) "Komputer" else "Computer"
    val statusBanner = if (isPl) state.lastMessagePl else state.lastMessageEn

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
                            text = if (isPl) "Statki" else "Battleship",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        val sub = when {
                            isOnline -> if (isPl) "1 vs 1 Online P2P • 10×10" else "1 vs 1 Online P2P • 10×10"
                            else -> {
                                val diff = bsDifficultyLabel(state.difficulty, isPl)
                                if (isPl) "vs Komputer • $diff" else "vs Computer • $diff"
                            }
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
                    IconButton(onClick = onNewMatch) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = if (isPl) "Nowa gra" else "New game"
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
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            val isWide = maxWidth >= 640.dp || maxWidth > maxHeight * 1.15f

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Status + score banner
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = when (state.phase) {
                        BsPhase.PLAYER_WON -> Color(0xFF10B981).copy(alpha = 0.16f)
                        BsPhase.ENEMY_WON -> HitColor.copy(alpha = 0.16f)
                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                    }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = statusBanner,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        val scoreLine = if (isPl) {
                            "Wynik: Ty ${state.playerWins} : ${state.enemyWins} $enemyName"
                        } else {
                            "Score: You ${state.playerWins} : ${state.enemyWins} $enemyName"
                        }
                        Text(
                            text = scoreLine,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // SETUP PHASE
                if (state.phase == BsPhase.SETUP) {
                    if (!isOnline && onSelectDifficulty != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            for (diff in BsDifficulty.entries) {
                                FilterChip(
                                    selected = state.difficulty == diff,
                                    onClick = { onSelectDifficulty(diff) },
                                    label = { Text(bsDifficultyLabel(diff, isPl), maxLines = 1) }
                                )
                            }
                        }
                    }

                    // Fleet setup controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onRandomizeFleet,
                            enabled = !waitingForOpponentReady,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Casino, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isPl) "Losuj" else "Random", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onToggleOrientation,
                            enabled = !waitingForOpponentReady,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                if (state.placementHorizontal) {
                                    if (isPl) "Poziomo" else "Horiz."
                                } else {
                                    if (isPl) "Pionowo" else "Vert."
                                },
                                maxLines = 1
                            )
                        }
                        OutlinedButton(
                            onClick = onClearFleet,
                            enabled = !waitingForOpponentReady && state.playerBoard.ships.isNotEmpty()
                        ) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = if (isPl) "Wyczyść" else "Clear", modifier = Modifier.size(18.dp))
                        }
                    }

                    // Setup board (own fleet)
                    BattleshipGridCard(
                        title = if (isPl) {
                            "Twoja flota (${state.playerBoard.ships.size}/${CLASSIC_FLEET_SIZES.size})"
                        } else {
                            "Your fleet (${state.playerBoard.ships.size}/${CLASSIC_FLEET_SIZES.size})"
                        },
                        board = state.playerBoard,
                        revealShips = true,
                        interactive = !waitingForOpponentReady && !state.isFleetReady,
                        cellTagPrefix = "setup",
                        onCellClick = onPlaceShipCell,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 380.dp)
                    )

                    Button(
                        onClick = onStartOrReady,
                        enabled = state.isFleetReady && !waitingForOpponentReady,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 380.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            when {
                                waitingForOpponentReady -> if (isPl) "Czekam na gotowość rywala..." else "Waiting for opponent..."
                                isOnline -> if (isPl) "Gotowy do bitwy!" else "Ready for battle!"
                                else -> if (isPl) "Start bitwy!" else "Start battle!"
                            }
                        )
                    }
                } else {
                    // BATTLE / GAME OVER PHASE
                    val myRemaining = state.playerBoard.remainingShipsCount
                    val enemyRemaining = if (isOnline) {
                        (CLASSIC_FLEET_SIZES.size - state.enemyBoard.ships.count { it.isSunk }).coerceAtLeast(0)
                    } else {
                        state.enemyBoard.remainingShipsCount
                    }

                    if (isWide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            BattleshipGridCard(
                                title = if (isPl) "Wody wroga ($enemyRemaining statków)" else "Enemy waters ($enemyRemaining left)",
                                board = state.enemyBoard,
                                revealShips = state.isGameOver && !isOnline,
                                interactive = state.phase == BsPhase.PLAYING && state.isPlayerTurn,
                                highlighted = state.phase == BsPhase.PLAYING && state.isPlayerTurn,
                                cellTagPrefix = "enemy",
                                onCellClick = onFireAtEnemy,
                                modifier = Modifier.weight(1f)
                            )
                            BattleshipGridCard(
                                title = if (isPl) "Twoja flota ($myRemaining statków)" else "Your fleet ($myRemaining left)",
                                board = state.playerBoard,
                                revealShips = true,
                                interactive = false,
                                highlighted = state.phase == BsPhase.PLAYING && !state.isPlayerTurn,
                                cellTagPrefix = "own",
                                onCellClick = {},
                                modifier = Modifier.weight(1f)
                            )
                        }
                    } else {
                        // Portrait: toggle tabs so each 10x10 board is full width & easy to tap!
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = !showOwnBoardOnPortrait,
                                onClick = { showOwnBoardOnPortrait = false },
                                label = {
                                    Text(
                                        if (isPl) "Radar wroga ($enemyRemaining)" else "Enemy radar ($enemyRemaining)",
                                        maxLines = 1
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = showOwnBoardOnPortrait,
                                onClick = { showOwnBoardOnPortrait = true },
                                label = {
                                    Text(
                                        if (isPl) "Twoja flota ($myRemaining)" else "Your fleet ($myRemaining)",
                                        maxLines = 1
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        AnimatedContent(
                            targetState = showOwnBoardOnPortrait,
                            transitionSpec = {
                                fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(180))
                            },
                            label = "battleship_board_switch"
                        ) { showOwn ->
                            if (!showOwn) {
                                BattleshipGridCard(
                                    title = if (isPl) "Strzelaj w planszę wroga" else "Fire at enemy waters",
                                    board = state.enemyBoard,
                                    revealShips = state.isGameOver && !isOnline,
                                    interactive = state.phase == BsPhase.PLAYING && state.isPlayerTurn,
                                    highlighted = state.phase == BsPhase.PLAYING && state.isPlayerTurn,
                                    cellTagPrefix = "enemy",
                                    onCellClick = onFireAtEnemy,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .widthIn(max = 390.dp)
                                )
                            } else {
                                BattleshipGridCard(
                                    title = if (state.phase == BsPhase.PLAYING && !state.isPlayerTurn) {
                                        if (isPl) "Twoja flota • Ruch: $enemyName" else "Your fleet • $enemyName's turn"
                                    } else {
                                        if (isPl) "Twoja flota" else "Your fleet"
                                    },
                                    board = state.playerBoard,
                                    revealShips = true,
                                    interactive = false,
                                    highlighted = state.phase == BsPhase.PLAYING && !state.isPlayerTurn,
                                    cellTagPrefix = "own",
                                    onCellClick = {},
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .widthIn(max = 390.dp)
                                )
                            }
                        }
                    }

                    if (state.isGameOver) {
                        Button(
                            onClick = onNewMatch,
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 380.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isPl) "Zagraj ponownie" else "Play again")
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun BattleshipGridCard(
    title: String,
    board: BsBoard,
    revealShips: Boolean,
    interactive: Boolean,
    cellTagPrefix: String,
    onCellClick: (BsPos) -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (highlighted) 2.dp else 1.2.dp,
            color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            // Column headers A..J
            Row(modifier = Modifier.fillMaxWidth()) {
                Spacer(Modifier.width(18.dp))
                for (c in 0 until BS_SIZE) {
                    Text(
                        text = ('A' + c).toString(),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 10x10 Grid with row numbers 1..10
            Row(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .width(18.dp)
                        .aspectRatio(1f / BS_SIZE.toFloat()),
                    verticalArrangement = Arrangement.SpaceEvenly,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    for (r in 0 until BS_SIZE) {
                        Text(
                            text = (r + 1).toString(),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(OceanCellBg)
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        for (r in 0 until BS_SIZE) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            ) {
                                for (c in 0 until BS_SIZE) {
                                    val pos = BsPos(r, c)
                                    val cellState = if (revealShips) {
                                        board.cellStateForOwner(pos)
                                    } else {
                                        board.cellStateForAttacker(pos)
                                    }
                                    val canTap = interactive && pos !in board.shots
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .semantics { contentDescription = "${cellTagPrefix}_${r}_${c}" }
                                            .clickable(enabled = canTap) { onCellClick(pos) }
                                    ) {
                                        Canvas(modifier = Modifier.fillMaxSize()) {
                                            // Grid border
                                            drawRect(
                                                color = OceanGridLine,
                                                size = size,
                                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1f)
                                            )
                                            when (cellState) {
                                                BsCellState.EMPTY -> Unit
                                                BsCellState.SHIP -> {
                                                    val pad = size.minDimension * 0.12f
                                                    drawRoundRect(
                                                        color = ShipHullColor,
                                                        topLeft = Offset(pad, pad),
                                                        size = Size(size.width - pad * 2, size.height - pad * 2),
                                                        cornerRadius = CornerRadius(6f, 6f)
                                                    )
                                                }
                                                BsCellState.MISS -> {
                                                    drawCircle(
                                                        color = MissDotColor.copy(alpha = 0.55f),
                                                        radius = size.minDimension * 0.16f,
                                                        center = Offset(size.width * 0.5f, size.height * 0.5f)
                                                    )
                                                }
                                                BsCellState.HIT -> {
                                                    val pad = size.minDimension * 0.18f
                                                    drawRect(color = HitColor.copy(alpha = 0.22f))
                                                    drawLine(
                                                        color = HitColor,
                                                        start = Offset(pad, pad),
                                                        end = Offset(size.width - pad, size.height - pad),
                                                        strokeWidth = (size.minDimension * 0.13f).coerceAtLeast(3f),
                                                        cap = StrokeCap.Round
                                                    )
                                                    drawLine(
                                                        color = HitColor,
                                                        start = Offset(size.width - pad, pad),
                                                        end = Offset(pad, size.height - pad),
                                                        strokeWidth = (size.minDimension * 0.13f).coerceAtLeast(3f),
                                                        cap = StrokeCap.Round
                                                    )
                                                }
                                                BsCellState.SUNK -> {
                                                    val pad = size.minDimension * 0.10f
                                                    drawRoundRect(
                                                        color = SunkColor,
                                                        topLeft = Offset(pad, pad),
                                                        size = Size(size.width - pad * 2, size.height - pad * 2),
                                                        cornerRadius = CornerRadius(6f, 6f)
                                                    )
                                                    val xPad = size.minDimension * 0.24f
                                                    drawLine(
                                                        color = Color.White,
                                                        start = Offset(xPad, xPad),
                                                        end = Offset(size.width - xPad, size.height - xPad),
                                                        strokeWidth = (size.minDimension * 0.12f).coerceAtLeast(2.5f),
                                                        cap = StrokeCap.Round
                                                    )
                                                    drawLine(
                                                        color = Color.White,
                                                        start = Offset(size.width - xPad, xPad),
                                                        end = Offset(xPad, size.height - xPad),
                                                        strokeWidth = (size.minDimension * 0.12f).coerceAtLeast(2.5f),
                                                        cap = StrokeCap.Round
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
            }
        }
    }
}

private fun bsDifficultyLabel(difficulty: BsDifficulty, isPl: Boolean): String = when (difficulty) {
    BsDifficulty.EASY -> if (isPl) "Łatwy" else "Easy"
    BsDifficulty.MEDIUM -> if (isPl) "Średni" else "Medium"
    BsDifficulty.HARD -> if (isPl) "Trudny" else "Hard"
    BsDifficulty.EXPERT -> if (isPl) "Ekspert" else "Expert"
}
