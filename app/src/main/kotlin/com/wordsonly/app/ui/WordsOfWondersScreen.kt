package com.wordsonly.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wordsonly.core.Difficulty
import com.wordsonly.core.WowState
import com.wordsonly.core.WowSubmitOutcome
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WordsOfWondersScreen(
    isPl: Boolean,
    state: WowState,
    remotePreviewWord: String = "",
    onBack: () -> Unit,
    onSubmitWord: (String) -> WowSubmitOutcome,
    onLivePreviewChanged: ((String) -> Unit)? = null,
    onSelectDifficulty: ((Difficulty) -> Unit)? = null,
    onShuffle: () -> Unit,
    onHint: () -> Unit,
    onNextPuzzle: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var activeWord by remember(state.level) { mutableStateOf("") }
    var feedbackBanner by remember(state.level) { mutableStateOf<String?>(null) }
    var feedbackIsError by remember(state.level) { mutableStateOf(false) }

    val cellCharMap = remember(state.level) {
        buildMap<Pair<Int, Int>, Char> {
            for (p in state.level.placements) {
                p.cells().forEachIndexed { idx, cell ->
                    put(cell, p.word[idx])
                }
            }
        }
    }

    val foundCells = remember(state.level, state.foundWords) {
        buildSet<Pair<Int, Int>> {
            for (p in state.level.placements) {
                if (p.word in state.foundWords) {
                    addAll(p.cells())
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
                title = {
                    Column {
                        Text(
                            text = if (isPl) "Słowa ze Słów" else "Words of Wonders",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${state.foundWords.size}/${state.level.targetWords.size}" +
                                if (state.bonusWords.isNotEmpty()) "  •  +${state.bonusWords.size} bonus" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onNextPuzzle) {
                        Icon(Icons.Default.Refresh, contentDescription = if (isPl) "Nowa plansza" else "New puzzle")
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
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (onSelectDifficulty != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                ) {
                    for (diff in Difficulty.entries) {
                        val label = when (diff) {
                            Difficulty.EASY -> if (isPl) "Łatwy" else "Easy"
                            Difficulty.MEDIUM -> if (isPl) "Średni" else "Medium"
                            Difficulty.HARD -> if (isPl) "Trudny" else "Hard"
                            Difficulty.EXPERT -> if (isPl) "Ekspert" else "Expert"
                        }
                        FilterChip(
                            selected = state.level.difficulty == diff,
                            onClick = { onSelectDifficulty(diff) },
                            label = { Text(label, maxLines = 1) }
                        )
                    }
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val isWide = maxWidth >= 600.dp || maxWidth > maxHeight * 1.15f

                val crosswordBoardSlot: @Composable (Modifier) -> Unit = { boardModifier ->
                    BoxWithConstraints(
                        modifier = boardModifier.padding(4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val rows = state.level.gridRows.coerceAtLeast(1)
                        val cols = state.level.gridCols.coerceAtLeast(1)
                        val gap = 4.dp
                        val maxCellW = (maxWidth - gap * (cols - 1)) / cols
                        val maxCellH = (maxHeight - gap * (rows - 1)) / rows
                        val cellSize = minOf(maxCellW, maxCellH).coerceIn(22.dp, 46.dp)
                        val fontSp = (cellSize.value * 0.48f).coerceIn(12f, 22f).sp

                        Column(
                            verticalArrangement = Arrangement.spacedBy(gap),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            for (r in 0 until rows) {
                                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                                    for (c in 0 until cols) {
                                        val ch = cellCharMap[r to c]
                                        if (ch == null) {
                                            Spacer(Modifier.size(cellSize))
                                        } else {
                                            val isFound = (r to c) in foundCells
                                            val isRevealed = (r to c) in state.revealedCells
                                            val showChar = isFound || isRevealed
                                            Surface(
                                                modifier = Modifier.size(cellSize),
                                                shape = RoundedCornerShape(8.dp),
                                                color = when {
                                                    isFound -> MaterialTheme.colorScheme.primaryContainer
                                                    isRevealed -> MaterialTheme.colorScheme.secondaryContainer
                                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                                },
                                                border = BorderStroke(
                                                    1.5.dp,
                                                    if (isFound) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                                )
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    if (showChar) {
                                                        Text(
                                                            text = ch.toString(),
                                                            fontSize = fontSp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (isFound) {
                                                                MaterialTheme.colorScheme.onPrimaryContainer
                                                            } else {
                                                                MaterialTheme.colorScheme.onSecondaryContainer
                                                            }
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

                val wheelSection: @Composable (Modifier) -> Unit = { wheelModifier ->
                    Column(
                        modifier = wheelModifier,
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(36.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                activeWord.isNotEmpty() -> {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.primary
                                    ) {
                                        Text(
                                            text = activeWord,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 2.sp,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                                remotePreviewWord.isNotEmpty() -> {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = Color(0xFF10B981)
                                    ) {
                                        Text(
                                            text = remotePreviewWord,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 2.sp,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                                feedbackBanner != null -> {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (feedbackIsError) {
                                            MaterialTheme.colorScheme.errorContainer
                                        } else {
                                            MaterialTheme.colorScheme.secondaryContainer
                                        }
                                    ) {
                                        Text(
                                            text = feedbackBanner!!,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (feedbackIsError) {
                                                MaterialTheme.colorScheme.onErrorContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            },
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        LetterWheel(
                            letters = state.wheelOrder,
                            modifier = Modifier.size(if (isWide) 236.dp else 224.dp),
                            onPreviewChanged = { preview ->
                                activeWord = preview
                                if (preview.isNotEmpty()) {
                                    feedbackBanner = null
                                    feedbackIsError = false
                                }
                                onLivePreviewChanged?.invoke(preview)
                            },
                            onWordSubmitted = { submitted ->
                                activeWord = ""
                                onLivePreviewChanged?.invoke("")
                                val outcome = onSubmitWord(submitted)
                                when (outcome) {
                                    WowSubmitOutcome.FOUND -> {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        feedbackIsError = false
                                        feedbackBanner = if (isPl) "Brawo! +$submitted" else "Nice! +$submitted"
                                    }
                                    WowSubmitOutcome.BONUS_FOUND -> {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        feedbackIsError = false
                                        feedbackBanner = if (isPl) "Słowo bonusowe: $submitted" else "Bonus word: $submitted"
                                    }
                                    WowSubmitOutcome.ALREADY_FOUND -> {
                                        feedbackIsError = false
                                        feedbackBanner = if (isPl) "Już odkryte: $submitted" else "Already found: $submitted"
                                    }
                                    WowSubmitOutcome.INVALID -> {
                                        feedbackIsError = true
                                        feedbackBanner = if (isPl) "Brak hasła: $submitted" else "Not a word: $submitted"
                                    }
                                }
                            }
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(onClick = onShuffle, shape = RoundedCornerShape(12.dp)) {
                                Icon(Icons.Default.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isPl) "Tasuj" else "Shuffle")
                            }
                            FilledTonalButton(
                                onClick = onHint,
                                enabled = !state.isCompleted,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.Lightbulb, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isPl) "Podpowiedź (${state.hintsUsed})" else "Hint (${state.hintsUsed})")
                            }
                        }
                    }
                }

                if (isWide) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        crosswordBoardSlot(
                            Modifier
                                .weight(1.1f)
                                .fillMaxHeight()
                        )
                        wheelSection(
                            Modifier
                                .weight(0.9f)
                                .fillMaxHeight()
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        crosswordBoardSlot(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        )
                        Spacer(Modifier.height(6.dp))
                        wheelSection(Modifier.fillMaxWidth())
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
                    text = if (isPl) "Wszystkie hasła odkryte!" else "All words discovered!",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = if (isPl) {
                        "Odkryto ${state.level.targetWords.size} haseł (podpowiedzi: ${state.hintsUsed})."
                    } else {
                        "Found all ${state.level.targetWords.size} words (hints used: ${state.hintsUsed})."
                    }
                )
            },
            confirmButton = {
                Button(onClick = onNextPuzzle) {
                    Text(if (isPl) "Następna plansza" else "Next puzzle")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = onBack) {
                    Text(if (isPl) "Wróć" else "Back")
                }
            }
        )
    }
}

@Composable
private fun LetterWheel(
    letters: List<Char>,
    modifier: Modifier = Modifier,
    onPreviewChanged: (String) -> Unit,
    onWordSubmitted: (String) -> Unit
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val wheelBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
    val nodeRadiusDp = 24.dp

    val latestOnPreview by rememberUpdatedState(onPreviewChanged)
    val latestOnSubmit by rememberUpdatedState(onWordSubmitted)

    var selectedIndices by remember(letters) { mutableStateOf<List<Int>>(emptyList()) }
    var pointerPos by remember(letters) { mutableStateOf<Offset?>(null) }

    BoxWithConstraints(modifier = modifier) {
        val sizePx = with(density) { minOf(maxWidth, maxHeight).toPx() }
        val center = Offset(sizePx / 2f, sizePx / 2f)
        val nodeRadiusPx = with(density) { nodeRadiusDp.toPx() }
        val orbitRadius = (sizePx / 2f) - nodeRadiusPx - with(density) { 8.dp.toPx() }

        val nodeCenters = remember(letters, sizePx) {
            val count = letters.size.coerceAtLeast(1)
            List(count) { idx ->
                val angle = -PI / 2.0 + (2.0 * PI * idx / count)
                Offset(
                    x = center.x + (orbitRadius * cos(angle)).toFloat(),
                    y = center.y + (orbitRadius * sin(angle)).toFloat()
                )
            }
        }

        fun hitTestNode(pos: Offset): Int? {
            val hitRadius = nodeRadiusPx * 1.25f
            nodeCenters.forEachIndexed { idx, c ->
                if (hypot(pos.x - c.x, pos.y - c.y) <= hitRadius) return idx
            }
            return null
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(wheelBg)
                .pointerInput(letters, nodeCenters) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val activePath = mutableListOf<Int>()
                        val firstHit = hitTestNode(down.position)
                        if (firstHit != null) {
                            activePath.add(firstHit)
                            selectedIndices = activePath.toList()
                            pointerPos = down.position
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            latestOnPreview(letters[firstHit].toString())
                        } else {
                            selectedIndices = emptyList()
                            pointerPos = null
                        }

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            change.consume()
                            pointerPos = change.position

                            val hit = hitTestNode(change.position)
                            if (hit != null) {
                                when {
                                    activePath.isEmpty() -> {
                                        activePath.add(hit)
                                        selectedIndices = activePath.toList()
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        latestOnPreview(letters[hit].toString())
                                    }
                                    hit !in activePath -> {
                                        activePath.add(hit)
                                        selectedIndices = activePath.toList()
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        latestOnPreview(activePath.map { letters[it] }.joinToString(""))
                                    }
                                    activePath.size >= 2 && hit == activePath[activePath.lastIndex - 1] -> {
                                        activePath.removeAt(activePath.lastIndex)
                                        selectedIndices = activePath.toList()
                                        latestOnPreview(activePath.map { letters[it] }.joinToString(""))
                                    }
                                }
                            }
                        }

                        val finalWord = activePath.map { letters[it] }.joinToString("")
                        selectedIndices = emptyList()
                        pointerPos = null
                        if (finalWord.length >= 2) {
                            latestOnSubmit(finalWord)
                        } else {
                            latestOnPreview("")
                        }
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (selectedIndices.isNotEmpty()) {
                    val strokeW = with(density) { 8.dp.toPx() }
                    for (i in 0 until selectedIndices.lastIndex) {
                        drawLine(
                            color = primaryColor.copy(alpha = 0.72f),
                            start = nodeCenters[selectedIndices[i]],
                            end = nodeCenters[selectedIndices[i + 1]],
                            strokeWidth = strokeW,
                            cap = StrokeCap.Round
                        )
                    }
                    pointerPos?.let { p ->
                        drawLine(
                            color = primaryColor.copy(alpha = 0.45f),
                            start = nodeCenters[selectedIndices.last()],
                            end = p,
                            strokeWidth = strokeW * 0.85f,
                            cap = StrokeCap.Round
                        )
                    }
                }
            }

            letters.forEachIndexed { idx, ch ->
                val isSelected = idx in selectedIndices
                val c = nodeCenters[idx]
                Surface(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (c.x - nodeRadiusPx).roundToInt(),
                                y = (c.y - nodeRadiusPx).roundToInt()
                            )
                        }
                        .size(nodeRadiusDp * 2),
                    shape = CircleShape,
                    color = if (isSelected) primaryColor else MaterialTheme.colorScheme.surface,
                    shadowElevation = if (isSelected) 6.dp else 2.dp,
                    border = BorderStroke(
                        1.5.dp,
                        if (isSelected) primaryColor else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = ch.toString(),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}
