package com.jumponly.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jumponly.app.ui.theme.LocalJumpPalette
import com.jumponly.core.HeroCharacter
import com.jumponly.core.JumpStats
import com.jumponly.core.Language
import com.jumponly.core.LevelDef
import com.jumponly.core.LevelTheme
import com.jumponly.core.Levels
import com.playwithmy.app.R

@Composable
fun HomeScreen(
    strings: JumpStrings,
    language: Language,
    selectedHero: HeroCharacter,
    stats: JumpStats,
    onSelectHero: (HeroCharacter) -> Unit,
    onStartLevel: (Int) -> Unit,
    onOpenStats: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val palette = LocalJumpPalette.current
    val scroll = rememberScrollState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(onClick = onOpenStats) {
                    Icon(
                        imageVector = Icons.Filled.BarChart,
                        contentDescription = strings.stats,
                        tint = palette.textPrimary
                    )
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = strings.settings,
                        tint = palette.textPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Image(
                painter = painterResource(id = R.drawable.ic_game_jump),
                contentDescription = strings.title,
                modifier = Modifier
                    .size(92.dp)
                    .clip(RoundedCornerShape(22.dp))
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = strings.title,
                fontSize = 32.sp,
                fontWeight = FontWeight.ExtraBold,
                color = palette.textPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = strings.subtitle,
                fontSize = 14.sp,
                color = palette.textSecondary
            )

            Spacer(modifier = Modifier.height(22.dp))

            // Hero picker
            Text(
                text = strings.chooseHero,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HeroCard(
                    name = "Milo",
                    badgeLetter = "M",
                    capColor = Color(0xFFEF4444),
                    selected = selectedHero == HeroCharacter.MILO,
                    onClick = { onSelectHero(HeroCharacter.MILO) },
                    modifier = Modifier.weight(1f)
                )
                HeroCard(
                    name = "Lumi",
                    badgeLetter = "L",
                    capColor = Color(0xFF16A34A),
                    selected = selectedHero == HeroCharacter.LUMI,
                    onClick = { onSelectHero(HeroCharacter.LUMI) },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // 6-level grid (3 rows of 2)
            Text(
                text = strings.chooseLevel,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))

            for (rowLevels in Levels.ALL.chunked(2)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    for (lvl in rowLevels) {
                        val unlocked = lvl.index <= stats.unlockedLevel
                        val bestSec = stats.bestTimesSec[lvl.index]
                        LevelCard(
                            level = lvl,
                            language = language,
                            unlocked = unlocked,
                            bestTimeSec = bestSec,
                            lockedLabel = strings.locked,
                            onClick = { if (unlocked) onStartLevel(lvl.index) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (rowLevels.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun HeroCard(
    name: String,
    badgeLetter: String,
    capColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalJumpPalette.current
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) capColor.copy(alpha = 0.14f) else palette.surface,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) capColor else palette.cardBorder)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(capColor),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = badgeLetter,
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 19.sp
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = name,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary
            )
            Spacer(modifier = Modifier.weight(1f))
            if (selected) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = capColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun LevelCard(
    level: LevelDef,
    language: Language,
    unlocked: Boolean,
    bestTimeSec: Int?,
    lockedLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalJumpPalette.current
    val accentColor = when (level.theme) {
        LevelTheme.MEADOW -> Color(0xFF22C55E)
        LevelTheme.CAVE -> Color(0xFF6366F1)
        LevelTheme.SKY -> Color(0xFF0EA5E9)
        LevelTheme.VALLEY -> Color(0xFFF59E0B)
        LevelTheme.DEPTHS -> Color(0xFFEA580C)
        LevelTheme.CASTLE -> Color(0xFFDC2626)
        LevelTheme.FOREST -> Color(0xFF10B981)
        LevelTheme.ICE -> Color(0xFF38BDF8)
        LevelTheme.DESERT -> Color(0xFFD97706)
        LevelTheme.VOLCANO -> Color(0xFF9333EA)
    }
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = unlocked, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (unlocked) palette.surface else palette.surfaceAlt.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, if (unlocked) accentColor.copy(alpha = 0.55f) else palette.cardBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (unlocked) accentColor else palette.textSecondary.copy(alpha = 0.4f)
                ) {
                    Text(
                        text = level.code,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                if (unlocked) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = lockedLabel,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (language == Language.PL) level.namePl else level.nameEn,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = if (unlocked) palette.textPrimary else palette.textSecondary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = when {
                    !unlocked -> lockedLabel
                    bestTimeSec != null -> "★ ${bestTimeSec}s"
                    else -> "${level.timeLimitSec}s"
                },
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = if (bestTimeSec != null) Color(0xFFD97706) else palette.textSecondary
            )
        }
    }
}
