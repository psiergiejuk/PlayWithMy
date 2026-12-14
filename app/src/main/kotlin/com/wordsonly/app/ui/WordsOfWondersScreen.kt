package com.wordsonly.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    onShuffle: () -> Unit,
    onHint: () -> Unit,
    onNextPuzzle: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var activeWord by remember(state.level) { mutableStateOf("") }
    var feedbackBanner by remember(state.level) { mutableStateOf<String?>(null) }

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
                                if (state.bonusWords.isNotEmpty()) {
                                    "  •  +${state.bonusWords.size} bonus"
                                } else {
                                    ""
                                },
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
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            val isWide = maxWidth >= 600.dp || maxWidth > maxHeight * 1.15f

            val wordsBoardSlot: @Composable (Modifier) -> Unit = { boardModifier ->
                Column(
                    modifier = boardModifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    for (word in state.level.targetWords) {
                        val isFound = word in state.foundWords
                        val revealed = state.revealedCells[word].orEmpty()
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            word.forEachIndexed { idx, ch ->
                                val showChar = isFound || idx in revealed
                                Surface(
                                    modifier = Modifier.size(38.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    color = when {
                                        isFound -> MaterialTheme.colorScheme.primaryContainer
                                        showChar -> MaterialTheme.colorScheme.secondaryContainer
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
                                                style = MaterialTheme.typography.titleMedium,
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

            val wheelSection: @Composable (Modifier) -> Unit = { wheelModifier ->
                Column(
                    modifier = wheelModifier,
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)
                ) {
                    // Live preview pill (local or partner)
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
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = feedbackBanner!!,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }

                    LetterWheel(
                        letters = state.wheelOrder,
                        modifier = Modifier.size(if (isWide) 248.dp else 236.dp),
                        onPreviewChanged = { preview ->
                            activeWord = preview
                            if (preview.isNotEmpty()) feedbackBanner = null
                            onLivePreviewChanged?.invoke(preview)
                        },
                        onWordSubmitted = { submitted ->
                            activeWord = ""
                            onLivePreviewChanged?.invoke("")
                            val outcome = onSubmitWord(submitted)
                            when (outcome) {
                                WowSubmitOutcome.FOUND -> {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    feedbackBanner = if (isPl) "Brawo! +$submitted" else "Nice! +$submitted"
                                }
                                WowSubmitOutcome.BONUS_FOUND -> {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    feedbackBanner = if (isPl) "Słowo bonusowe: $submitted" else "Bonus word: $submitted"
                                }
                                WowSubmitOutcome.ALREADY_FOUND -> {
                                    feedbackBanner = if (isPl) "Już odkryte!" else "Already found!"
                                }
                                WowSubmitOutcome.INVALID -> Unit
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
                    horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    wordsBoardSlot(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    wheelSection(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    wordsBoardSlot(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    wheelSection(Modifier.fillMaxWidth())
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
    val nodeRadiusDp = 26.dp

    var selectedIndices by remember(letters) { mutableStateOf<List<Int>>(emptyList()) }
    var pointerPos by remember(letters) { mutableStateOf<Offset?>(null) }

    BoxWithConstraints(modifier = modifier) {
        val sizePx = with(density) { minOf(maxWidth, maxHeight).toPx() }
        val center = Offset(sizePx / 2f, sizePx / 2f)
        val nodeRadiusPx = with(density) { nodeRadiusDp.toPx() }
        val orbitRadius = (sizePx / 2f) - nodeRadiusPx - with(density) { 10.dp.toPx() }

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
            val hitRadius = nodeRadiusPx * 1.18f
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
                        val firstHit = hitTestNode(down.position)
                        if (firstHit != null) {
                            selectedIndices = listOf(firstHit)
                            pointerPos = down.position
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onPreviewChanged(letters[firstHit].toString())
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
                                val current = selectedIndices
                                when {
                                    current.isEmpty() -> {
                                        selectedIndices = listOf(hit)
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onPreviewChanged(letters[hit].toString())
                                    }
                                    hit !in current -> {
                                        val next = current + hit
                                        selectedIndices = next
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onPreviewChanged(next.map { letters[it] }.joinToString(""))
                                    }
                                    current.size >= 2 && hit == current[current.lastIndex - 1] -> {
                                        // Backtrack one letter
                                        val next = current.dropLast(1)
                                        selectedIndices = next
                                        onPreviewChanged(next.map { letters[it] }.joinToString(""))
                                    }
                                }
                            }
                        }

                        val finalWord = selectedIndices.map { letters[it] }.joinToString("")
                        selectedIndices = emptyList()
                        pointerPos = null
                        if (finalWord.length >= 2) {
                            onWordSubmitted(finalWord)
                        } else {
                            onPreviewChanged("")
                        }
                    }
                }
        ) {
            // Connecting swipe line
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

            // Letter nodes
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
