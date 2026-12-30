package com.jumponly.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jumponly.core.EnemyEntity
import com.jumponly.core.EnemyKind
import com.jumponly.core.GameMode
import com.jumponly.core.GameStatus
import com.jumponly.core.HeroCharacter
import com.jumponly.core.ItemEntity
import com.jumponly.core.ItemKind
import com.jumponly.core.JumpEngine
import com.jumponly.core.LevelTheme
import com.jumponly.core.Levels
import com.jumponly.core.PlayerEntity
import com.jumponly.core.PlayerInput
import com.jumponly.core.PowerForm
import com.jumponly.core.TileType
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin

@Composable
fun GameScreen(
    engine: JumpEngine,
    strings: JumpStrings,
    localPlayerId: Int = 1,
    isGuestControlled: Boolean = false,
    soundEnabled: Boolean = true,
    onToggleSound: () -> Unit = {},
    onBack: () -> Unit,
    onRestartLevel: () -> Unit = { engine.restartRun() },
    onNextLevel: () -> Unit = { engine.nextLevel() },
    onTogglePause: () -> Unit = { engine.togglePause() },
    onTeleportToPartner: () -> Unit = { engine.teleportToPartner(localPlayerId) },
    onLocalInputChanged: (PlayerInput) -> Unit = {},
    remoteInputProvider: () -> PlayerInput = { PlayerInput.IDLE },
    controlScheme: com.jumponly.core.ControlScheme = com.jumponly.core.ControlScheme.STICK,
    onLevelCleared: (levelIndex: Int, score: Int, coins: Int, timeSec: Int) -> Unit = { _, _, _, _ -> },
    onHostStepFrame: (() -> Unit)? = null
) {
    var leftHeld by remember { mutableStateOf(false) }
    var rightHeld by remember { mutableStateOf(false) }
    var jumpHeld by remember { mutableStateOf(false) }
    var runHeld by remember { mutableStateOf(false) }
    var fireHeld by remember { mutableStateOf(false) }
    // Oś Y wirtualnego drążka (w dół = zeskok z platformy / wejście do rury) i auto-bieg.
    var downHeld by remember { mutableStateOf(false) }
    var stickRun by remember { mutableStateOf(false) }

    var renderTick by remember { mutableIntStateOf(0) }
    var cameraX by remember(engine) { mutableFloatStateOf(0f) }
    var worldTime by remember { mutableFloatStateOf(0f) }
    var lastReportedClearLevel by remember(engine) { mutableIntStateOf(-1) }

    val soundEnabledState by rememberUpdatedState(soundEnabled)
    val onLocalInputState by rememberUpdatedState(onLocalInputChanged)
    val onLevelClearedState by rememberUpdatedState(onLevelCleared)
    val onHostStepState by rememberUpdatedState(onHostStepFrame)
    val remoteInputState by rememberUpdatedState(remoteInputProvider)

    val currentInput = PlayerInput(
        left = leftHeld,
        right = rightHeld,
        jumpHeld = jumpHeld,
        runHeld = runHeld || stickRun,
        firePressed = fireHeld,
        down = downHeld
    )
    val currentInputState by rememberUpdatedState(currentInput)

    // Wejście wysyłamy z pętli klatki tylko wtedy, gdy naprawdę się zmieniło — mniej pakietów i brak
    // gubionych zdarzeń (LaunchedEffect anulował się przy szybkich zmianach kierunku).
    val lastSentInputCode = remember { arrayOfNulls<String>(1) }

    // Auto-bieg z drążka nie istnieje w trybie 4 przycisków — czyścimy go po przełączeniu sterowania.
    LaunchedEffect(controlScheme) {
        if (controlScheme == com.jumponly.core.ControlScheme.DPAD) stickRun = false
    }

    LaunchedEffect(engine.status) {
        if (engine.status != GameStatus.PLAYING) {
            leftHeld = false
            rightHeld = false
            jumpHeld = false
            runHeld = false
            fireHeld = false
            downHeld = false
            stickRun = false
        }
    }

    // Smooth fixed-timestep frame loop
    LaunchedEffect(engine, isGuestControlled) {
        var lastNs = 0L
        var accumulator = 0f
        while (true) {
            withFrameNanos { nowNs ->
                if (lastNs == 0L) {
                    lastNs = nowNs
                    return@withFrameNanos
                }
                val dt = ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastNs = nowNs
                worldTime += dt

                if (!isGuestControlled) {
                    accumulator += dt
                    var stepped = false
                    while (accumulator >= JumpEngine.FIXED_DT) {
                        val p1In = currentInputState
                        val p2In = if (engine.mode == GameMode.COOP_ONLINE) remoteInputState() else PlayerInput.IDLE
                        engine.step(JumpEngine.FIXED_DT, p1In, p2In)
                        accumulator -= JumpEngine.FIXED_DT
                        stepped = true
                    }
                    if (stepped) {
                        engine.drainSoundEvents().forEach { ev ->
                            SoundFx.play(ev, soundEnabledState)
                        }
                        onHostStepState?.invoke()
                    }
                } else {
                    // Gość nie liczy gry — dosuwa obiekty do pozycji z ostatniego snapshotu,
                    // dzięki czemu ruch wygląda płynnie mimo ~40 snapshotów na sekundę.
                    engine.advanceRemoteInterpolation(dt)
                    engine.drainSoundEvents()
                }

                val code = currentInputState.encode()
                if (code != lastSentInputCode[0]) {
                    lastSentInputCode[0] = code
                    onLocalInputState(currentInputState)
                }

                // Trigger clear callback once per cleared stage
                if ((engine.status == GameStatus.LEVEL_CLEAR || engine.status == GameStatus.VICTORY) &&
                    lastReportedClearLevel != engine.level.index
                ) {
                    lastReportedClearLevel = engine.level.index
                    onLevelClearedState(
                        engine.level.index,
                        engine.score,
                        engine.levelCoins,
                        engine.elapsedTime.toInt().coerceAtLeast(1)
                    )
                } else if (engine.status == GameStatus.PLAYING && lastReportedClearLevel == engine.level.index) {
                    lastReportedClearLevel = -1
                }

                // Smooth camera tracking local hero
                val targetPlayer = engine.players.firstOrNull { it.id == localPlayerId }
                    ?: engine.players.firstOrNull()
                if (targetPlayer != null) {
                    val desiredCam = targetPlayer.centerX
                    cameraX += (desiredCam - cameraX) * (dt * 7.5f).coerceAtMost(1f)
                }
                renderTick++
            }
        }
    }

    val tick = renderTick // read state so Compose redraws smoothly
    val localPlayer = engine.players.firstOrNull { it.id == localPlayerId } ?: engine.players.firstOrNull()
    val partnerPlayer = engine.players.firstOrNull { it.id != localPlayerId }
    val boss = engine.enemies.firstOrNull { it.kind.isBoss && it.alive }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F172A))
    ) {
        // World Canvas
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Reference tick so draw lambda invalidates every frame
            if (tick < 0) return@Canvas
            drawGameWorld(
                engine = engine,
                cameraCenterX = cameraX,
                worldTime = worldTime
            )
        }

        // Top HUD bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = strings.back,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))

            // HUD chips
            HudChip(label = engine.level.code, value = "${engine.lives}♥", accent = Color(0xFFEF4444))
            Spacer(modifier = Modifier.width(6.dp))
            HudChip(label = strings.coins, value = "${engine.coins}", accent = Color(0xFFFACC15))
            Spacer(modifier = Modifier.width(6.dp))
            HudChip(label = strings.score, value = "${engine.score}", accent = Color(0xFF38BDF8))
            Spacer(modifier = Modifier.width(6.dp))
            HudChip(label = strings.time, value = "${engine.timeLeft.toInt()}s", accent = Color.White)

            if (engine.mode == GameMode.COOP_ONLINE) {
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF16A34A).copy(alpha = 0.85f)
                ) {
                    Text(
                        text = strings.coopBadge,
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            IconButton(
                onClick = onToggleSound,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
            ) {
                Icon(
                    imageVector = if (soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                    contentDescription = strings.soundTitle,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            if (!isGuestControlled) {
                IconButton(
                    onClick = onTogglePause,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f))
                ) {
                    Icon(
                        imageVector = if (engine.status == GameStatus.PAUSED) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                        contentDescription = strings.paused,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Boss HP Bar in Boss arenas
        if (boss != null && engine.status == GameStatus.PLAYING) {
            val bossLabel = when (boss.kind) {
                EnemyKind.FROST_BOSS -> strings.frostBossHp
                EnemyKind.SHADOW_BOSS -> strings.shadowBossHp
                EnemyKind.FOREST_GOLEM -> strings.forestGolemHp
                EnemyKind.VOLCANO_KING -> strings.volcanoKingHp
                else -> strings.bossHp
            }
            val bossBarColor = when (boss.kind) {
                EnemyKind.FROST_BOSS -> Color(0xFF38BDF8)
                EnemyKind.SHADOW_BOSS -> Color(0xFFA855F7)
                EnemyKind.FOREST_GOLEM -> Color(0xFF22C55E)
                EnemyKind.VOLCANO_KING -> Color(0xFFF97316)
                else -> Color(0xFFEF4444)
            }
            val bossLabelColor = when (boss.kind) {
                EnemyKind.FROST_BOSS -> Color(0xFFBAE6FD)
                EnemyKind.SHADOW_BOSS -> Color(0xFFE9D5FF)
                EnemyKind.FOREST_GOLEM -> Color(0xFF86EFAC)
                EnemyKind.VOLCANO_KING -> Color(0xFFFDBA74)
                else -> Color(0xFFFCA5A5)
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.Black.copy(alpha = 0.65f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 52.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = bossLabel,
                        color = bossLabelColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    repeat(boss.kind.maxHp) { i ->
                        Box(
                            modifier = Modifier
                                .size(width = 22.dp, height = 10.dp)
                                .padding(end = 3.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (i < boss.hp) bossBarColor else Color(0xFF334155))
                        )
                    }
                }
            }
        }

        // Co-op partner arrow & teleport chip when partner is far / bubbled
        if (engine.mode == GameMode.COOP_ONLINE && localPlayer != null && partnerPlayer != null && partnerPlayer.alive) {
            val dx = partnerPlayer.centerX - localPlayer.centerX
            if (abs(dx) > 5.5f || localPlayer.bubbled || partnerPlayer.bubbled) {
                val partnerName = if (partnerPlayer.character == HeroCharacter.MILO) "Milo" else "Lumi"
                val arrow = if (dx >= 0f) "→" else "←"
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0xFF0EA5E9).copy(alpha = 0.9f),
                    modifier = Modifier
                        .align(if (dx >= 0f) Alignment.CenterEnd else Alignment.CenterStart)
                        .padding(horizontal = 12.dp)
                        .clickable { onTeleportToPartner() }
                ) {
                    Text(
                        text = "$partnerName ${abs(dx).toInt()}m $arrow  • ${strings.teleportPartner}",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Multitouch On-Screen Controls
        if (engine.status == GameStatus.PLAYING) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                when (controlScheme) {
                    com.jumponly.core.ControlScheme.STICK -> {
                        // Wirtualny drążek (jak w PUBG): analogowe wychylenie, martwa strefa, auto-bieg.
                        VirtualJoystick(
                            sizeDp = 186.dp,
                            knobDp = 76.dp,
                            onVectorChange = { x, y ->
                                // Histereza: wchodzimy w kierunek przy 0.18, wychodzimy przy 0.10 —
                                // wcześniejsze 0.02 powodowało migotanie lewo/prawo i lawinę pakietów w co-opie.
                                leftHeld = if (leftHeld) x < -0.10f else x < -0.18f
                                rightHeld = if (rightHeld) x > 0.10f else x > 0.18f
                                downHeld = y > 0.55f
                                stickRun = kotlin.math.abs(x) > 0.82f
                            }
                        )
                    }

                    com.jumponly.core.ControlScheme.DPAD -> {
                        // Cztery stałe przyciski: ▲ = skok, ▼ = zeskok z platformy / wejście w rurę.
                        DirectionPad(
                            buttonSizeDp = 62,
                            leftHeld = leftHeld,
                            rightHeld = rightHeld,
                            upHeld = jumpHeld,
                            downHeld = downHeld,
                            onLeftChange = { leftHeld = it },
                            onRightChange = { rightHeld = it },
                            onUpChange = { jumpHeld = it },
                            onDownChange = { downHeld = it }
                        )
                    }
                }

                // Right action pads: FIRE/RUN + big JUMP
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    val isFireForm = localPlayer?.activeWeapon != null
                    ActionTouchButton(
                        label = if (isFireForm) strings.fireBtn else strings.runBtn,
                        color = if (isFireForm) Color(0xFFF97316) else Color(0xFF475569),
                        pressed = if (isFireForm) fireHeld else runHeld,
                        sizeDp = 64,
                        onPressedChange = { down ->
                            runHeld = down
                            fireHeld = if (isFireForm) down else false
                        }
                    )
                    ActionTouchButton(
                        label = strings.jumpBtn,
                        color = Color(0xFFEF4444),
                        pressed = jumpHeld,
                        sizeDp = 82,
                        onPressedChange = { jumpHeld = it }
                    )
                }
            }
        }

        // Status Overlay (Pause / Stage Clear / Victory / Game Over)
        if (engine.status != GameStatus.PLAYING) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.58f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xFF1E293B),
                    border = androidx.compose.foundation.BorderStroke(2.dp, Color(0xFFFACC15).copy(alpha = 0.7f)),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 28.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val heading = when (engine.status) {
                            GameStatus.PAUSED -> strings.paused
                            GameStatus.LEVEL_CLEAR -> strings.levelClear
                            GameStatus.VICTORY -> strings.victoryTitle
                            GameStatus.GAME_OVER -> strings.gameOverTitle
                            GameStatus.PLAYING -> ""
                        }
                        Text(
                            text = heading,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        val subtitle = when (engine.status) {
                            GameStatus.VICTORY -> strings.victoryDesc
                            GameStatus.GAME_OVER -> strings.gameOverDesc
                            else -> "${strings.score}: ${engine.score}  •  ${strings.coins}: ${engine.coins}"
                        }
                        Text(text = subtitle, fontSize = 14.sp, color = Color(0xFFCBD5E1))
                        Spacer(modifier = Modifier.height(18.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = onBack) {
                                Text(strings.exitToMenu, color = Color.White)
                            }
                            if (!isGuestControlled) {
                                when (engine.status) {
                                    GameStatus.PAUSED -> {
                                        Button(onClick = onTogglePause) { Text(strings.resume) }
                                    }
                                    GameStatus.LEVEL_CLEAR -> {
                                        Button(
                                            onClick = onNextLevel,
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                                        ) {
                                            Text(strings.nextLevel)
                                        }
                                    }
                                    GameStatus.VICTORY, GameStatus.GAME_OVER -> {
                                        Button(onClick = onRestartLevel) {
                                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(strings.restart)
                                        }
                                    }
                                    GameStatus.PLAYING -> Unit
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HudChip(label: String, value: String, accent: Color) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.Black.copy(alpha = 0.50f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = label, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.72f))
            Text(text = value, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = accent)
        }
    }
}

@Composable
private fun ActionTouchButton(
    label: String,
    color: Color,
    pressed: Boolean,
    sizeDp: Int,
    onPressedChange: (Boolean) -> Unit
) {
    val currentOnPressed by androidx.compose.runtime.rememberUpdatedState(onPressedChange)
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = if (pressed) 0.95f else 0.72f))
            .border(2.5.dp, Color.White.copy(alpha = if (pressed) 0.95f else 0.55f), CircleShape)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        currentOnPressed(event.changes.any { it.pressed })
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = if (sizeDp >= 80) 14.sp else 12.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

private fun DrawScope.drawGameWorld(
    engine: JumpEngine,
    cameraCenterX: Float,
    worldTime: Float
) {
    val tilePx = size.height / Levels.HEIGHT.toFloat()
    val visibleTilesW = size.width / tilePx
    val maxCamX = (engine.level.width - visibleTilesW).coerceAtLeast(0f)
    val camLeft = (cameraCenterX - visibleTilesW * 0.42f).coerceIn(0f, maxCamX)

    drawBackgroundTheme(engine.level.theme, camLeft, worldTime)

    val startCol = floor(camLeft).toInt().coerceAtLeast(0)
    val endCol = (startCol + visibleTilesW.toInt() + 2).coerceAtMost(engine.level.width - 1)

    // Map bump offsets
    val bumpOffsets = mutableMapOf<Pair<Int, Int>, Float>()
    for (b in engine.bumps) {
        val ratio = (b.timer / 0.16f).coerceIn(0f, 1f)
        bumpOffsets[b.row to b.col] = -sin(ratio * Math.PI).toFloat() * tilePx * 0.35f
    }

    // Static tiles
    for (r in 0 until engine.level.height) {
        for (c in startCol..endCol) {
            val t = engine.tiles[r][c]
            if (t == TileType.EMPTY) continue
            val sx = (c - camLeft) * tilePx
            val sy = r * tilePx + (bumpOffsets[r to c] ?: 0f)
            drawTile(t, engine.level.theme, sx, sy, tilePx, worldTime)
        }
    }

    // Rury nie są oznaczane — gracz sam odkrywa, która prowadzi w dół (i która w podziemiach cofa).

    // Moving platforms
    for (pl in engine.platforms) {
        val sx = (pl.x - camLeft) * tilePx
        val sy = pl.y * tilePx
        val pw = pl.width * tilePx
        val ph = pl.height * tilePx
        drawRoundRect(
            color = Color(0xFF94A3B8),
            topLeft = Offset(sx, sy),
            size = Size(pw, ph),
            cornerRadius = CornerRadius(ph * 0.35f, ph * 0.35f)
        )
        drawRoundRect(
            color = Color(0xFFFDE047),
            topLeft = Offset(sx + 3f, sy + 3f),
            size = Size((pw - 6f).coerceAtLeast(0f), ph * 0.35f),
            cornerRadius = CornerRadius(ph * 0.2f, ph * 0.2f)
        )
    }

    // Podziemia: lekkie przyciemnienie całego świata (czytelny sygnał „jesteś pod spodem")
    if (engine.inInnerWorld) {
        drawRect(color = Color(0xFF020617).copy(alpha = 0.28f))
    }

    // Items
    for (item in engine.items) {
        if (!item.alive) continue
        drawItem(item, (item.x - camLeft) * tilePx, item.y * tilePx, tilePx, worldTime)
    }

    // Enemies
    for (e in engine.enemies) {
        if (!e.alive) continue
        drawEnemy(e, (e.x - camLeft) * tilePx, e.y * tilePx, tilePx, worldTime)
    }

    // Fireballs
    for (fb in engine.fireballs) {
        val cx = (fb.x - camLeft) * tilePx + tilePx * 0.2f
        val cy = fb.y * tilePx + tilePx * 0.2f
        val r = (if (fb.fromBoss) 0.26f else 0.18f) * tilePx
        val shell = when {
            fb.fromBoss -> Color(0xFFDC2626)
            fb.kind == com.jumponly.core.WeaponKind.SPREAD -> Color(0xFFA3E635)
            fb.kind == com.jumponly.core.WeaponKind.LASER -> Color(0xFF67E8F9)
            fb.kind == com.jumponly.core.WeaponKind.RAPID -> Color(0xFFF472B6)
            fb.kind == com.jumponly.core.WeaponKind.MEGA -> Color(0xFFFB7185)
            else -> Color(0xFFF97316)
        }
        if (fb.kind == com.jumponly.core.WeaponKind.LASER && !fb.fromBoss) {
            drawLine(
                color = shell,
                start = Offset(cx - r * 2.4f, cy),
                end = Offset(cx + r * 1.2f, cy),
                strokeWidth = r * 0.9f
            )
        }
        drawCircle(color = shell, radius = r, center = Offset(cx, cy))
        drawCircle(color = Color(0xFFFEF08A), radius = r * 0.55f, center = Offset(cx, cy))
    }

    // Players
    for (p in engine.players) {
        if (!p.alive) continue
        drawHero(p, (p.x - camLeft) * tilePx, p.y * tilePx, tilePx, worldTime)
    }

    // Particles
    for (pt in engine.particles) {
        val alpha = (pt.life / pt.maxLife).coerceIn(0f, 1f)
        drawRect(
            color = Color(pt.colorArgb.toInt()).copy(alpha = alpha),
            topLeft = Offset((pt.x - camLeft) * tilePx, pt.y * tilePx),
            size = Size(pt.size * tilePx, pt.size * tilePx)
        )
    }

    // Floating score popups
    val paint = android.graphics.Paint().apply {
        isAntiAlias = true
        textSize = tilePx * 0.42f
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        textAlign = android.graphics.Paint.Align.CENTER
    }
    for (pop in engine.popups) {
        val alpha = (pop.life / 0.8f).coerceIn(0f, 1f)
        paint.color = pop.colorArgb.toInt()
        paint.alpha = (alpha * 255).toInt()
        drawContext.canvas.nativeCanvas.drawText(
            pop.text,
            (pop.x - camLeft) * tilePx,
            pop.y * tilePx,
            paint
        )
    }
}

private fun DrawScope.drawBackgroundTheme(theme: LevelTheme, camLeft: Float, time: Float) {
    val (top, bottom) = when (theme) {
        LevelTheme.MEADOW -> Color(0xFF0EA5E9) to Color(0xFFBAE6FD)
        LevelTheme.CAVE -> Color(0xFF0F172A) to Color(0xFF312E81)
        LevelTheme.SKY -> Color(0xFF0284C7) to Color(0xFFE0F2FE)
        LevelTheme.VALLEY -> Color(0xFF7C2D12) to Color(0xFFFDBA74)
        LevelTheme.DEPTHS -> Color(0xFF18181B) to Color(0xFF450A0A)
        LevelTheme.CASTLE -> Color(0xFF111827) to Color(0xFF7F1D1D)
        LevelTheme.FOREST -> Color(0xFF064E3B) to Color(0xFF6EE7B7)
        LevelTheme.ICE -> Color(0xFF0369A1) to Color(0xFFE0F2FE)
        LevelTheme.DESERT -> Color(0xFFB45309) to Color(0xFFFEF08A)
        LevelTheme.VOLCANO -> Color(0xFF1E1B4B) to Color(0xFF991B1B)
    }
    drawRect(brush = Brush.verticalGradient(listOf(top, bottom)), size = size)

    if (theme == LevelTheme.MEADOW || theme == LevelTheme.SKY || theme == LevelTheme.VALLEY ||
        theme == LevelTheme.FOREST || theme == LevelTheme.ICE || theme == LevelTheme.DESERT
    ) {
        // Parallax clouds
        val cloudAlpha = when (theme) {
            LevelTheme.VALLEY, LevelTheme.DESERT -> 0.55f
            LevelTheme.FOREST -> 0.40f
            else -> 0.85f
        }
        for (i in 0..8) {
            val cx = ((i * 290f - camLeft * 18f) % (size.width + 320f) + (size.width + 320f)) % (size.width + 320f) - 120f
            val cy = size.height * (0.14f + (i % 3) * 0.09f)
            drawCircle(Color.White.copy(alpha = cloudAlpha), radius = 26f, center = Offset(cx, cy))
            drawCircle(Color.White.copy(alpha = cloudAlpha), radius = 34f, center = Offset(cx + 28f, cy - 8f))
            drawCircle(Color.White.copy(alpha = cloudAlpha), radius = 24f, center = Offset(cx + 58f, cy))
        }
        // Parallax rolling hills / dunes / glaciers
        val hillColor = when (theme) {
            LevelTheme.VALLEY -> Color(0xFFB45309).copy(alpha = 0.45f)
            LevelTheme.SKY -> Color.White.copy(alpha = 0.45f)
            LevelTheme.FOREST -> Color(0xFF047857).copy(alpha = 0.55f)
            LevelTheme.ICE -> Color(0xFF7DD3FC).copy(alpha = 0.50f)
            LevelTheme.DESERT -> Color(0xFFD97706).copy(alpha = 0.48f)
            else -> Color(0xFF16A34A).copy(alpha = 0.55f)
        }
        for (i in 0..6) {
            val hx = ((i * 360f - camLeft * 28f) % (size.width + 420f) + (size.width + 420f)) % (size.width + 420f) - 180f
            drawOval(
                color = hillColor,
                topLeft = Offset(hx, size.height * 0.68f + (i % 2) * 32f),
                size = Size(300f, 220f)
            )
        }
    } else {
        // Cave crystals / castle & volcano glowing torches
        val accent = when (theme) {
            LevelTheme.CAVE -> Color(0xFF38BDF8)
            LevelTheme.VOLCANO -> Color(0xFFC084FC)
            else -> Color(0xFFF97316)
        }
        val flicker = 0.85f + sin(time * 8f) * 0.15f
        for (i in 0..7) {
            val x = ((i * 250f - camLeft * 24f) % (size.width + 260f) + (size.width + 260f)) % (size.width + 260f) - 80f
            val y = size.height * (0.28f + (i % 2) * 0.14f)
            drawCircle(
                color = accent.copy(alpha = 0.16f * flicker),
                radius = 52f * flicker,
                center = Offset(x, y)
            )
            drawCircle(
                color = accent.copy(alpha = 0.5f * flicker),
                radius = 8f,
                center = Offset(x, y)
            )
        }
    }
}

private fun DrawScope.drawTile(
    tile: TileType,
    theme: LevelTheme,
    x: Float,
    y: Float,
    s: Float,
    time: Float
) {
    when (tile) {
        TileType.GROUND -> {
            val body = when (theme) {
                LevelTheme.VALLEY -> Color(0xFF9A3412)
                LevelTheme.FOREST -> Color(0xFF57534E)
                LevelTheme.ICE -> Color(0xFF38BDF8)
                LevelTheme.DESERT -> Color(0xFFD97706)
                LevelTheme.VOLCANO -> Color(0xFF27272A)
                else -> Color(0xFF92400E)
            }
            val grass = when (theme) {
                LevelTheme.VALLEY -> Color(0xFFEAB308)
                LevelTheme.FOREST -> Color(0xFF10B981)
                LevelTheme.ICE -> Color(0xFFF8FAFC)
                LevelTheme.DESERT -> Color(0xFFFDE047)
                LevelTheme.VOLCANO -> Color(0xFFEF4444)
                else -> Color(0xFF22C55E)
            }
            drawRect(color = body, topLeft = Offset(x, y), size = Size(s + 0.5f, s + 0.5f))
            drawRect(color = grass, topLeft = Offset(x, y), size = Size(s + 0.5f, s * 0.24f))
            drawRect(color = Color(0xFF451A03).copy(alpha = 0.35f), topLeft = Offset(x, y + s * 0.55f), size = Size(s, 2f))
        }
        TileType.BRICK -> {
            drawRect(color = Color(0xFFB45309), topLeft = Offset(x, y), size = Size(s, s))
            drawRect(color = Color(0xFFFDE68A).copy(alpha = 0.35f), topLeft = Offset(x + 2f, y + 2f), size = Size(s - 4f, s * 0.16f))
            val mortar = Color(0xFF451A03)
            drawLine(mortar, Offset(x, y + s * 0.5f), Offset(x + s, y + s * 0.5f), strokeWidth = 2f)
            drawLine(mortar, Offset(x + s * 0.5f, y), Offset(x + s * 0.5f, y + s * 0.5f), strokeWidth = 2f)
            drawLine(mortar, Offset(x + s * 0.25f, y + s * 0.5f), Offset(x + s * 0.25f, y + s), strokeWidth = 2f)
            drawLine(mortar, Offset(x + s * 0.75f, y + s * 0.5f), Offset(x + s * 0.75f, y + s), strokeWidth = 2f)
            drawRect(color = mortar, topLeft = Offset(x, y), size = Size(s, s), style = Stroke(width = 1.5f))
        }
        TileType.ICE -> {
            // Lodowe grunty: przezroczysta, połyskująca powierzchnia z efektem poślizgu.
            drawRect(color = Color(0xFF7DD3FC).copy(alpha = 0.85f), topLeft = Offset(x, y), size = Size(s + 0.5f, s + 0.5f))
            drawRect(color = Color(0xFFE0F2FE).copy(alpha = 0.55f), topLeft = Offset(x + 1f, y + 1f), size = Size(s - 2f, s * 0.3f))
            // Przecieki lodu
            drawLine(Color(0xFFBAE6FD).copy(alpha = 0.5f), Offset(x + s * 0.2f, y + s * 0.5f), Offset(x + s * 0.8f, y + s * 0.7f), strokeWidth = 1.5f)
            drawLine(Color(0xFFBAE6FD).copy(alpha = 0.4f), Offset(x + s * 0.4f, y + s * 0.65f), Offset(x + s * 0.9f, y + s * 0.9f), strokeWidth = 1.5f)
        }
        TileType.QUESTION_COIN, TileType.QUESTION_POWER, TileType.QUESTION_STAR, TileType.QUESTION_ONEUP -> {
            val shimmer = (sin(time * 5f) * 0.12f + 0.88f).coerceIn(0.75f, 1f)
            val baseColor = when (tile) {
                TileType.QUESTION_ONEUP -> Color(0xFF22C55E)
                TileType.QUESTION_STAR -> Color(0xFFFB923C)
                else -> Color(0xFFF59E0B)
            }
            drawRoundRect(color = baseColor.copy(alpha = shimmer), topLeft = Offset(x + 1f, y + 1f), size = Size(s - 2f, s - 2f), cornerRadius = CornerRadius(4f, 4f))
            drawRoundRect(color = Color(0xFF78350F), topLeft = Offset(x + 1f, y + 1f), size = Size(s - 2f, s - 2f), cornerRadius = CornerRadius(4f, 4f), style = Stroke(width = 2.5f))
            // Question mark glyph
            val paint = android.graphics.Paint().apply {
                isAntiAlias = true
                color = android.graphics.Color.WHITE
                textSize = s * 0.65f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                textAlign = android.graphics.Paint.Align.CENTER
            }
            drawContext.canvas.nativeCanvas.drawText("?", x + s * 0.5f, y + s * 0.74f, paint)
        }
        TileType.USED_BLOCK -> {
            drawRect(color = Color(0xFF78716C), topLeft = Offset(x + 1f, y + 1f), size = Size(s - 2f, s - 2f))
            drawRect(color = Color(0xFF292524), topLeft = Offset(x + 1f, y + 1f), size = Size(s - 2f, s - 2f), style = Stroke(width = 2f))
        }
        TileType.PIPE_TL, TileType.PIPE_TR, TileType.PIPE_BL, TileType.PIPE_BR -> {
            val isTop = tile == TileType.PIPE_TL || tile == TileType.PIPE_TR
            val isLeft = tile == TileType.PIPE_TL || tile == TileType.PIPE_BL
            drawRect(color = Color(0xFF15803D), topLeft = Offset(x, y), size = Size(s + 0.5f, s + 0.5f))
            if (isLeft) {
                drawRect(color = Color(0xFF4ADE80).copy(alpha = 0.65f), topLeft = Offset(x + s * 0.16f, y), size = Size(s * 0.24f, s))
            }
            if (isTop) {
                drawRect(color = Color(0xFF22C55E), topLeft = Offset(x - if (isLeft) 3f else 0f, y), size = Size(s + 3f, s * 0.42f))
                drawRect(color = Color(0xFF052E16), topLeft = Offset(x - if (isLeft) 3f else 0f, y), size = Size(s + 3f, s * 0.42f), style = Stroke(width = 2f))
            }
            drawRect(color = Color(0xFF052E16), topLeft = Offset(x, y), size = Size(s, s), style = Stroke(width = 1.5f))
        }
        TileType.CLOUD_PLATFORM -> {
            drawRoundRect(
                color = Color(0xFFF8FAFC),
                topLeft = Offset(x, y),
                size = Size(s + 1f, s * 0.5f),
                cornerRadius = CornerRadius(s * 0.25f, s * 0.25f)
            )
            drawRoundRect(
                color = Color(0xFFCBD5E1),
                topLeft = Offset(x, y + s * 0.28f),
                size = Size(s + 1f, s * 0.2f),
                cornerRadius = CornerRadius(s * 0.15f, s * 0.15f)
            )
        }
        TileType.COOP_PLATFORM -> {
            val shimmer = (sin(time * 4.5f) * 0.12f + 0.88f).coerceIn(0.75f, 1f)
            drawRoundRect(
                color = Color(0xFF0EA5E9).copy(alpha = shimmer),
                topLeft = Offset(x, y),
                size = Size(s + 1f, s * 0.52f),
                cornerRadius = CornerRadius(s * 0.22f, s * 0.22f)
            )
            drawRoundRect(
                color = Color(0xFFFACC15),
                topLeft = Offset(x + 2f, y + 2f),
                size = Size((s - 3f).coerceAtLeast(0f), s * 0.15f),
                cornerRadius = CornerRadius(s * 0.12f, s * 0.12f)
            )
            drawRoundRect(
                color = Color(0xFF0369A1),
                topLeft = Offset(x, y),
                size = Size(s + 1f, s * 0.52f),
                cornerRadius = CornerRadius(s * 0.22f, s * 0.22f),
                style = Stroke(width = 1.8f)
            )
            val paint = android.graphics.Paint().apply {
                isAntiAlias = true
                color = android.graphics.Color.WHITE
                textSize = s * 0.30f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                textAlign = android.graphics.Paint.Align.CENTER
            }
            drawContext.canvas.nativeCanvas.drawText("2P", x + s * 0.5f, y + s * 0.43f, paint)
        }
        TileType.CASTLE_BLOCK -> {
            val stone = when (theme) {
                LevelTheme.CAVE -> Color(0xFF334155)
                LevelTheme.ICE -> Color(0xFF0284C7)
                LevelTheme.DESERT -> Color(0xFFB45309)
                LevelTheme.VOLCANO -> Color(0xFF312E81)
                else -> Color(0xFF475569)
            }
            drawRect(color = stone, topLeft = Offset(x, y), size = Size(s + 0.5f, s + 0.5f))
            drawRect(color = Color(0xFF1E293B), topLeft = Offset(x, y), size = Size(s, s), style = Stroke(width = 1.5f))
        }
        TileType.BRIDGE -> {
            drawRect(color = Color(0xFFB45309), topLeft = Offset(x, y + s * 0.15f), size = Size(s + 0.5f, s * 0.45f))
            drawRect(color = Color(0xFFFDE68A), topLeft = Offset(x, y + s * 0.15f), size = Size(s, s * 0.12f))
            drawLine(Color(0xFF451A03), Offset(x + s * 0.5f, y + s * 0.15f), Offset(x + s * 0.5f, y + s * 0.6f), strokeWidth = 2f)
        }
        TileType.SPRING -> {
            // Coiled trampoline bounce pad
            drawRect(color = Color(0xFF38BDF8), topLeft = Offset(x + s * 0.08f, y + s * 0.15f), size = Size(s * 0.84f, s * 0.24f))
            drawLine(Color(0xFFE2E8F0), Offset(x + s * 0.25f, y + s * 0.39f), Offset(x + s * 0.75f, y + s * 0.68f), strokeWidth = 4f)
            drawLine(Color(0xFFE2E8F0), Offset(x + s * 0.75f, y + s * 0.68f), Offset(x + s * 0.25f, y + s * 0.92f), strokeWidth = 4f)
            drawRect(color = Color(0xFF334155), topLeft = Offset(x + s * 0.1f, y + s * 0.82f), size = Size(s * 0.8f, s * 0.18f))
        }
        TileType.LAVA -> {
            val wave = sin(time * 4f + x * 0.05f) * s * 0.08f
            drawRect(color = Color(0xFFDC2626), topLeft = Offset(x, y + wave), size = Size(s + 1f, s - wave + 2f))
            drawRect(color = Color(0xFFF97316), topLeft = Offset(x, y + wave), size = Size(s + 1f, s * 0.28f))
            drawRect(color = Color(0xFFFDE047), topLeft = Offset(x, y + wave), size = Size(s + 1f, s * 0.09f))
        }
        TileType.SPIKES -> {
            val spike = Path().apply {
                moveTo(x, y + s)
                lineTo(x + s * 0.25f, y + s * 0.25f)
                lineTo(x + s * 0.5f, y + s)
                lineTo(x + s * 0.75f, y + s * 0.25f)
                lineTo(x + s, y + s)
                close()
            }
            drawPath(spike, Color(0xFFE2E8F0))
            drawPath(spike, Color(0xFF334155), style = Stroke(width = 2f))
        }
        TileType.FLAGPOLE -> {
            drawRect(color = Color(0xFFE2E8F0), topLeft = Offset(x + s * 0.44f, y), size = Size(s * 0.14f, s))
        }
        TileType.FLAG_TOP -> {
            drawRect(color = Color(0xFFE2E8F0), topLeft = Offset(x + s * 0.44f, y + s * 0.3f), size = Size(s * 0.14f, s * 0.7f))
            drawCircle(color = Color(0xFFFACC15), radius = s * 0.22f, center = Offset(x + s * 0.51f, y + s * 0.24f))
            val flag = Path().apply {
                moveTo(x + s * 0.56f, y + s * 0.32f)
                lineTo(x + s * 1.45f, y + s * 0.58f + sin(time * 6f) * 3f)
                lineTo(x + s * 0.56f, y + s * 0.88f)
                close()
            }
            drawPath(flag, Color(0xFF16A34A))
        }
        TileType.AXE -> {
            val bob = sin(time * 5f) * s * 0.08f
            drawRect(color = Color(0xFF92400E), topLeft = Offset(x + s * 0.42f, y + s * 0.2f + bob), size = Size(s * 0.16f, s * 0.7f))
            drawOval(color = Color(0xFFFACC15), topLeft = Offset(x + s * 0.12f, y + s * 0.1f + bob), size = Size(s * 0.52f, s * 0.48f))
            drawOval(color = Color(0xFF78350F), topLeft = Offset(x + s * 0.12f, y + s * 0.1f + bob), size = Size(s * 0.52f, s * 0.48f), style = Stroke(width = 2f))
        }
        TileType.EMPTY -> Unit
    }
}

private fun DrawScope.drawItem(item: ItemEntity, x: Float, y: Float, s: Float, time: Float) {
    when (item.kind) {
        ItemKind.COIN -> {
            val pulse = 0.7f + abs(sin(time * 5f + item.id)) * 0.3f
            val w = s * 0.52f * pulse
            val cx = x + s * 0.35f
            drawOval(color = Color(0xFFFACC15), topLeft = Offset(cx - w / 2f, y + s * 0.08f), size = Size(w, s * 0.62f))
            drawOval(color = Color(0xFFCA8A04), topLeft = Offset(cx - w / 2f, y + s * 0.08f), size = Size(w, s * 0.62f), style = Stroke(width = 2f))
        }
        ItemKind.MUSHROOM, ItemKind.ONE_UP -> {
            val cap = if (item.kind == ItemKind.ONE_UP) Color(0xFF22C55E) else Color(0xFFEF4444)
            drawRoundRect(color = Color(0xFFFEF3C7), topLeft = Offset(x + s * 0.2f, y + s * 0.44f), size = Size(s * 0.4f, s * 0.36f), cornerRadius = CornerRadius(6f, 6f))
            drawOval(color = cap, topLeft = Offset(x + s * 0.04f, y + s * 0.04f), size = Size(s * 0.72f, s * 0.46f))
            drawCircle(Color.White, radius = s * 0.1f, center = Offset(x + s * 0.28f, y + s * 0.24f))
            drawCircle(Color.White, radius = s * 0.09f, center = Offset(x + s * 0.54f, y + s * 0.22f))
        }
        ItemKind.FIRE_ORB -> {
            drawCircle(color = Color(0xFFF97316), radius = s * 0.32f, center = Offset(x + s * 0.36f, y + s * 0.36f))
            drawCircle(color = Color(0xFFFEF08A), radius = s * 0.18f, center = Offset(x + s * 0.36f, y + s * 0.36f))
        }
        ItemKind.WEAPON_SPREAD, ItemKind.WEAPON_LASER, ItemKind.WEAPON_RAPID, ItemKind.WEAPON_MEGA -> {
            val (body, glyph) = when (item.kind) {
                ItemKind.WEAPON_SPREAD -> Color(0xFFA3E635) to "S"
                ItemKind.WEAPON_LASER -> Color(0xFF67E8F9) to "L"
                ItemKind.WEAPON_RAPID -> Color(0xFFF472B6) to "R"
                else -> Color(0xFFFB7185) to "M"
            }
            val pulse = 0.85f + abs(sin(time * 4f + item.id)) * 0.15f
            val r = s * 0.34f * pulse
            val cx = x + s * 0.36f
            val cy = y + s * 0.36f
            drawCircle(color = Color(0xFF0F172A).copy(alpha = 0.55f), radius = r, center = Offset(cx, cy))
            drawCircle(color = body, radius = r, center = Offset(cx, cy), style = Stroke(width = 3f))
            drawCircle(color = body.copy(alpha = 0.35f), radius = r * 0.6f, center = Offset(cx, cy))
            drawLine(body, Offset(cx - r * 0.4f, cy + r * 0.55f), Offset(cx + r * 0.4f, cy + r * 0.55f), strokeWidth = 3f)
        }
        ItemKind.SUPER_JUMP -> {
            // Buster-item „super-skok": znak błyskawicznego skoku.
            val pulse = 0.85f + abs(sin(time * 5f + item.id)) * 0.15f
            val cx = x + s * 0.36f
            val cy = y + s * 0.4f
            drawCircle(color = Color(0xFFA3E635).copy(alpha = pulse), radius = s * 0.3f, center = Offset(cx, cy))
            drawCircle(color = Color(0xFFA3E635).copy(alpha = pulse), radius = s * 0.3f, center = Offset(cx, cy), style = Stroke(width = 2.5f))
            // Znak minusa przez koło (super-skok w górę)
            drawLine(Color.White, Offset(cx - s * 0.12f, cy), Offset(cx + s * 0.12f, cy), strokeWidth = 3f)
            drawLine(Color.White, Offset(cx, cy - s * 0.12f), Offset(cx, cy + s * 0.12f), strokeWidth = 3f)
        }
        ItemKind.STAR -> {
            val hueColor = if (((time * 10f).toInt() % 2) == 0) Color(0xFFFDE047) else Color(0xFFF97316)
            drawCircle(color = hueColor, radius = s * 0.34f, center = Offset(x + s * 0.36f, y + s * 0.36f))
            drawCircle(color = Color(0xFF0F172A), radius = s * 0.05f, center = Offset(x + s * 0.28f, y + s * 0.32f))
            drawCircle(color = Color(0xFF0F172A), radius = s * 0.05f, center = Offset(x + s * 0.44f, y + s * 0.32f))
        }
    }
}

private fun DrawScope.drawEnemy(e: EnemyEntity, x: Float, y: Float, s: Float, time: Float) {
    val w = e.width * s
    val h = if (e.squashTimer > 0f) e.height * s * 0.38f else e.height * s
    val ey = y + (e.height * s - h)

    when (e.kind) {
        EnemyKind.SHROOMLING -> {
            drawOval(color = Color(0xFF92400E), topLeft = Offset(x, ey), size = Size(w, h * 0.68f))
            drawRect(color = Color(0xFFFDE68A), topLeft = Offset(x + w * 0.22f, ey + h * 0.56f), size = Size(w * 0.56f, h * 0.32f))
            drawCircle(Color.White, radius = w * 0.1f, center = Offset(x + w * 0.36f, ey + h * 0.36f))
            drawCircle(Color.White, radius = w * 0.1f, center = Offset(x + w * 0.64f, ey + h * 0.36f))
            drawCircle(Color.Black, radius = w * 0.05f, center = Offset(x + w * 0.36f, ey + h * 0.38f))
            drawCircle(Color.Black, radius = w * 0.05f, center = Offset(x + w * 0.64f, ey + h * 0.38f))
        }
        EnemyKind.SHELLBACK -> {
            drawOval(color = Color(0xFF16A34A), topLeft = Offset(x, ey + (if (e.inShell) 0f else h * 0.18f)), size = Size(w, if (e.inShell) h else h * 0.65f))
            drawOval(color = Color(0xFF14532D), topLeft = Offset(x, ey + (if (e.inShell) 0f else h * 0.18f)), size = Size(w, if (e.inShell) h else h * 0.65f), style = Stroke(width = 2.5f))
            if (!e.inShell) {
                val headX = if (e.facingRight) x + w * 0.66f else x + w * 0.04f
                drawCircle(color = Color(0xFFFEF08A), radius = w * 0.2f, center = Offset(headX + w * 0.15f, ey + h * 0.28f))
                drawCircle(color = Color.Black, radius = w * 0.05f, center = Offset(headX + w * 0.18f, ey + h * 0.25f))
            }
        }
        EnemyKind.HOPPER -> {
            drawRoundRect(color = Color(0xFF06B6D4), topLeft = Offset(x, ey), size = Size(w, h), cornerRadius = CornerRadius(w * 0.35f, w * 0.35f))
            drawCircle(Color.White, radius = w * 0.12f, center = Offset(x + w * 0.32f, ey + h * 0.32f))
            drawCircle(Color.White, radius = w * 0.12f, center = Offset(x + w * 0.68f, ey + h * 0.32f))
            drawCircle(Color.Black, radius = w * 0.06f, center = Offset(x + w * 0.32f, ey + h * 0.32f))
            drawCircle(Color.Black, radius = w * 0.06f, center = Offset(x + w * 0.68f, ey + h * 0.32f))
        }
        EnemyKind.SPIKY -> {
            // Armored red-purple spiky beetle (cannot be stomped!)
            drawOval(color = Color(0xFFB91C1C), topLeft = Offset(x, ey + h * 0.26f), size = Size(w, h * 0.72f))
            val spikes = Path().apply {
                moveTo(x + w * 0.12f, ey + h * 0.34f)
                lineTo(x + w * 0.26f, ey)
                lineTo(x + w * 0.40f, ey + h * 0.30f)
                lineTo(x + w * 0.52f, ey - h * 0.04f)
                lineTo(x + w * 0.64f, ey + h * 0.30f)
                lineTo(x + w * 0.78f, ey)
                lineTo(x + w * 0.90f, ey + h * 0.34f)
            }
            drawPath(spikes, Color(0xFFF8FAFC))
            val eyeX = if (e.facingRight) x + w * 0.72f else x + w * 0.28f
            drawCircle(Color(0xFFFEF08A), radius = w * 0.10f, center = Offset(eyeX, ey + h * 0.62f))
            drawCircle(Color.Black, radius = w * 0.05f, center = Offset(eyeX, ey + h * 0.62f))
        }
        EnemyKind.FLIER -> {
            // Winged sky bat / beetle with flapping wings
            val flap = sin(time * 16f + e.id) * h * 0.26f
            val leftWing = Path().apply {
                moveTo(x + w * 0.35f, ey + h * 0.45f)
                lineTo(x - w * 0.25f, ey + h * 0.18f + flap)
                lineTo(x + w * 0.12f, ey + h * 0.62f)
                close()
            }
            val rightWing = Path().apply {
                moveTo(x + w * 0.65f, ey + h * 0.45f)
                lineTo(x + w * 1.25f, ey + h * 0.18f + flap)
                lineTo(x + w * 0.88f, ey + h * 0.62f)
                close()
            }
            drawPath(leftWing, Color(0xFFC084FC))
            drawPath(rightWing, Color(0xFFC084FC))
            drawOval(color = Color(0xFF7E22CE), topLeft = Offset(x + w * 0.12f, ey + h * 0.18f), size = Size(w * 0.76f, h * 0.66f))
            drawCircle(Color.White, radius = w * 0.10f, center = Offset(x + w * 0.36f, ey + h * 0.44f))
            drawCircle(Color.White, radius = w * 0.10f, center = Offset(x + w * 0.64f, ey + h * 0.44f))
            drawCircle(Color.Black, radius = w * 0.05f, center = Offset(x + w * 0.36f, ey + h * 0.44f))
            drawCircle(Color.Black, radius = w * 0.05f, center = Offset(x + w * 0.64f, ey + h * 0.44f))
        }
        EnemyKind.SHOOTER -> {
            // Ember turret golem
            drawRoundRect(color = Color(0xFF334155), topLeft = Offset(x + w * 0.08f, ey + h * 0.22f), size = Size(w * 0.84f, h * 0.78f), cornerRadius = CornerRadius(10f, 10f))
            drawRoundRect(color = Color(0xFFF97316), topLeft = Offset(x + w * 0.2f, ey + h * 0.06f), size = Size(w * 0.6f, h * 0.24f), cornerRadius = CornerRadius(6f, 6f))
            val nozzleX = if (e.facingRight) x + w * 0.78f else x - w * 0.08f
            drawRoundRect(color = Color(0xFF0F172A), topLeft = Offset(nozzleX, ey + h * 0.38f), size = Size(w * 0.30f, h * 0.24f), cornerRadius = CornerRadius(4f, 4f))
            drawCircle(Color(0xFFFDE047), radius = w * 0.11f, center = Offset(x + w * 0.5f, ey + h * 0.52f))
        }
        EnemyKind.SLIDERR -> {
            // Lodowy płaz: szorstka, zielono-lodowa skóra z ogonem sklejającym po lodzie.
            drawRoundRect(color = Color(0xFF0E7490), topLeft = Offset(x, ey + h * 0.2f), size = Size(w, h * 0.8f), cornerRadius = CornerRadius(w * 0.3f, w * 0.3f))
            drawRoundRect(color = Color(0xFF67E8F9).copy(alpha = 0.5f), topLeft = Offset(x + w * 0.1f, ey + h * 0.3f), size = Size(w * 0.8f, h * 0.3f), cornerRadius = CornerRadius(w * 0.2f, w * 0.2f))
            val eyeX = if (e.facingRight) x + w * 0.66f else x + w * 0.2f
            drawCircle(Color.White, radius = w * 0.1f, center = Offset(eyeX, ey + h * 0.4f))
            drawCircle(Color.Black, radius = w * 0.05f, center = Offset(eyeX, ey + h * 0.4f))
            // Ogon poślizgu
            drawLine(Color(0xFF0E7490), Offset(if (e.facingRight) x else x + w, ey + h * 0.7f), Offset(if (e.facingRight) x - w * 0.3f else x + w * 1.3f, ey + h * 0.85f), strokeWidth = 3f)
        }
        EnemyKind.SKYRAID -> {
            // Latająca wyspa-głowa: wyspa z chmurzącą korpusem i oczami.
            val flap = sin(time * 8f + e.id) * h * 0.1f
            drawRoundRect(color = Color(0xFF475569), topLeft = Offset(x, ey + h * 0.3f), size = Size(w, h * 0.55f), cornerRadius = CornerRadius(w * 0.25f, w * 0.25f))
            drawRoundRect(color = Color(0xFF94A3B8), topLeft = Offset(x + w * 0.1f, ey + h * 0.4f), size = Size(w * 0.8f, h * 0.25f), cornerRadius = CornerRadius(w * 0.15f, w * 0.15f))
            // Małe chmury lódzi wciągające
            drawOval(color = Color(0xFFF1F5F9), topLeft = Offset(x - w * 0.1f, ey + h * 0.75f + flap), size = Size(w * 0.4f, h * 0.18f))
            drawOval(color = Color(0xFFCBD5E1), topLeft = Offset(x + w * 0.7f, ey + h * 0.75f - flap), size = Size(w * 0.4f, h * 0.18f))
            val eyeX = if (e.facingRight) x + w * 0.66f else x + w * 0.2f
            drawCircle(Color(0xFFEF4444), radius = w * 0.09f, center = Offset(eyeX, ey + h * 0.42f))
            drawCircle(Color(0xFFFEF08A), radius = w * 0.045f, center = Offset(eyeX, ey + h * 0.42f))
        }
        EnemyKind.BOSS, EnemyKind.FROST_BOSS, EnemyKind.SHADOW_BOSS, EnemyKind.FOREST_GOLEM, EnemyKind.VOLCANO_KING -> {
            val pulse = sin(time * 6f) * 2f
            val shellColor = when (e.kind) {
                EnemyKind.FROST_BOSS -> Color(0xFF0284C7)
                EnemyKind.SHADOW_BOSS -> Color(0xFF4C1D95)
                EnemyKind.FOREST_GOLEM -> Color(0xFF166534)
                EnemyKind.VOLCANO_KING -> Color(0xFF7F1D1D)
                else -> Color(0xFF15803D)
            }
            val bellyColor = when (e.kind) {
                EnemyKind.FROST_BOSS -> Color(0xFFBAE6FD)
                EnemyKind.SHADOW_BOSS -> Color(0xFFF59E0B)
                EnemyKind.FOREST_GOLEM -> Color(0xFF86EFAC)
                EnemyKind.VOLCANO_KING -> Color(0xFFFB923C)
                else -> Color(0xFFFACC15)
            }
            val spikeColor = when (e.kind) {
                EnemyKind.FROST_BOSS -> Color(0xFFE0F2FE)
                EnemyKind.SHADOW_BOSS -> Color(0xFFE9D5FF)
                EnemyKind.FOREST_GOLEM -> Color(0xFF4D7C0F)
                EnemyKind.VOLCANO_KING -> Color(0xFF7C2D12)
                else -> Color(0xFFF8FAFC)
            }
            drawRoundRect(color = shellColor, topLeft = Offset(x, ey + h * 0.12f), size = Size(w, h * 0.88f), cornerRadius = CornerRadius(14f, 14f))
            drawRoundRect(color = bellyColor, topLeft = Offset(x + w * 0.1f, ey + h * 0.35f), size = Size(w * 0.8f, h * 0.45f), cornerRadius = CornerRadius(10f, 10f))
            // Spikes / crown on back
            val spike = Path().apply {
                moveTo(x + w * 0.16f, ey + h * 0.14f)
                lineTo(x + w * 0.32f, ey - 10f + pulse)
                lineTo(x + w * 0.48f, ey + h * 0.14f)
                lineTo(x + w * 0.64f, ey - 10f - pulse)
                lineTo(x + w * 0.84f, ey + h * 0.14f)
            }
            drawPath(spike, spikeColor)
            // Vulcano King: płomienne piórka na głowie
            if (e.kind == EnemyKind.VOLCANO_KING) {
                val flame = Path().apply {
                    moveTo(x + w * 0.3f, ey + h * 0.12f)
                    lineTo(x + w * 0.5f, ey - 14f + sin(time * 10f) * 4f)
                    lineTo(x + w * 0.7f, ey + h * 0.12f)
                }
                drawPath(flame, Color(0xFFF97316))
                drawPath(flame, Color(0xFFFDE047))
            }
            val eyeX = if (e.facingRight) x + w * 0.68f else x + w * 0.26f
            drawCircle(Color(0xFFEF4444), radius = w * 0.09f, center = Offset(eyeX, ey + h * 0.26f))
            drawCircle(Color(0xFFFEF08A), radius = w * 0.045f, center = Offset(eyeX, ey + h * 0.26f))
        }
    }
}

private fun DrawScope.drawHero(p: PlayerEntity, x: Float, y: Float, s: Float, time: Float) {
    if (p.hurtTimer > 0f && ((time * 16f).toInt() % 2 == 0) && !p.bubbled) return

    val w = stretchWidth(p, p.width * s)
    val h = stretchHeight(p, p.height * s)
    val isMilo = p.character == HeroCharacter.MILO
    val capBase = when {
        p.form == PowerForm.FIRE -> Color(0xFFF8FAFC)
        isMilo -> Color(0xFFEF4444)
        else -> Color(0xFF16A34A)
    }
    val overalls = if (p.form == PowerForm.FIRE) Color(0xFFF97316) else Color(0xFF2563EB)

    // Star rainbow aura
    if (p.starTimer > 0f) {
        val auraColor = when ((time * 12f).toInt() % 4) {
            0 -> Color(0xFFFDE047)
            1 -> Color(0xFF38BDF8)
            2 -> Color(0xFFF472B6)
            else -> Color(0xFF4ADE80)
        }
        drawOval(
            color = auraColor.copy(alpha = 0.45f),
            topLeft = Offset(x - 6f, y - 6f),
            size = Size(w + 12f, h + 12f)
        )
    }

    // Super-skok: złota aura i efekt przyspieszenia w górę
    if (p.superJumpTimer > 0f) {
        drawOval(
            color = Color(0xFFA3E635).copy(alpha = 0.35f),
            topLeft = Offset(x - 4f, y - 4f),
            size = Size(w + 8f, h + 8f)
        )
        // Kierujące strzałki w górę
        for (i in 0 until 3) {
            val ax = x + w * (0.2f + i * 0.3f)
            drawLine(Color(0xFFA3E635).copy(alpha = 0.7f), Offset(ax, y - 4f - i * 3f), Offset(ax, y - 10f - i * 3f), strokeWidth = 2f)
        }
    }

    // Poślizg na lodzie: bieły „dym" pośladka za łyżkarzem
    if (p.slideTimer > 0f || (p.wasOnIce && abs(p.vx) > 2f)) {
        for (i in 0 until 3) {
            val sx = x + w * (0.2f + i * 0.25f)
            val sy = y + h * 0.92f
            drawCircle(Color(0xFFE0F2FE).copy(alpha = 0.5f), radius = s * 0.12f, center = Offset(sx, sy))
        }
    }

    val stride = if (abs(p.vx) > 0.3f) sin(time * 16f) * w * 0.14f else 0f
    // Boots
    drawRoundRect(color = Color(0xFF78350F), topLeft = Offset(x + stride, y + h * 0.82f), size = Size(w * 0.44f, h * 0.18f), cornerRadius = CornerRadius(4f, 4f))
    drawRoundRect(color = Color(0xFF78350F), topLeft = Offset(x + w * 0.56f - stride, y + h * 0.82f), size = Size(w * 0.44f, h * 0.18f), cornerRadius = CornerRadius(4f, 4f))
    // Overalls body
    drawRoundRect(color = overalls, topLeft = Offset(x + w * 0.08f, y + h * 0.44f), size = Size(w * 0.84f, h * 0.44f), cornerRadius = CornerRadius(6f, 6f))
    // Shirt sleeves
    drawRect(color = capBase, topLeft = Offset(x + w * 0.04f, y + h * 0.46f), size = Size(w * 0.24f, h * 0.2f))
    drawRect(color = capBase, topLeft = Offset(x + w * 0.72f, y + h * 0.46f), size = Size(w * 0.24f, h * 0.2f))
    // Face
    drawRoundRect(color = Color(0xFFFDE68A), topLeft = Offset(x + w * 0.12f, y + h * 0.18f), size = Size(w * 0.76f, h * 0.30f), cornerRadius = CornerRadius(6f, 6f))
    // Eye
    val eyeX = if (p.facingRight) x + w * 0.64f else x + w * 0.26f
    drawCircle(Color(0xFF0F172A), radius = (w * 0.075f).coerceAtLeast(2f), center = Offset(eyeX, y + h * 0.31f))
    // Cap + visor
    drawRoundRect(color = capBase, topLeft = Offset(x + w * 0.06f, y), size = Size(w * 0.88f, h * 0.22f), cornerRadius = CornerRadius(8f, 8f))
    val visorX = if (p.facingRight) x + w * 0.45f else x - w * 0.08f
    drawRoundRect(color = capBase, topLeft = Offset(visorX, y + h * 0.13f), size = Size(w * 0.63f, h * 0.09f), cornerRadius = CornerRadius(4f, 4f))

    // Znacznik aktywnej broni nad głową
    p.activeWeapon?.let { weapon -> drawWeaponTag(weapon, x + w * 0.5f, y, s, time) }

    // Rescue bubble overlay in Co-op
    if (p.bubbled) {
        drawCircle(
            color = Color(0xFF67E8F9).copy(alpha = 0.28f),
            radius = maxOf(w, h) * 0.75f,
            center = Offset(x + w * 0.5f, y + h * 0.5f)
        )
        drawCircle(
            color = Color(0xFFCFFAFE),
            radius = maxOf(w, h) * 0.75f,
            center = Offset(x + w * 0.5f, y + h * 0.5f),
            style = Stroke(width = 3f)
        )
    }
}
