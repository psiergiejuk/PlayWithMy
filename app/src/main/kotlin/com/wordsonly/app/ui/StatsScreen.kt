package com.wordsonly.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.wordsonly.app.data.DifficultyStats
import com.wordsonly.core.Difficulty

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    stats: Map<Difficulty, DifficultyStats>,
    strings: AppStrings,
    onBack: () -> Unit,
    onResetStats: () -> Unit
) {
    val difficulties = Difficulty.entries
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val currentDiff = difficulties[selectedTab]
    val currentStats = stats[currentDiff] ?: DifficultyStats()

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.back)
                    }
                },
                title = { Text(strings.statsTitle, fontWeight = FontWeight.SemiBold) }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                difficulties.forEachIndexed { index, diff ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text(strings.difficultyName(diff), maxLines = 1) }
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        StatRow(strings.gamesStarted, currentStats.gamesStarted.toString())
                        HorizontalDivider()
                        StatRow(strings.gamesWon, currentStats.gamesWon.toString())
                        HorizontalDivider()
                        StatRow(strings.winRate, "${currentStats.winRatePercent}%")
                        HorizontalDivider()
                        StatRow(
                            strings.bestTime,
                            currentStats.bestTimeSeconds?.let(::formatTime) ?: "—"
                        )
                        HorizontalDivider()
                        StatRow(
                            strings.avgTime,
                            currentStats.averageTimeSeconds?.let(::formatTime) ?: "—"
                        )
                        HorizontalDivider()
                        StatRow(strings.totalWordsFound, currentStats.totalWordsFound.toString())
                        HorizontalDivider()
                        StatRow(strings.currentStreak, currentStats.currentStreak.toString())
                        HorizontalDivider()
                        StatRow(strings.bestStreak, currentStats.bestStreak.toString())
                    }
                }

                Spacer(Modifier.height(8.dp))

                OutlinedButton(
                    onClick = onResetStats,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(strings.resetStats)
                }
            }
        }
    }
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
    }
}
