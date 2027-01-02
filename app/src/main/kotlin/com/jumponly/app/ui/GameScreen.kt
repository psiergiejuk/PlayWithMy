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
    // Virtual stick Y axis (down = drop through platform / enter pipe) and auto-run.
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

    // We send input from the frame loop only when it actually changed — fewer packets and no
    // lost events (LaunchedEffect canceled itself on rapid direction changes).
    val lastSentInputCode = remember { arrayOfNulls<String>(1) }

    // Auto-run from the stick does not exist in 4-button mode — we clear it after switching controls.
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
                    // The guest does not run the game — it eases objects toward the last snapshot position,
                    // so motion looks smooth despite ~40 snapshots per second.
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

                // Smooth camera tracking local hero (frame-rate independent exponential smoothing)
                val targetPlayer = engine.players.firstOrNull { it.id == localPlayerId }
                    ?: engine.players.firstOrNull()
                if (targetPlayer != null) {
                    val desiredCam = targetPlayer.centerX
                    val camK = (1f - kotlin.math.exp(-dt * 7.5f)).coerceIn(0f, 1f)
                    cameraX += (desiredCam - cameraX) * camK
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
                        // Virtual stick (like in PUBG): analog deflection, dead zone, auto-run.
                        VirtualJoystick(
                            sizeDp = 186.dp,
                            knobDp = 76.dp,
                            onVectorChange = { x, y ->
                                // Histereza: wchodzimy w kierunek przy 0.18, wychodzimy przy 0.10 —
                                // the previous 0.02 caused left/right flicker and a packet flood in co-op.
                                leftHeld = if (leftHeld) x < -0.10f else x < -0.18f
                                rightHeld = if (rightHeld) x > 0.10f else x > 0.18f
                                downHeld = y > 0.55f
                                stickRun = kotlin.math.abs(x) > 0.82f
                            }
                        )
                    }

                    com.jumponly.core.ControlScheme.DPAD -> {
                        // Four fixed buttons: ▲ = jump, ▼ = drop through platform / enter pipe.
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

    // Pipes are not marked — the player discovers themselves which leads down (and which loops back underground).

    // Moving platforms
    for (pl in engine.platforms) {
        val sx = (pl.x - camLeft) * tilePx
        val sy = pl.y * tilePx
        val pw = pl.width * tilePx
        val ph = pl.height * tilePx
        // Shadow beneath
        drawOval(color = Color(0xFF000000).copy(alpha = 0.15f), topLeft = Offset(sx, sy + ph), size = Size(pw, ph * 0.3f))
        // Platform body with gradient
        shadedRoundRect(Color(0xFF94A3B8), Offset(sx, sy), Size(pw, ph),
            CornerRadius(ph * 0.35f, ph * 0.35f), lighten(Color(0xFF94A3B8), 0.2f), darken(Color(0xFF94A3B8), 0.3f))
        // Yellow top stripe
        drawRoundRect(
            color = Color(0xFFFDE047),
            topLeft = Offset(sx + 3f, sy + 3f),
            size = Size((pw - 6f).coerceAtLeast(0f), ph * 0.35f),
            cornerRadius = CornerRadius(ph * 0.2f, ph * 0.2f)
        )
        // Bolts
        val boltY = sy + ph * 0.5f
        drawCircle(Color(0xFF475569), radius = ph * 0.08f, center = Offset(sx + pw * 0.15f, boltY))
        drawCircle(Color(0xFF475569), radius = ph * 0.08f, center = Offset(sx + pw * 0.85f, boltY))
    }

    // Underground: slight darkening of the whole world (a clear "you are below" signal)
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
        // Trail (motion streak)
        val dir = if (fb.vx >= 0f) 1f else -1f
        drawOval(
            color = shell.copy(alpha = 0.25f),
            topLeft = Offset(cx - dir * r * 2.0f, cy - r * 0.4f),
            size = Size(r * 2.5f, r * 0.8f)
        )
        // Glow
        glowDisc(Offset(cx, cy), r * 1.5f, shell, 0.4f)
        // Laser beam shape
        if (fb.kind == com.jumponly.core.WeaponKind.LASER && !fb.fromBoss) {
            drawLine(
                color = shell,
                start = Offset(cx - r * 2.4f, cy),
                end = Offset(cx + r * 1.2f, cy),
                strokeWidth = r * 0.9f
            )
            drawLine(
                color = shell.copy(alpha = 0.3f),
                start = Offset(cx - r * 2.4f, cy),
                end = Offset(cx + r * 1.2f, cy),
                strokeWidth = r * 1.5f
            )
        }
        // Fireball body with shading
        shadedCircle(shell, Offset(cx, cy), r, lighten(shell, 0.3f), darken(shell, 0.35f))
        // Core
        drawCircle(color = Color(0xFFFEF08A), radius = r * 0.55f, center = Offset(cx, cy))
        // Specular
        highlightDot(cx - r * 0.25f, cy - r * 0.25f, r * 0.2f, r * 0.15f, 0.7f)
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

    // Sun / moon glow for sky-type themes
    if (theme == LevelTheme.MEADOW || theme == LevelTheme.SKY || theme == LevelTheme.VALLEY ||
        theme == LevelTheme.DESERT
    ) {
        val sunX = size.width * 0.80f
        val sunY = size.height * 0.16f
        val sunColor = if (theme == LevelTheme.VALLEY || theme == LevelTheme.DESERT) {
            Color(0xFFFDE047)
        } else {
            Color(0xFFFEF08A)
        }
        // Outer glow
        drawCircle(color = sunColor.copy(alpha = 0.12f), radius = 60f, center = Offset(sunX, sunY))
        drawCircle(color = sunColor.copy(alpha = 0.2f), radius = 40f, center = Offset(sunX, sunY))
        // Sun disc
        shadedCircle(sunColor, Offset(sunX, sunY), 22f, Color(0xFFFFFFFF), Color(0xFFFBBF24))
        // Rays
        for (i in 0 until 8) {
            val ang = (i * Math.PI / 4) + time * 0.1f
            val r1 = 28f
            val r2 = 38f
            drawLine(
                sunColor.copy(alpha = 0.15f),
                Offset(sunX + (r1 * Math.cos(ang)).toFloat(), sunY + (r1 * Math.sin(ang)).toFloat()),
                Offset(sunX + (r2 * Math.cos(ang)).toFloat(), sunY + (r2 * Math.sin(ang)).toFloat()),
                strokeWidth = 2f
            )
        }
    }

    if (theme == LevelTheme.MEADOW || theme == LevelTheme.SKY || theme == LevelTheme.VALLEY ||
        theme == LevelTheme.FOREST || theme == LevelTheme.ICE || theme == LevelTheme.DESERT
    ) {
        // Far clouds (slowest parallax)
        val cloudAlpha = when (theme) {
            LevelTheme.VALLEY, LevelTheme.DESERT -> 0.45f
            LevelTheme.FOREST -> 0.35f
            else -> 0.75f
        }
        for (i in 0..6) {
            val cx = ((i * 400f - camLeft * 12f) % (size.width + 440f) + (size.width + 440f)) % (size.width + 440f) - 140f
            val cy = size.height * (0.10f + (i % 3) * 0.07f)
            drawOval(Color.White.copy(alpha = cloudAlpha * 0.6f), Offset(cx - 30f, cy - 12f), Size(60f, 30f))
            drawOval(Color.White.copy(alpha = cloudAlpha * 0.8f), Offset(cx, cy - 16f), Size(70f, 36f))
            drawOval(Color.White.copy(alpha = cloudAlpha * 0.6f), Offset(cx + 30f, cy - 10f), Size(50f, 26f))
        }
        // Near clouds (faster parallax)
        val nearAlpha = cloudAlpha * 0.9f
        for (i in 0..5) {
            val cx = ((i * 320f - camLeft * 22f) % (size.width + 360f) + (size.width + 360f)) % (size.width + 360f) - 100f
            val cy = size.height * (0.18f + (i % 2) * 0.10f)
            drawCircle(Color.White.copy(alpha = nearAlpha), radius = 26f, center = Offset(cx, cy))
            drawCircle(Color.White.copy(alpha = nearAlpha), radius = 34f, center = Offset(cx + 28f, cy - 8f))
            drawCircle(Color.White.copy(alpha = nearAlpha), radius = 24f, center = Offset(cx + 58f, cy))
            // Cloud shadow
            drawOval(Color(0xFF94A3B8).copy(alpha = nearAlpha * 0.2f), Offset(cx, cy + 10f), Size(100f, 12f))
        }
        // Far hills layer
        val hillFar = when (theme) {
            LevelTheme.VALLEY -> Color(0xFFB45309).copy(alpha = 0.30f)
            LevelTheme.SKY -> Color.White.copy(alpha = 0.30f)
            LevelTheme.FOREST -> Color(0xFF047857).copy(alpha = 0.40f)
            LevelTheme.ICE -> Color(0xFF7DD3FC).copy(alpha = 0.35f)
            LevelTheme.DESERT -> Color(0xFFD97706).copy(alpha = 0.35f)
            else -> Color(0xFF16A34A).copy(alpha = 0.40f)
        }
        for (i in 0..5) {
            val hx = ((i * 420f - camLeft * 18f) % (size.width + 480f) + (size.width + 480f)) % (size.width + 480f) - 200f
            drawOval(color = hillFar, topLeft = Offset(hx, size.height * 0.62f), size = Size(360f, 240f))
        }
        // Near hills layer
        val hillColor = when (theme) {
            LevelTheme.VALLEY -> Color(0xFFB45309).copy(alpha = 0.50f)
            LevelTheme.SKY -> Color.White.copy(alpha = 0.50f)
            LevelTheme.FOREST -> Color(0xFF047857).copy(alpha = 0.60f)
            LevelTheme.ICE -> Color(0xFF7DD3FC).copy(alpha = 0.55f)
            LevelTheme.DESERT -> Color(0xFFD97706).copy(alpha = 0.52f)
            else -> Color(0xFF16A34A).copy(alpha = 0.60f)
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
            // Glow halo
            drawCircle(
                color = accent.copy(alpha = 0.12f * flicker),
                radius = 70f * flicker,
                center = Offset(x, y)
            )
            drawCircle(
                color = accent.copy(alpha = 0.16f * flicker),
                radius = 52f * flicker,
                center = Offset(x, y)
            )
            // Crystal core
            drawCircle(
                color = accent.copy(alpha = 0.5f * flicker),
                radius = 8f,
                center = Offset(x, y)
            )
            // Specular on crystal
            highlightDot(x - 3f, y - 3f, 3f, 2f, 0.7f * flicker)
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
            // Soil body with gradient
            shadedRect(body, Offset(x, y), Size(s + 0.5f, s + 0.5f),
                lighten(body, 0.15f), darken(body, 0.35f))
            // Grass top with gradient
            shadedRect(grass, Offset(x, y), Size(s + 0.5f, s * 0.24f),
                lighten(grass, 0.2f), darken(grass, 0.2f))
            // Grass blades
            val bladeX1 = x + s * 0.15f
            val bladeX2 = x + s * 0.55f
            val bladeX3 = x + s * 0.85f
            drawLine(grass, Offset(bladeX1, y + s * 0.24f), Offset(bladeX1, y + s * 0.10f), strokeWidth = 1.5f)
            drawLine(grass, Offset(bladeX2, y + s * 0.24f), Offset(bladeX2 - 2f, y + s * 0.08f), strokeWidth = 1.5f)
            drawLine(grass, Offset(bladeX3, y + s * 0.24f), Offset(bladeX3, y + s * 0.12f), strokeWidth = 1.5f)
            // Subsurface line
            drawRect(color = Color(0xFF451A03).copy(alpha = 0.35f), topLeft = Offset(x, y + s * 0.55f), size = Size(s, 2f))
            // Texture dots
            drawCircle(darken(body, 0.2f).copy(alpha = 0.4f), radius = 1.5f, center = Offset(x + s * 0.3f, y + s * 0.7f))
            drawCircle(darken(body, 0.2f).copy(alpha = 0.4f), radius = 1.5f, center = Offset(x + s * 0.7f, y + s * 0.8f))
        }
        TileType.BRICK -> {
            val brickC = Color(0xFFB45309)
            shadedRect(brickC, Offset(x, y), Size(s, s), lighten(brickC, 0.2f), darken(brickC, 0.35f))
            // Mortar lines
            val mortar = Color(0xFF451A03)
            drawLine(mortar, Offset(x, y + s * 0.5f), Offset(x + s, y + s * 0.5f), strokeWidth = 2f)
            drawLine(mortar, Offset(x + s * 0.5f, y), Offset(x + s * 0.5f, y + s * 0.5f), strokeWidth = 2f)
            drawLine(mortar, Offset(x + s * 0.25f, y + s * 0.5f), Offset(x + s * 0.25f, y + s), strokeWidth = 2f)
            drawLine(mortar, Offset(x + s * 0.75f, y + s * 0.5f), Offset(x + s * 0.75f, y + s), strokeWidth = 2f)
            // Brick highlight
            drawRect(color = Color(0xFFFDE68A).copy(alpha = 0.35f), topLeft = Offset(x + 2f, y + 2f), size = Size(s - 4f, s * 0.16f))
            // Outline
            drawRect(color = mortar, topLeft = Offset(x, y), size = Size(s, s), style = Stroke(width = 1.5f))
        }
        TileType.ICE -> {
            // Icy ground: transparent, glistening surface with a sliding effect.
            shadedRect(Color(0xFF7DD3FC).copy(alpha = 0.85f), Offset(x, y), Size(s + 0.5f, s + 0.5f),
                Color(0xFFE0F2FE).copy(alpha = 0.85f), Color(0xFF0EA5E9).copy(alpha = 0.7f))
            // Top sheen
            drawRect(color = Color(0xFFE0F2FE).copy(alpha = 0.55f), topLeft = Offset(x + 1f, y + 1f), size = Size(s - 2f, s * 0.3f))
            // Ice cracks
            drawLine(Color(0xFFBAE6FD).copy(alpha = 0.5f), Offset(x + s * 0.2f, y + s * 0.5f), Offset(x + s * 0.8f, y + s * 0.7f), strokeWidth = 1.5f)
            drawLine(Color(0xFFBAE6FD).copy(alpha = 0.4f), Offset(x + s * 0.4f, y + s * 0.65f), Offset(x + s * 0.9f, y + s * 0.9f), strokeWidth = 1.5f)
            // Specular glint
            highlightDot(x + s * 0.3f, y + s * 0.15f, s * 0.08f, s * 0.04f, 0.6f)
        }
        TileType.QUESTION_COIN, TileType.QUESTION_POWER, TileType.QUESTION_STAR, TileType.QUESTION_ONEUP -> {
            val shimmer = (sin(time * 5f) * 0.12f + 0.88f).coerceIn(0.75f, 1f)
            val baseColor = when (tile) {
                TileType.QUESTION_ONEUP -> Color(0xFF22C55E)
                TileType.QUESTION_STAR -> Color(0xFFFB923C)
                else -> Color(0xFFF59E0B)
            }
            // Glow
            glowDisc(Offset(x + s * 0.5f, y + s * 0.5f), s * 0.40f, baseColor, 0.15f * shimmer)
            // Block with gradient
            shadedRoundRect(baseColor.copy(alpha = shimmer), Offset(x + 1f, y + 1f), Size(s - 2f, s - 2f),
                CornerRadius(4f, 4f), lighten(baseColor, 0.3f), darken(baseColor, 0.35f))
            // Outline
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
            shadedRect(Color(0xFF78716C), Offset(x + 1f, y + 1f), Size(s - 2f, s - 2f),
                Color(0xFFA8A29E), Color(0xFF44403C))
            drawRect(color = Color(0xFF292524), topLeft = Offset(x + 1f, y + 1f), size = Size(s - 2f, s - 2f), style = Stroke(width = 2f))
        }
        TileType.PIPE_TL, TileType.PIPE_TR, TileType.PIPE_BL, TileType.PIPE_BR -> {
            val isTop = tile == TileType.PIPE_TL || tile == TileType.PIPE_TR
            val isLeft = tile == TileType.PIPE_TL || tile == TileType.PIPE_BL
            // Pipe body with gradient
            shadedRect(Color(0xFF15803D), Offset(x, y), Size(s + 0.5f, s + 0.5f),
                Color(0xFF4ADE80), Color(0xFF052E16))
            // Highlight strip
            if (isLeft) {
                drawRect(color = Color(0xFF4ADE80).copy(alpha = 0.65f), topLeft = Offset(x + s * 0.16f, y), size = Size(s * 0.24f, s))
            }
            // Top lip
            if (isTop) {
                shadedRect(Color(0xFF22C55E), Offset(x - if (isLeft) 3f else 0f, y), Size(s + 3f, s * 0.42f),
                    Color(0xFF4ADE80), Color(0xFF15803D))
                drawRect(color = Color(0xFF052E16), topLeft = Offset(x - if (isLeft) 3f else 0f, y), size = Size(s + 3f, s * 0.42f), style = Stroke(width = 2f))
            }
            // Outline
            drawRect(color = Color(0xFF052E16), topLeft = Offset(x, y), size = Size(s, s), style = Stroke(width = 1.5f))
        }
        TileType.CLOUD_PLATFORM -> {
            shadedRoundRect(Color(0xFFF8FAFC), Offset(x, y), Size(s + 1f, s * 0.5f),
                CornerRadius(s * 0.25f, s * 0.25f), Color.White, Color(0xFFCBD5E1))
            shadedRoundRect(Color(0xFFCBD5E1), Offset(x, y + s * 0.28f), Size(s + 1f, s * 0.2f),
                CornerRadius(s * 0.15f, s * 0.15f), Color(0xFFE2E8F0), Color(0xFF94A3B8))
            // Puff bumps
            drawCircle(Color(0xFFF8FAFC), radius = s * 0.18f, center = Offset(x + s * 0.15f, y + s * 0.15f))
            drawCircle(Color(0xFFF8FAFC), radius = s * 0.15f, center = Offset(x + s * 0.85f, y + s * 0.15f))
        }
        TileType.COOP_PLATFORM -> {
            val shimmer = (sin(time * 4.5f) * 0.12f + 0.88f).coerceIn(0.75f, 1f)
            shadedRoundRect(Color(0xFF0EA5E9).copy(alpha = shimmer), Offset(x, y), Size(s + 1f, s * 0.52f),
                CornerRadius(s * 0.22f, s * 0.22f), lighten(Color(0xFF0EA5E9), 0.3f), darken(Color(0xFF0EA5E9), 0.3f))
            drawRoundRect(color = Color(0xFFFACC15), topLeft = Offset(x + 2f, y + 2f), size = Size((s - 3f).coerceAtLeast(0f), s * 0.15f), cornerRadius = CornerRadius(s * 0.12f, s * 0.12f))
            drawRoundRect(color = Color(0xFF0369A1), topLeft = Offset(x, y), size = Size(s + 1f, s * 0.52f),
                cornerRadius = CornerRadius(s * 0.22f, s * 0.22f), style = Stroke(width = 1.8f))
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
            shadedRect(stone, Offset(x, y), Size(s + 0.5f, s + 0.5f),
                lighten(stone, 0.2f), darken(stone, 0.35f))
            // Block pattern
            drawLine(darken(stone, 0.25f).copy(alpha = 0.5f), Offset(x + s * 0.5f, y), Offset(x + s * 0.5f, y + s * 0.5f), strokeWidth = 1.5f)
            drawLine(darken(stone, 0.25f).copy(alpha = 0.5f), Offset(x, y + s * 0.5f), Offset(x + s * 0.5f, y + s * 0.5f), strokeWidth = 1.5f)
            drawLine(darken(stone, 0.25f).copy(alpha = 0.5f), Offset(x + s * 0.25f, y + s * 0.5f), Offset(x + s * 0.25f, y + s), strokeWidth = 1.5f)
            drawLine(darken(stone, 0.25f).copy(alpha = 0.5f), Offset(x + s * 0.75f, y + s * 0.5f), Offset(x + s * 0.75f, y + s), strokeWidth = 1.5f)
            drawRect(color = Color(0xFF1E293B), topLeft = Offset(x, y), size = Size(s, s), style = Stroke(width = 1.5f))
        }
        TileType.BRIDGE -> {
            shadedRect(Color(0xFFB45309), Offset(x, y + s * 0.15f), Size(s + 0.5f, s * 0.45f),
                Color(0xFFFDE68A), Color(0xFF92400E))
            drawRect(color = Color(0xFFFDE68A), topLeft = Offset(x, y + s * 0.15f), size = Size(s, s * 0.12f))
            drawLine(Color(0xFF451A03), Offset(x + s * 0.5f, y + s * 0.15f), Offset(x + s * 0.5f, y + s * 0.6f), strokeWidth = 2f)
            // Plank lines
            drawLine(Color(0xFF451A03).copy(alpha = 0.4f), Offset(x, y + s * 0.35f), Offset(x + s, y + s * 0.35f), strokeWidth = 1.5f)
        }
        TileType.SPRING -> {
            // Coiled trampoline bounce pad
            shadedRect(Color(0xFF38BDF8), Offset(x + s * 0.08f, y + s * 0.15f), Size(s * 0.84f, s * 0.24f),
                Color(0xFF7DD3FC), Color(0xFF0EA5E9))
            drawLine(Color(0xFFE2E8F0), Offset(x + s * 0.25f, y + s * 0.39f), Offset(x + s * 0.75f, y + s * 0.68f), strokeWidth = 4f)
            drawLine(Color(0xFFE2E8F0), Offset(x + s * 0.75f, y + s * 0.68f), Offset(x + s * 0.25f, y + s * 0.92f), strokeWidth = 4f)
            shadedRect(Color(0xFF334155), Offset(x + s * 0.1f, y + s * 0.82f), Size(s * 0.8f, s * 0.18f),
                Color(0xFF475569), Color(0xFF1E293B))
        }
        TileType.LAVA -> {
            val wave = sin(time * 4f + x * 0.05f) * s * 0.08f
            shadedRect(Color(0xFFDC2626), Offset(x, y + wave), Size(s + 1f, s - wave + 2f),
                Color(0xFFEF4444), Color(0xFF7F1D1D))
            shadedRect(Color(0xFFF97316), Offset(x, y + wave), Size(s + 1f, s * 0.28f),
                Color(0xFFFBBF24), Color(0xFFDC2626))
            shadedRect(Color(0xFFFDE047), Offset(x, y + wave), Size(s + 1f, s * 0.09f),
                Color(0xFFFEF08A), Color(0xFFF97316))
            // Bubbles
            val bub = (time * 2f + x * 0.1f) % 1f
            drawCircle(Color(0xFFFDE047).copy(alpha = 0.6f * (1f - bub)), radius = s * 0.05f, center = Offset(x + s * 0.3f, y + s * 0.5f - bub * s * 0.3f))
            drawCircle(Color(0xFFFDE047).copy(alpha = 0.5f * (1f - bub)), radius = s * 0.04f, center = Offset(x + s * 0.7f, y + s * 0.6f - bub * s * 0.25f))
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
            // Highlight
            val hl = Path().apply {
                moveTo(x + s * 0.25f, y + s * 0.25f)
                lineTo(x + s * 0.32f, y + s * 0.5f)
            }
            drawPath(hl, Color.White.copy(alpha = 0.4f), style = Stroke(width = 1.5f))
        }
        TileType.FLAGPOLE -> {
            shadedRect(Color(0xFFE2E8F0), Offset(x + s * 0.44f, y), Size(s * 0.14f, s),
                Color(0xFFF8FAFC), Color(0xFF94A3B8))
            drawRect(color = Color(0xFF64748B), topLeft = Offset(x + s * 0.44f, y), size = Size(s * 0.14f, s), style = Stroke(width = 1f))
        }
        TileType.FLAG_TOP -> {
            shadedRect(Color(0xFFE2E8F0), Offset(x + s * 0.44f, y + s * 0.3f), Size(s * 0.14f, s * 0.7f),
                Color(0xFFF8FAFC), Color(0xFF94A3B8))
            shadedCircle(Color(0xFFFACC15), Offset(x + s * 0.51f, y + s * 0.24f), s * 0.22f,
                Color(0xFFFEF08A), Color(0xFFB45309))
            val flag = Path().apply {
                moveTo(x + s * 0.56f, y + s * 0.32f)
                lineTo(x + s * 1.45f, y + s * 0.58f + sin(time * 6f) * 3f)
                lineTo(x + s * 0.56f, y + s * 0.88f)
                close()
            }
            drawPath(flag, Color(0xFF16A34A))
            drawPath(flag, OUTLINE, style = Stroke(width = 1.5f))
        }
        TileType.AXE -> {
            val bob = sin(time * 5f) * s * 0.08f
            shadedRect(Color(0xFF92400E), Offset(x + s * 0.42f, y + s * 0.2f + bob), Size(s * 0.16f, s * 0.7f),
                Color(0xFFB45309), Color(0xFF451A03))
            shadedOval(Color(0xFFFACC15), Offset(x + s * 0.12f, y + s * 0.1f + bob), Size(s * 0.52f, s * 0.48f),
                Color(0xFFFEF08A), Color(0xFFB45309))
            drawOval(color = Color(0xFF78350F), topLeft = Offset(x + s * 0.12f, y + s * 0.1f + bob), size = Size(s * 0.52f, s * 0.48f), style = Stroke(width = 2f))
            // Handle highlight
            drawLine(Color(0xFFB45309), Offset(x + s * 0.44f, y + s * 0.25f + bob), Offset(x + s * 0.44f, y + s * 0.85f + bob), strokeWidth = 1.5f)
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
            val cy = y + s * 0.39f
            // Glow
            glowDisc(Offset(cx, cy), s * 0.35f, Color(0xFFFACC15), 0.25f * pulse)
            // Coin body with shading
            shadedOval(Color(0xFFFACC15), Offset(cx - w / 2f, y + s * 0.08f), Size(w, s * 0.62f),
                Color(0xFFFEF08A), Color(0xFFCA8A04))
            // Coin inner ring
            drawOval(Color(0xFFCA8A04).copy(alpha = 0.4f), Offset(cx - w * 0.35f, y + s * 0.18f), Size(w * 0.70f, s * 0.44f))
            // Specular highlight
            highlightDot(cx - w * 0.15f, y + s * 0.22f, w * 0.12f, s * 0.10f, 0.7f)
        }
        ItemKind.MUSHROOM, ItemKind.ONE_UP -> {
            val capC = if (item.kind == ItemKind.ONE_UP) Color(0xFF22C55E) else Color(0xFFEF4444)
            val capD = darken(capC, 0.3f)
            // Stem
            shadedRoundRect(Color(0xFFFEF3C7), Offset(x + s * 0.22f, y + s * 0.44f),
                Size(s * 0.36f, s * 0.36f), CornerRadius(6f, 6f),
                Color(0xFFFEF3C7), Color(0xFFD97706))
            // Cap with shading
            shadedOval(capC, Offset(x + s * 0.02f, y + s * 0.04f), Size(s * 0.76f, s * 0.46f),
                lighten(capC, 0.3f), capD)
            // Cap spots
            drawCircle(Color.White, radius = s * 0.10f, center = Offset(x + s * 0.28f, y + s * 0.24f))
            drawCircle(Color.White, radius = s * 0.09f, center = Offset(x + s * 0.54f, y + s * 0.22f))
            drawCircle(Color.White, radius = s * 0.07f, center = Offset(x + s * 0.42f, y + s * 0.16f))
        }
        ItemKind.FIRE_ORB -> {
            val cx = x + s * 0.36f
            val cy = y + s * 0.36f
            // Fiery glow
            glowDisc(Offset(cx, cy), s * 0.40f, Color(0xFFF97316), 0.5f + sin(time * 8f + item.id) * 0.15f)
            // Orb body
            shadedCircle(Color(0xFFF97316), Offset(cx, cy), s * 0.32f,
                Color(0xFFFDE047), Color(0xFFDC2626))
            // Core
            drawCircle(Color(0xFFFEF08A), radius = s * 0.14f, center = Offset(cx, cy))
            highlightDot(cx - s * 0.10f, cy - s * 0.10f, s * 0.08f, s * 0.06f, 0.8f)
        }
        ItemKind.WEAPON_SPREAD, ItemKind.WEAPON_LASER, ItemKind.WEAPON_RAPID, ItemKind.WEAPON_MEGA -> {
            val body = when (item.kind) {
                ItemKind.WEAPON_SPREAD -> Color(0xFFA3E635)
                ItemKind.WEAPON_LASER -> Color(0xFF67E8F9)
                ItemKind.WEAPON_RAPID -> Color(0xFFF472B6)
                else -> Color(0xFFFB7185)
            }
            val pulse = 0.85f + abs(sin(time * 4f + item.id)) * 0.15f
            val r = s * 0.34f * pulse
            val cx = x + s * 0.36f
            val cy = y + s * 0.36f
            // Glow
            glowDisc(Offset(cx, cy), r * 1.3f, body, 0.3f * pulse)
            // Dark backing circle
            drawCircle(color = Color(0xFF0F172A).copy(alpha = 0.55f), radius = r, center = Offset(cx, cy))
            // Ring with outline
            drawCircle(color = body, radius = r, center = Offset(cx, cy), style = Stroke(width = 3f))
            // Inner glow
            drawCircle(color = body.copy(alpha = 0.35f), radius = r * 0.6f, center = Offset(cx, cy))
            // Direction bar
            drawLine(body, Offset(cx - r * 0.4f, cy + r * 0.55f), Offset(cx + r * 0.4f, cy + r * 0.55f),
                strokeWidth = 3f)
            // Specular
            highlightDot(cx - r * 0.3f, cy - r * 0.3f, r * 0.2f, r * 0.15f, 0.6f)
        }
        ItemKind.SUPER_JUMP -> {
            val pulse = 0.85f + abs(sin(time * 5f + item.id)) * 0.15f
            val cx = x + s * 0.36f
            val cy = y + s * 0.4f
            // Glow
            glowDisc(Offset(cx, cy), s * 0.35f, Color(0xFFA3E635), 0.35f * pulse)
            // Ring
            drawCircle(color = Color(0xFFA3E635).copy(alpha = pulse), radius = s * 0.3f, center = Offset(cx, cy),
                style = Stroke(width = 2.5f))
            // Minus sign through a circle (super jump up)
            drawLine(Color.White, Offset(cx - s * 0.12f, cy), Offset(cx + s * 0.12f, cy),
                strokeWidth = 3f)
            drawLine(Color.White, Offset(cx, cy - s * 0.12f), Offset(cx, cy + s * 0.12f),
                strokeWidth = 3f)
        }
        ItemKind.STAR -> {
            val hueColor = if (((time * 10f).toInt() % 2) == 0) Color(0xFFFDE047) else Color(0xFFF97316)
            val cx = x + s * 0.36f
            val cy = y + s * 0.36f
            // Glow
            glowDisc(Offset(cx, cy), s * 0.40f, hueColor, 0.4f)
            // Star
            drawPath(starPath(cx, cy, s * 0.34f, s * 0.14f, -20f + (time * 100f).toInt() % 360),
                hueColor)
            drawPath(starPath(cx, cy, s * 0.34f, s * 0.14f, -20f + (time * 100f).toInt() % 360),
                OUTLINE, style = Stroke(width = 1.5f))
            // Eyes
            drawCircle(Color(0xFF0F172A), radius = s * 0.05f, center = Offset(cx - s * 0.08f, cy - s * 0.04f))
            drawCircle(Color(0xFF0F172A), radius = s * 0.05f, center = Offset(cx + s * 0.08f, cy - s * 0.04f))
        }
    }
}

private fun DrawScope.drawEnemy(e: EnemyEntity, x: Float, y: Float, s: Float, time: Float) {
    val w = e.width * s
    val h = if (e.squashTimer > 0f) e.height * s * 0.38f else e.height * s
    val ey = y + (e.height * s - h)

    // Ground contact shadow
    contactShadow(x + w * 0.5f, ey + h, w * 0.8f, 0.22f)

    when (e.kind) {
        EnemyKind.SHROOMLING -> {
            val bodyC = Color(0xFF92400E)
            shadedOval(bodyC, Offset(x, ey), Size(w, h * 0.68f),
                lighten(bodyC, 0.25f), darken(bodyC, 0.3f))
            // White belly
            shadedRoundRect(Color(0xFFFDE68A), Offset(x + w * 0.22f, ey + h * 0.56f),
                Size(w * 0.56f, h * 0.32f), CornerRadius(4f, 4f),
                Color(0xFFFEF3C7), Color(0xFFD97706))
            // Eyes
            drawCircle(Color.White, radius = w * 0.1f, center = Offset(x + w * 0.36f, ey + h * 0.34f))
            drawCircle(Color.White, radius = w * 0.1f, center = Offset(x + w * 0.64f, ey + h * 0.34f))
            drawCircle(Color.Black, radius = w * 0.05f, center = Offset(x + w * 0.36f, ey + h * 0.36f))
            drawCircle(Color.Black, radius = w * 0.05f, center = Offset(x + w * 0.64f, ey + h * 0.36f))
        }
        EnemyKind.SHELLBACK -> {
            val shellC = Color(0xFF16A34A)
            val shellD = darken(shellC, 0.3f)
            val off = if (e.inShell) 0f else h * 0.18f
            val shellH = if (e.inShell) h else h * 0.65f
            shadedOval(shellC, Offset(x, ey + off), Size(w, shellH), lighten(shellC, 0.25f), shellD)
            // Shell pattern rings
            if (!e.inShell) {
                drawOval(shellD.copy(alpha = 0.5f), Offset(x + w * 0.15f, ey + off + h * 0.05f), Size(w * 0.70f, shellH * 0.75f))
            }
            if (!e.inShell) {
                val headX = if (e.facingRight) x + w * 0.66f else x + w * 0.04f
                shadedCircle(Color(0xFFFEF08A), Offset(headX + w * 0.15f, ey + h * 0.28f), w * 0.2f,
                    Color(0xFFFEF3C7), Color(0xFFD97706))
                drawCircle(Color.Black, radius = w * 0.05f, center = Offset(headX + w * 0.18f, ey + h * 0.25f))
            }
        }
        EnemyKind.HOPPER -> {
            val bodyC = Color(0xFF06B6D4)
            shadedRoundRect(bodyC, Offset(x, ey), Size(w, h), CornerRadius(w * 0.35f, w * 0.35f),
                lighten(bodyC, 0.25f), darken(bodyC, 0.3f))
            // Feet
            drawOval(darken(bodyC, 0.2f), Offset(x + w * 0.15f, ey + h * 0.88f), Size(w * 0.25f, h * 0.12f))
            drawOval(darken(bodyC, 0.2f), Offset(x + w * 0.60f, ey + h * 0.88f), Size(w * 0.25f, h * 0.12f))
            // Eyes
            drawCircle(Color.White, radius = w * 0.12f, center = Offset(x + w * 0.32f, ey + h * 0.32f))
            drawCircle(Color.White, radius = w * 0.12f, center = Offset(x + w * 0.68f, ey + h * 0.32f))
            drawCircle(Color.Black, radius = w * 0.06f, center = Offset(x + w * 0.32f, ey + h * 0.32f))
            drawCircle(Color.Black, radius = w * 0.06f, center = Offset(x + w * 0.68f, ey + h * 0.32f))
        }
        EnemyKind.SPIKY -> {
            // Armored red-purple spiky beetle (cannot be stomped!)
            val bodyC = Color(0xFFB91C1C)
            shadedOval(bodyC, Offset(x, ey + h * 0.26f), Size(w, h * 0.72f),
                lighten(bodyC, 0.25f), darken(bodyC, 0.35f))
            // Spikes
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
            drawPath(spikes, OUTLINE, style = Stroke(width = 1.5f))
            // Shell plates
            drawOval(darken(bodyC, 0.25f).copy(alpha = 0.5f), Offset(x + w * 0.20f, ey + h * 0.40f), Size(w * 0.60f, h * 0.30f))
            // Eye
            val eyeX = if (e.facingRight) x + w * 0.72f else x + w * 0.28f
            shadedCircle(Color(0xFFFEF08A), Offset(eyeX, ey + h * 0.62f), w * 0.10f,
                Color(0xFFFEF3C7), Color(0xFFD97706))
            drawCircle(Color.Black, radius = w * 0.05f, center = Offset(eyeX, ey + h * 0.62f))
        }
        EnemyKind.FLIER -> {
            // Winged sky bat / beetle with flapping wings
            val flap = sin(time * 16f + e.id) * h * 0.26f
            val wingC = Color(0xFFC084FC)
            val wingD = darken(wingC, 0.25f)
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
            drawPath(leftWing, wingC)
            drawPath(leftWing, wingD, style = Stroke(width = 1.5f))
            drawPath(rightWing, wingC)
            drawPath(rightWing, wingD, style = Stroke(width = 1.5f))
            // Body
            val bodyC = Color(0xFF7E22CE)
            shadedOval(bodyC, Offset(x + w * 0.12f, ey + h * 0.18f), Size(w * 0.76f, h * 0.66f),
                lighten(bodyC, 0.25f), darken(bodyC, 0.3f))
            // Eyes
            drawCircle(Color.White, radius = w * 0.10f, center = Offset(x + w * 0.36f, ey + h * 0.44f))
            drawCircle(Color.White, radius = w * 0.10f, center = Offset(x + w * 0.64f, ey + h * 0.44f))
            drawCircle(Color.Black, radius = w * 0.05f, center = Offset(x + w * 0.36f, ey + h * 0.44f))
            drawCircle(Color.Black, radius = w * 0.05f, center = Offset(x + w * 0.64f, ey + h * 0.44f))
        }
        EnemyKind.SHOOTER -> {
            // Ember turret golem
            val baseC = Color(0xFF334155)
            shadedRoundRect(baseC, Offset(x + w * 0.08f, ey + h * 0.22f), Size(w * 0.84f, h * 0.78f),
                CornerRadius(10f, 10f), lighten(baseC, 0.2f), darken(baseC, 0.35f))
            // Emitter
            val emC = Color(0xFFF97316)
            shadedRoundRect(emC, Offset(x + w * 0.20f, ey + h * 0.06f), Size(w * 0.60f, h * 0.24f),
                CornerRadius(6f, 6f), lighten(emC, 0.3f), darken(emC, 0.3f))
            // Glow in the emitter
            glowDisc(Offset(x + w * 0.5f, ey + h * 0.18f), w * 0.25f, emC, 0.4f)
            // Nozzle
            val nozzleX = if (e.facingRight) x + w * 0.78f else x - w * 0.08f
            shadedRoundRect(Color(0xFF0F172A), Offset(nozzleX, ey + h * 0.38f), Size(w * 0.30f, h * 0.24f),
                CornerRadius(4f, 4f), Color(0xFF334155), Color(0xFF020617))
            // Core eye
            shadedCircle(Color(0xFFFDE047), Offset(x + w * 0.5f, ey + h * 0.52f), w * 0.11f,
                Color(0xFFFEF3C7), Color(0xFFB45309))
        }
        EnemyKind.SLIDERR -> {
            // Ice slider: rough, green-icy skin with a tail sliding over ice.
            val bodyC = Color(0xFF0E7490)
            shadedRoundRect(bodyC, Offset(x, ey + h * 0.20f), Size(w, h * 0.80f),
                CornerRadius(w * 0.3f, w * 0.3f), lighten(bodyC, 0.3f), darken(bodyC, 0.35f))
            // Icy plate
            drawRoundRect(Color(0xFF67E8F9).copy(alpha = 0.5f), Offset(x + w * 0.10f, ey + h * 0.30f),
                Size(w * 0.80f, h * 0.30f), CornerRadius(w * 0.2f, w * 0.2f))
            // Eye
            val eyeX = if (e.facingRight) x + w * 0.66f else x + w * 0.20f
            shadedCircle(Color.White, Offset(eyeX, ey + h * 0.40f), w * 0.10f,
                Color.White, Color(0xFF94A3B8))
            drawCircle(Color.Black, radius = w * 0.05f, center = Offset(eyeX, ey + h * 0.40f))
            // Slide tail
            drawLine(darken(bodyC, 0.2f), Offset(if (e.facingRight) x else x + w, ey + h * 0.70f),
                Offset(if (e.facingRight) x - w * 0.3f else x + w * 1.3f, ey + h * 0.85f),
                strokeWidth = 3f)
        }
        EnemyKind.SKYRAID -> {
            // Flying island-head: an island with a cloudy body and eyes.
            val flap = sin(time * 8f + e.id) * h * 0.1f
            val rockC = Color(0xFF475569)
            shadedRoundRect(rockC, Offset(x, ey + h * 0.30f), Size(w, h * 0.55f),
                CornerRadius(w * 0.25f, w * 0.25f), lighten(rockC, 0.2f), darken(rockC, 0.35f))
            // Rocky top
            shadedRoundRect(Color(0xFF94A3B8), Offset(x + w * 0.10f, ey + h * 0.40f),
                Size(w * 0.80f, h * 0.25f), CornerRadius(w * 0.15f, w * 0.15f),
                Color(0xFFCBD5E1), Color(0xFF475569))
            // Small cloud puffs
            drawOval(Color(0xFFF1F5F9), Offset(x - w * 0.10f, ey + h * 0.75f + flap), Size(w * 0.40f, h * 0.18f))
            drawOval(Color(0xFFCBD5E1), Offset(x + w * 0.70f, ey + h * 0.75f - flap), Size(w * 0.40f, h * 0.18f))
            // Eyes
            val eyeX = if (e.facingRight) x + w * 0.66f else x + w * 0.20f
            shadedCircle(Color(0xFFEF4444), Offset(eyeX, ey + h * 0.42f), w * 0.09f,
                Color(0xFFF87171), Color(0xFF7F1D1D))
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
            // Body with shading
            shadedRoundRect(shellColor, Offset(x, ey + h * 0.12f), Size(w, h * 0.88f),
                CornerRadius(14f, 14f), lighten(shellColor, 0.25f), darken(shellColor, 0.35f))
            // Belly
            shadedRoundRect(bellyColor, Offset(x + w * 0.10f, ey + h * 0.35f),
                Size(w * 0.80f, h * 0.45f), CornerRadius(10f, 10f),
                lighten(bellyColor, 0.25f), darken(bellyColor, 0.3f))
            // Spikes / crown on back
            val spike = Path().apply {
                moveTo(x + w * 0.16f, ey + h * 0.14f)
                lineTo(x + w * 0.32f, ey - 10f + pulse)
                lineTo(x + w * 0.48f, ey + h * 0.14f)
                lineTo(x + w * 0.64f, ey - 10f - pulse)
                lineTo(x + w * 0.84f, ey + h * 0.14f)
            }
            drawPath(spike, spikeColor)
            drawPath(spike, OUTLINE, style = Stroke(width = 1.5f))
            // Vulcano King: fiery plumes on the head
            if (e.kind == EnemyKind.VOLCANO_KING) {
                val flame = Path().apply {
                    moveTo(x + w * 0.30f, ey + h * 0.12f)
                    lineTo(x + w * 0.50f, ey - 14f + sin(time * 10f) * 4f)
                    lineTo(x + w * 0.70f, ey + h * 0.12f)
                }
                glowDisc(Offset(x + w * 0.5f, ey + h * 0.05f), w * 0.35f, Color(0xFFF97316), 0.5f)
                drawPath(flame, Color(0xFFF97316))
                drawPath(flame, OUTLINE, style = Stroke(width = 1.5f))
                drawPath(flame, Color(0xFFFDE047))
            }
            // Eyes
            val eyeX = if (e.facingRight) x + w * 0.68f else x + w * 0.26f
            shadedCircle(Color(0xFFEF4444), Offset(eyeX, ey + h * 0.26f), w * 0.09f,
                Color(0xFFF87171), Color(0xFF7F1D1D))
            drawCircle(Color(0xFFFEF08A), radius = w * 0.045f, center = Offset(eyeX, ey + h * 0.26f))
        }
    }
}

private fun DrawScope.drawHero(p: PlayerEntity, x: Float, y: Float, s: Float, time: Float) {
    if (p.hurtTimer > 0f && ((time * 16f).toInt() % 2 == 0) && !p.bubbled) return

    val w = stretchWidth(p, p.width * s)
    val h = stretchHeight(p, p.height * s)
    val isMilo = p.character == HeroCharacter.MILO
    val isFire = p.form == PowerForm.FIRE
    val capColor = when {
        isFire -> Color(0xFFF8FAFC)
        isMilo -> Color(0xFFEF4444)
        else -> Color(0xFF16A34A)
    }
    val capDark = darken(capColor, 0.35f)
    val overalls = if (isFire) Color(0xFFF97316) else Color(0xFF2563EB)
    val overallsDark = darken(overalls, 0.3f)
    val overallsLight = lighten(overalls, 0.2f)

    // --- Ground contact shadow (only when grounded) ---
    if (p.onGround) {
        contactShadow(x + w * 0.5f, y + h, w * 0.9f, 0.2f)
    }

    // Star rainbow aura
    if (p.starTimer > 0f) {
        val auraColor = when ((time * 12f).toInt() % 4) {
            0 -> Color(0xFFFDE047)
            1 -> Color(0xFF38BDF8)
            2 -> Color(0xFFF472B6)
            else -> Color(0xFF4ADE80)
        }
        glowDisc(
            center = Offset(x + w * 0.5f, y + h * 0.5f),
            radius = maxOf(w, h) * 0.7f,
            color = auraColor,
            alpha = 0.7f
        )
    }

    // Super jump: golden aura and upward acceleration effect
    if (p.superJumpTimer > 0f) {
        glowDisc(
            center = Offset(x + w * 0.5f, y + h * 0.5f),
            radius = maxOf(w, h) * 0.6f,
            color = Color(0xFFA3E635),
            alpha = 0.6f
        )
        // Upward acceleration arrows
        for (i in 0 until 3) {
            val ax = x + w * (0.2f + i * 0.3f)
            drawLine(Color(0xFFA3E635).copy(alpha = 0.7f), Offset(ax, y - 4f - i * 3f), Offset(ax, y - 10f - i * 3f), strokeWidth = 2f)
        }
    }

    // Ice slide: white trail behind the skater
    if (p.slideTimer > 0f || (p.wasOnIce && abs(p.vx) > 2f)) {
        val slideDir = if (p.facingRight) -1f else 1f
        for (i in 0 until 4) {
            val sx = x + w * (0.15f + i * 0.22f) + slideDir * (i * s * 0.25f)
            val sy = y + h * 0.92f
            val a = (1f - i * 0.22f).coerceIn(0f, 1f) * 0.5f
            drawCircle(Color(0xFFE0F2FE).copy(alpha = a), radius = s * 0.13f * (1f - i * 0.12f), center = Offset(sx, sy))
        }
    }

    val moving = abs(p.vx) > 0.3f && p.onGround
    val stride = if (moving) sin(time * 16f) * w * 0.14f else 0f

    // --- Boots (with shading + outline) ---
    val bootR = CornerRadius(4f, 4f)
    shadedRoundRect(Color(0xFF78350F), Offset(x + stride, y + h * 0.80f), Size(w * 0.44f, h * 0.20f), bootR,
        topLight = Color(0xFFA16207), bottomDark = Color(0xFF451A03))
    shadedRoundRect(Color(0xFF78350F), Offset(x + w * 0.56f - stride, y + h * 0.80f), Size(w * 0.44f, h * 0.20f), bootR,
        topLight = Color(0xFFA16207), bottomDark = Color(0xFF451A03))

    // --- Overalls body (gradient shading) ---
    shadedRoundRect(
        overalls,
        Offset(x + w * 0.06f, y + h * 0.42f),
        Size(w * 0.88f, h * 0.42f),
        CornerRadius(6f, 6f),
        topLight = overallsLight,
        bottomDark = overallsDark
    )
    // Overalls button + pocket detail
    drawCircle(Color(0xFFFBBF24), radius = w * 0.04f, center = Offset(x + w * 0.30f, y + h * 0.52f))
    drawCircle(Color(0xFFFBBF24), radius = w * 0.04f, center = Offset(x + w * 0.70f, y + h * 0.52f))

    // --- Shirt sleeves (same cap color, with outline) ---
    shadedRect(capColor, Offset(x + w * 0.02f, y + h * 0.44f), Size(w * 0.26f, h * 0.20f),
        topLight = lighten(capColor, 0.25f), bottomDark = capDark)
    shadedRect(capColor, Offset(x + w * 0.72f, y + h * 0.44f), Size(w * 0.26f, h * 0.20f),
        topLight = lighten(capColor, 0.25f), bottomDark = capDark)

    // --- Face / skin (shaded) ---
    shadedRoundRect(Color(0xFFFDE68A), Offset(x + w * 0.10f, y + h * 0.16f), Size(w * 0.80f, h * 0.30f),
        CornerRadius(6f, 6f), topLight = Color(0xFFFEF3C7), bottomDark = Color(0xFFD97706))
    // Cheek blush for character
    drawOval(Color(0xFFFB7185).copy(alpha = 0.4f), Offset(x + w * 0.20f, y + h * 0.30f), Size(w * 0.10f, h * 0.06f))

    // --- Eye (directional + highlight) ---
    val eyeX = if (p.facingRight) x + w * 0.62f else x + w * 0.28f
    val eyeR = (w * 0.08f).coerceAtLeast(2f)
    drawCircle(Color(0xFFFFFFFF), radius = eyeR, center = Offset(eyeX, y + h * 0.31f))
    drawCircle(Color(0xFF0F172A), radius = eyeR * 0.62f, center = Offset(eyeX + (if (p.facingRight) eyeR * 0.18f else -eyeR * 0.18f), y + h * 0.31f))
    highlightDot(eyeX + (if (p.facingRight) eyeR * 0.2f else -eyeR * 0.2f), y + h * 0.295f, eyeR * 0.2f, eyeR * 0.12f, 0.9f)

    // --- Cap (shaded + outline) + visor ---
    shadedRoundRect(capColor, Offset(x + w * 0.04f, y), Size(w * 0.92f, h * 0.22f),
        CornerRadius(8f, 8f), topLight = lighten(capColor, 0.3f), bottomDark = capDark)
    // Cap brim
    val visorX = if (p.facingRight) x + w * 0.42f else x - w * 0.06f
    shadedRect(capColor, Offset(visorX, y + h * 0.12f), Size(w * 0.66f, h * 0.09f),
        topLight = lighten(capColor, 0.3f), bottomDark = capDark)

    // Active-weapon marker above the head
    p.activeWeapon?.let { weapon -> drawWeaponTag(weapon, x + w * 0.5f, y, s, time) }

    // Rescue bubble overlay in Co-op
    if (p.bubbled) {
        drawCircle(
            color = Color(0xFF67E8F9).copy(alpha = 0.25f),
            radius = maxOf(w, h) * 0.75f,
            center = Offset(x + w * 0.5f, y + h * 0.5f)
        )
        drawCircle(
            color = Color(0xFFCFFAFE),
            radius = maxOf(w, h) * 0.75f,
            center = Offset(x + w * 0.5f, y + h * 0.5f),
            style = Stroke(width = 3f)
        )
        // Bubble highlights
        highlightDot(x + w * 0.30f, y + h * 0.35f, w * 0.12f, h * 0.08f, 0.6f)
    }
}
