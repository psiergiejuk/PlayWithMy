package com.sudokuonly.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sudokuonly.app.data.DifficultyStats
import com.sudokuonly.app.ui.i18n.LocalAppStrings
import com.sudokuonly.app.viewmodel.formatDuration
import com.sudokuonly.core.model.Difficulty

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    stats: Map<Difficulty, DifficultyStats>,
    onResetStats: () -> Unit,
    onBack: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val difficulties = Difficulty.entries
    var selectedTab by remember { mutableIntStateOf(0) }
    val currentStats = stats[difficulties[selectedTab]] ?: DifficultyStats()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.statistics) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.back)
                    }
                },
                actions = {
                    TextButton(onClick = onResetStats) {
                        Text(strings.resetStats)
                    }
                },
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                difficulties.forEachIndexed { index, difficulty ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text(strings.difficultyName(difficulty), maxLines = 1) },
                    )
                }
            }

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                if (currentStats.gamesStarted == 0) {
                    Spacer(Modifier.height(32.dp))
                    Text(
                        text = strings.noStatsYet,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                } else {
                    StatRowCard(strings.gamesStarted, currentStats.gamesStarted.toString())
                    StatRowCard(strings.gamesWon, currentStats.gamesWon.toString())
                    StatRowCard(strings.winRate, "${currentStats.winRatePercent}%")
                    StatRowCard(
                        strings.bestTime,
                        currentStats.bestTimeSeconds?.let(::formatDuration) ?: "—"
                    )
                    StatRowCard(
                        strings.averageTime,
                        currentStats.averageTimeSeconds?.let(::formatDuration) ?: "—"
                    )
                    StatRowCard(strings.currentStreak, currentStats.currentStreak.toString())
                    StatRowCard(strings.bestStreak, currentStats.bestStreak.toString())
                }
                }
            }
        }
    }
}

@Composable
private fun StatRowCard(label: String, value: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
