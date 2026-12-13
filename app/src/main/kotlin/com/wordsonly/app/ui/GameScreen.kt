package com.wordsonly.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wordsonly.app.ui.theme.LocalWordsPalette
import com.wordsonly.core.GameSettings
import com.wordsonly.core.GameState
import com.wordsonly.core.GridPos
import com.wordsonly.core.SelectionOutcome
import com.wordsonly.core.SelectionResult
import com.wordsonly.core.WordSearchValidator
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

fun formatTime(seconds: Long): String {
    val mins = seconds / 60
    val secs = seconds % 60
    return "%02d:%02d".format(mins, secs)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GameScreen(
    state: GameState,
    settings: GameSettings,
    strings: AppStrings,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onTogglePause: () -> Unit,
    onRequestHint: () -> Unit,
    onRestart: () -> Unit,
    onNextPuzzle: () -> Unit,
    onSubmitSelection: (GridPos, GridPos) -> SelectionResult
) {
    val view = LocalView.current
    DisposableEffect(settings.keepScreenOn, state.isPaused, state.isCompleted) {
        view.keepScreenOn = settings.keepScreenOn && !state.isPaused && !state.isCompleted
        onDispose { view.keepScreenOn = false }
    }

    val haptic = LocalHapticFeedback.current
    var activeSelectionWord by remember(state.board) { mutableStateOf("") }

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
                            text = "${strings.categoryName(state.board.category)} • ${strings.difficultyName(state.board.difficulty)}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                        val meta = buildString {
                            append("${state.foundCount}/${state.totalWords}")
                            if (settings.showTimer) {
                                append("  •  ")
                                append(formatTime(state.elapsedSeconds))
                            }
                        }
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onTogglePause, enabled = !state.isCompleted) {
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Hint banner or live dragged word preview
            val hint = state.activeHint
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp),
                contentAlignment = Alignment.Center
            ) {
                when {
                    activeSelectionWord.isNotEmpty() -> {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = activeSelectionWord,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 2.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp)
                            )
                        }
                    }
                    hint != null -> {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = strings.hintMessage(hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Word search board (hidden while paused)
            if (state.isPaused) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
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
                WordSearchGrid(
                    state = state,
                    colorfulHighlights = settings.colorfulHighlights,
                    onActiveWordChanged = { activeSelectionWord = it },
                    onSelectionFinished = { start, end ->
                        activeSelectionWord = ""
                        val result = onSubmitSelection(start, end)
                        if (settings.hapticFeedback && result.outcome == SelectionOutcome.FOUND) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    }
                )
            }

            // Action toolbar: Hint & Restart
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = onRequestHint,
                    enabled = !state.isPaused && !state.isCompleted,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Lightbulb, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("${strings.hint} (${state.hintsUsed})")
                }
                OutlinedButton(
                    onClick = onRestart,
                    enabled = !state.isPaused,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.restart)
                }
            }

            // Target word list
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (word in state.board.words) {
                        val found = word in state.foundWords
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (found) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            border = BorderStroke(
                                1.dp,
                                if (found) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                }
                            )
                        ) {
                            Text(
                                text = word,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (found) FontWeight.Normal else FontWeight.SemiBold,
                                textDecoration = if (found) TextDecoration.LineThrough else TextDecoration.None,
                                color = if (found) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (state.isCompleted) {
        AlertDialog(
            onDismissRequest = {},
            title = {
                Text(
                    text = strings.victoryTitle,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(strings.victoryBody)
                    Spacer(Modifier.height(4.dp))
                    Text("${strings.timeLabel}: ${formatTime(state.elapsedSeconds)}")
                    Text("${strings.wordsFoundLabel}: ${state.totalWords}")
                    Text("${strings.hintsUsedLabel}: ${state.hintsUsed}")
                }
            },
            confirmButton = {
                Button(onClick = onNextPuzzle) {
                    Text(strings.playAgain)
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
private fun WordSearchGrid(
    state: GameState,
    colorfulHighlights: Boolean,
    onActiveWordChanged: (String) -> Unit,
    onSelectionFinished: (GridPos, GridPos) -> Unit
) {
    val palette = LocalWordsPalette.current
    val board = state.board
    val size = board.size

    var dragStart by remember(board) { mutableStateOf<GridPos?>(null) }
    var dragEnd by remember(board) { mutableStateOf<GridPos?>(null) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f),
        shape = RoundedCornerShape(16.dp),
        color = palette.boardBackground,
        border = BorderStroke(1.5.dp, palette.boardBorder),
        shadowElevation = 2.dp
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val cellSizePx = constraints.maxWidth.toFloat() / size

            fun offsetToCell(offset: Offset): GridPos {
                val col = (offset.x / cellSizePx).toInt().coerceIn(0, size - 1)
                val row = (offset.y / cellSizePx).toInt().coerceIn(0, size - 1)
                return GridPos(row, col)
            }

            fun snapToStraightLine(start: GridPos, rawOffset: Offset): GridPos {
                val rawCol = (rawOffset.x / cellSizePx).toInt().coerceIn(0, size - 1)
                val rawRow = (rawOffset.y / cellSizePx).toInt().coerceIn(0, size - 1)
                val dRow = rawRow - start.row
                val dCol = rawCol - start.col
                if (dRow == 0 && dCol == 0) return start

                // Quantize angle to nearest 45-degree axis (8 directions)
                val angle = atan2(dRow.toDouble(), dCol.toDouble())
                val snappedAngle = (angle / (PI / 4.0)).roundToInt() * (PI / 4.0)
                val stepRow = sin(snappedAngle).roundToInt()
                val stepCol = cos(snappedAngle).roundToInt()
                val maxSteps = max(abs(dRow), abs(dCol))

                var endRow = start.row
                var endCol = start.col
                for (step in 1..maxSteps) {
                    val nr = start.row + stepRow * step
                    val nc = start.col + stepCol * step
                    if (nr in 0 until size && nc in 0 until size) {
                        endRow = nr
                        endCol = nc
                    } else {
                        break
                    }
                }
                return GridPos(endRow, endCol)
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(board) {
                        detectDragGestures(
                            onDragStart = { startOffset ->
                                val cell = offsetToCell(startOffset)
                                dragStart = cell
                                dragEnd = cell
                                onActiveWordChanged(board.charAt(cell).toString())
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val start = dragStart ?: return@detectDragGestures
                                val snapped = snapToStraightLine(start, change.position)
                                if (snapped != dragEnd) {
                                    dragEnd = snapped
                                    val path = WordSearchValidator.computeLine(start, snapped, size)
                                    val preview = if (path != null) {
                                        WordSearchValidator.extractWord(board, path)
                                    } else {
                                        ""
                                    }
                                    onActiveWordChanged(preview)
                                }
                            },
                            onDragEnd = {
                                val start = dragStart
                                val end = dragEnd
                                dragStart = null
                                dragEnd = null
                                if (start != null && end != null) {
                                    onSelectionFinished(start, end)
                                } else {
                                    onActiveWordChanged("")
                                }
                            },
                            onDragCancel = {
                                dragStart = null
                                dragEnd = null
                                onActiveWordChanged("")
                            }
                        )
                    }
            ) {
                // Background grid lines, found word pills, hint highlight, and active drag pill
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cellW = this.size.width / size
                    val cellH = this.size.height / size
                    val strokeWidth = cellW * 0.72f

                    fun cellCenter(pos: GridPos) = Offset(
                        x = (pos.col + 0.5f) * cellW,
                        y = (pos.row + 0.5f) * cellH
                    )

                    // Subtle grid lines
                    for (i in 1 until size) {
                        val x = i * cellW
                        drawLine(
                            color = palette.gridLine,
                            start = Offset(x, 0f),
                            end = Offset(x, this.size.height),
                            strokeWidth = 1f
                        )
                        val y = i * cellH
                        drawLine(
                            color = palette.gridLine,
                            start = Offset(0f, y),
                            end = Offset(this.size.width, y),
                            strokeWidth = 1f
                        )
                    }

                    // Found words pills
                    state.foundPlacements.forEachIndexed { index, placement ->
                        val color = if (colorfulHighlights) {
                            palette.foundPillColors[index % palette.foundPillColors.size]
                        } else {
                            palette.singleFoundColor
                        }
                        drawLine(
                            color = color,
                            start = cellCenter(placement.start),
                            end = cellCenter(placement.end),
                            strokeWidth = strokeWidth,
                            cap = StrokeCap.Round
                        )
                    }

                    // Active hint highlight
                    val hint = state.activeHint
                    if (hint != null && hint.cells.isNotEmpty()) {
                        if (hint.cells.size == 1) {
                            drawCircle(
                                color = palette.hintHighlightColor,
                                radius = cellW * 0.42f,
                                center = cellCenter(hint.cells.first())
                            )
                        } else {
                            drawLine(
                                color = palette.hintHighlightColor,
                                start = cellCenter(hint.cells.first()),
                                end = cellCenter(hint.cells.last()),
                                strokeWidth = strokeWidth,
                                cap = StrokeCap.Round
                            )
                        }
                    }

                    // Active drag pill
                    val start = dragStart
                    val end = dragEnd
                    if (start != null && end != null) {
                        drawLine(
                            color = palette.activeDragColor,
                            start = cellCenter(start),
                            end = cellCenter(end),
                            strokeWidth = strokeWidth,
                            cap = StrokeCap.Round
                        )
                    }
                }

                // Letters overlay
                val letterFontSize = when {
                    size <= 8 -> 20.sp
                    size <= 10 -> 17.sp
                    size <= 12 -> 15.sp
                    else -> 13.sp
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    for (r in 0 until size) {
                        Row(modifier = Modifier.weight(1f)) {
                            for (c in 0 until size) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = board.grid[r][c].toString(),
                                        fontSize = letterFontSize,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.letterColor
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
