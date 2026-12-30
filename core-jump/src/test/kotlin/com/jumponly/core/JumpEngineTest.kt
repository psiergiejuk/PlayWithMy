package com.jumponly.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class JumpEngineTest {

    @Test
    fun playerWalksRightAndJumpsWithGravity() {
        val engine = JumpEngine(initialLevelIndex = 1, mode = GameMode.SOLO)
        val p1 = engine.players.first()
        val startX = p1.x
        val startY = p1.y

        repeat(20) { engine.step(JumpEngine.FIXED_DT, PlayerInput(right = true)) }
        assertTrue(p1.x > startX + 1.0f, "Expected player to move right")

        engine.step(JumpEngine.FIXED_DT, PlayerInput(jumpHeld = true))
        repeat(8) { engine.step(JumpEngine.FIXED_DT, PlayerInput(jumpHeld = true)) }
        assertTrue(p1.y < startY - 1.2f, "Expected player to rise during jump")

        repeat(60) { engine.step(JumpEngine.FIXED_DT, PlayerInput.IDLE) }
        assertTrue(p1.onGround, "Expected player to land back on ground")
    }

    @Test
    fun bumpingQuestionCoinBlockSpawnsCoinAndMarksUsed() {
        val engine = JumpEngine(initialLevelIndex = 1, mode = GameMode.SOLO)
        val p1 = engine.players.first()
        // In 1-1, '?' block is at row 8, col 12
        val qCol = engine.level.rows[8].indexOf('?')
        assertTrue(qCol >= 0)
        assertEquals(TileType.QUESTION_COIN, engine.tileAt(8, qCol))

        p1.x = qCol + 0.1f
        p1.y = 9.05f
        p1.vy = -8.0f
        p1.onGround = false
        val startCoins = engine.coins

        engine.step(JumpEngine.FIXED_DT, PlayerInput(jumpHeld = true))
        assertEquals(TileType.USED_BLOCK, engine.tileAt(8, qCol))
        assertEquals(startCoins + 1, engine.coins)
    }

    @Test
    fun coopBubbleRescueAndTeleportWork() {
        val engine = JumpEngine(initialLevelIndex = 1, mode = GameMode.COOP_ONLINE)
        assertEquals(2, engine.players.size)
        val p1 = engine.players[0]
        val p2 = engine.players[1]
        val initialLives = engine.lives

        // Force P2 to fall into pit -> should enter rescue bubble while P1 stays alive
        p2.y = engine.level.height + 3f
        engine.step(JumpEngine.FIXED_DT, PlayerInput.IDLE, PlayerInput.IDLE)

        assertTrue(p2.bubbled, "Expected fallen co-op partner to enter rescue bubble")
        assertTrue(p2.alive)
        assertEquals(initialLives - 1, engine.lives)
        assertEquals(GameStatus.PLAYING, engine.status)

        // Teleport pops bubble near P1
        engine.teleportToPartner(p2.id)
        assertFalse(p2.bubbled)
        assertTrue(kotlin.math.abs(p2.x - p1.x) < 0.5f)
    }

    @Test
    fun castleAxeTriggersBridgeCollapseAndStageProgression() {
        // Mid-game boss level 6 -> LEVEL_CLEAR
        val lvl6 = JumpEngine(initialLevelIndex = 6, mode = GameMode.SOLO)
        touchAxe(lvl6)
        assertTrue(lvl6.axeTriggered)
        assertTrue(lvl6.bossDefeated)
        assertEquals(GameStatus.LEVEL_CLEAR, lvl6.status)

        // Mid-game boss level 12 (Frost Titan) -> LEVEL_CLEAR
        val lvl12 = JumpEngine(initialLevelIndex = 12, mode = GameMode.SOLO)
        assertTrue(lvl12.enemies.any { it.kind == EnemyKind.FROST_BOSS && it.hp == 4 })
        touchAxe(lvl12)
        assertTrue(lvl12.axeTriggered)
        assertTrue(lvl12.bossDefeated)
        assertEquals(GameStatus.LEVEL_CLEAR, lvl12.status)

        // Grand finale level 26 (Volcano King) -> VICTORY
        val lvl26 = JumpEngine(initialLevelIndex = 26, mode = GameMode.SOLO)
        assertTrue(lvl26.enemies.any { it.kind == EnemyKind.VOLCANO_KING && it.hp == EnemyKind.VOLCANO_KING.maxHp })
        touchAxe(lvl26)
        assertTrue(lvl26.axeTriggered)
        assertTrue(lvl26.bossDefeated)
        assertEquals(GameStatus.VICTORY, lvl26.status)
    }

    private fun touchAxe(engine: JumpEngine) {
        val p1 = engine.players.first()
        var axeRow = -1
        var axeCol = -1
        for (r in 0 until engine.level.height) {
            for (c in 0 until engine.level.width) {
                if (engine.tileAt(r, c) == TileType.AXE) {
                    axeRow = r
                    axeCol = c
                }
            }
        }
        assertTrue(axeRow >= 0 && axeCol >= 0)
        p1.x = axeCol.toFloat()
        p1.y = axeRow.toFloat()
        engine.step(JumpEngine.FIXED_DT, PlayerInput.IDLE)
    }

    @Test
    fun spikyDamagesOnStompButIsDefeatedByFireball() {
        val engine = JumpEngine(initialLevelIndex = 7, mode = GameMode.SOLO)
        val p1 = engine.players.first()
        val spiky = engine.enemies.first { it.kind == EnemyKind.SPIKY }

        // Stomping Spiky while BIG shrinks player instead of killing Spiky
        p1.form = PowerForm.BIG
        p1.x = spiky.x
        p1.y = spiky.y - p1.height + 0.1f
        p1.vy = 5.0f
        engine.step(JumpEngine.FIXED_DT, PlayerInput.IDLE)
        assertEquals(PowerForm.SMALL, p1.form)
        assertTrue(spiky.alive && spiky.squashTimer == 0f)

        // Fireball defeats Spiky
        p1.form = PowerForm.FIRE
        p1.hurtTimer = 0f
        p1.x = spiky.x - 2.2f
        p1.y = 12f - p1.height
        p1.vx = 0f
        p1.vy = 0f
        p1.facingRight = true
        engine.step(JumpEngine.FIXED_DT, PlayerInput(firePressed = true))
        repeat(40) { engine.step(JumpEngine.FIXED_DT, PlayerInput.IDLE) }
        assertFalse(
            engine.enemies.any { it.id == spiky.id && it.squashTimer == 0f },
            "Expected fireball to defeat Spiky"
        )
    }

    @Test
    fun flierHoversAndShooterFiresEmbers() {
        val flierEngine = JumpEngine(initialLevelIndex = 7, mode = GameMode.SOLO)
        val flier = flierEngine.enemies.first { it.kind == EnemyKind.FLIER }
        val startY = flier.y
        repeat(45) { flierEngine.step(JumpEngine.FIXED_DT, PlayerInput.IDLE) }
        assertTrue(flier.alive, "Flier should stay airborne and not fall into pits")
        assertTrue(kotlin.math.abs(flier.y - startY) < 1.5f, "Flier should oscillate near baseY")

        val shooterEngine = JumpEngine(initialLevelIndex = 9, mode = GameMode.SOLO)
        val shooter = shooterEngine.enemies.first { it.kind == EnemyKind.SHOOTER }
        val p1 = shooterEngine.players.first()
        p1.x = (shooter.x - 4f).coerceAtLeast(1f)
        p1.y = shooter.y
        repeat(150) { shooterEngine.step(JumpEngine.FIXED_DT, PlayerInput.IDLE) }
        assertTrue(shooterEngine.fireballs.any { it.fromBoss }, "Shooter should fire embers when player is nearby")
    }

    @Test
    fun levelCoinsResetsOnNextLevelWhileRunCoinsPersist() {
        val engine = JumpEngine(initialLevelIndex = 1, mode = GameMode.SOLO)
        val p1 = engine.players.first()
        val qCol = engine.level.rows[8].indexOf('?')
        p1.x = qCol + 0.1f
        p1.y = 9.05f
        p1.vy = -8.0f
        p1.onGround = false
        engine.step(JumpEngine.FIXED_DT, PlayerInput(jumpHeld = true))
        assertEquals(1, engine.coins)
        assertEquals(1, engine.levelCoins)

        engine.nextLevel()
        assertEquals(1, engine.coins)
        assertEquals(0, engine.levelCoins)
    }

    @Test
    fun bossSnapshotPreservesShadowBossDimensionsAndHp() {
        val host = JumpEngine(initialLevelIndex = 16, mode = GameMode.COOP_ONLINE)
        val encoded = host.encodeSnapshot()
        val guest = JumpEngine(initialLevelIndex = 1, mode = GameMode.COOP_ONLINE)
        guest.applySnapshot(encoded)

        assertEquals(16, guest.level.index)
        val boss = guest.enemies.firstOrNull { it.kind == EnemyKind.SHADOW_BOSS }
        assertTrue(boss != null, "Guest snapshot should include Shadow Emperor")
        assertEquals(5, boss!!.hp)
        assertEquals(EnemyKind.SHADOW_BOSS.defaultWidth, boss.width)
        assertEquals(EnemyKind.SHADOW_BOSS.defaultHeight, boss.height)
    }

    @Test
    fun snapshotRoundTripsStateAccurately() {
        val host = JumpEngine(initialLevelIndex = 1, mode = GameMode.COOP_ONLINE)
        repeat(25) {
            host.step(
                JumpEngine.FIXED_DT,
                PlayerInput(right = true, jumpHeld = it < 8),
                PlayerInput(right = true)
            )
        }
        // Mutate a block so tile diff encoding is exercised
        host.tiles[8][12] = TileType.USED_BLOCK

        val encoded = host.encodeSnapshot()
        val guest = JumpEngine(initialLevelIndex = 1, mode = GameMode.COOP_ONLINE)
        guest.applySnapshot(encoded)

        assertEquals(host.level.index, guest.level.index)
        assertEquals(host.status, guest.status)
        assertEquals(host.score, guest.score)
        assertEquals(host.coins, guest.coins)
        assertEquals(host.lives, guest.lives)
        assertEquals(2, guest.players.size)
        assertEquals(TileType.USED_BLOCK, guest.tileAt(8, 12))
        assertTrue(kotlin.math.abs(host.players[0].x - guest.players[0].x) < 0.05f)
        assertTrue(kotlin.math.abs(host.players[1].x - guest.players[1].x) < 0.05f)
    }

    @Test
    fun playerInputEncodeDecodeRoundTrip() {
        val input = PlayerInput(left = true, right = false, jumpHeld = true, runHeld = true, firePressed = false)
        assertEquals(input, PlayerInput.decode(input.encode()))
    }

    @Test
    fun coopPlayerCanStandOnPartnerRideAndBoostJumpHigher() {
        val engine = JumpEngine(initialLevelIndex = 1, mode = GameMode.COOP_ONLINE)
        val p1 = engine.players[0]
        val p2 = engine.players[1]

        // Place P2 on ground (row 12) and P1 just above P2's head falling down
        p2.x = 5.0f
        p2.y = 12.0f - p2.height
        p2.onGround = true
        p1.x = 5.0f
        p1.y = p2.y - p1.height - 0.1f
        p1.vy = 2.0f
        p1.onGround = false

        repeat(5) { engine.step(JumpEngine.FIXED_DT, PlayerInput.IDLE, PlayerInput.IDLE) }
        assertTrue(p1.onGround, "P1 should stand on P2's head")
        assertEquals(p2.id, p1.standingOnPlayerId)
        assertTrue(kotlin.math.abs((p1.y + p1.height) - p2.y) < 0.05f)

        // When P2 walks right, P1 rides along on top of P2
        val p1StartX = p1.x
        repeat(15) { engine.step(JumpEngine.FIXED_DT, PlayerInput.IDLE, PlayerInput(right = true)) }
        assertTrue(p1.x > p1StartX + 0.5f, "P1 should ride horizontally with P2")
        assertEquals(p2.id, p1.standingOnPlayerId)

        // P1 jumps off P2's head -> reaches above row 7 (5+ tiles above row 12 ground)
        var minFeetY = Float.MAX_VALUE
        repeat(35) {
            engine.step(JumpEngine.FIXED_DT, PlayerInput(jumpHeld = true), PlayerInput.IDLE)
            minFeetY = kotlin.math.min(minFeetY, p1.y + p1.height)
        }
        assertTrue(minFeetY < 7.0f, "Expected partner boost jump feet ($minFeetY) to clear 5 tiles (row 7)")
    }

    @Test
    fun coopOnlyBalconyIsUnreachableSoloButReachableInCoop() {
        // Level 1-1: B*BB is at row 8 (cols 35..38), COOP_PLATFORM '2222' is at row 4 (cols 35..38)
        val solo = JumpEngine(initialLevelIndex = 1, mode = GameMode.SOLO)
        val sp = solo.players[0]
        sp.x = 36.0f
        sp.y = 8.0f - sp.height
        sp.onGround = true

        var soloMinFeetY = Float.MAX_VALUE
        repeat(40) {
            solo.step(JumpEngine.FIXED_DT, PlayerInput(jumpHeld = true))
            soloMinFeetY = kotlin.math.min(soloMinFeetY, sp.y + sp.height)
        }
        assertTrue(soloMinFeetY > 4.0f, "Solo player must NOT be able to reach row 4 COOP_PLATFORM (got $soloMinFeetY)")

        // In 2-player co-op, P1 stands on P2 on row 8 and boosts onto row 4 COOP_PLATFORM
        val coop = JumpEngine(initialLevelIndex = 1, mode = GameMode.COOP_ONLINE)
        val p1 = coop.players[0]
        val p2 = coop.players[1]
        p2.x = 36.0f
        p2.y = 8.0f - p2.height
        p2.onGround = true
        p1.x = 36.0f
        p1.y = p2.y - p1.height
        p1.onGround = true
        p1.standingOnPlayerId = p2.id

        // Jump off partner, then release and land on the row 4 COOP_PLATFORM
        repeat(30) { coop.step(JumpEngine.FIXED_DT, PlayerInput(jumpHeld = true), PlayerInput.IDLE) }
        repeat(40) { coop.step(JumpEngine.FIXED_DT, PlayerInput.IDLE, PlayerInput.IDLE) }

        assertTrue(p1.onGround, "P1 should land on the row 4 COOP_PLATFORM")
        assertTrue(
            kotlin.math.abs((p1.y + p1.height) - 4.0f) < 0.05f,
            "Expected P1 feet on row 4 COOP_PLATFORM, got ${p1.y + p1.height}"
        )
    }

    @Test
    fun losingLifeToEnemyFireballOrSpikesInSoloReloadsWithoutCrash() {
        // 1. Touching an enemy in a higher level with multiple enemies (previously threw ConcurrentModificationException)
        val enemyEngine = JumpEngine(initialLevelIndex = 7, mode = GameMode.SOLO, initialLives = 3)
        val pEnemy = enemyEngine.players.first()
        val firstEnemy = enemyEngine.enemies.first()
        pEnemy.form = PowerForm.SMALL
        pEnemy.x = firstEnemy.x
        pEnemy.y = firstEnemy.y
        enemyEngine.step(JumpEngine.FIXED_DT, PlayerInput.IDLE)
        assertEquals(2, enemyEngine.lives)
        assertEquals(GameStatus.PLAYING, enemyEngine.status)
        assertTrue(enemyEngine.players.first().alive)

        // 2. Stomping a Spiky while SMALL in SOLO (previously threw ConcurrentModificationException)
        val spikyEngine = JumpEngine(initialLevelIndex = 7, mode = GameMode.SOLO, initialLives = 3)
        val pSpiky = spikyEngine.players.first()
        val spiky = spikyEngine.enemies.first { it.kind == EnemyKind.SPIKY }
        pSpiky.form = PowerForm.SMALL
        pSpiky.x = spiky.x
        pSpiky.y = spiky.y - pSpiky.height + 0.1f
        pSpiky.vy = 5.0f
        spikyEngine.step(JumpEngine.FIXED_DT, PlayerInput.IDLE)
        assertEquals(2, spikyEngine.lives)
        assertEquals(GameStatus.PLAYING, spikyEngine.status)
        assertTrue(spikyEngine.players.first().alive)

        // 3. Hit by a shooter/boss fireball while SMALL in SOLO (previously threw ConcurrentModificationException)
        val fbEngine = JumpEngine(initialLevelIndex = 9, mode = GameMode.SOLO, initialLives = 3)
        val shooter = fbEngine.enemies.first { it.kind == EnemyKind.SHOOTER }
        val pFb = fbEngine.players.first()
        pFb.form = PowerForm.SMALL
        pFb.x = (shooter.x - 4f).coerceAtLeast(1f)
        pFb.y = shooter.y
        repeat(150) {
            if (fbEngine.fireballs.any { it.fromBoss }) return@repeat
            fbEngine.step(JumpEngine.FIXED_DT, PlayerInput.IDLE)
        }
        val fb = fbEngine.fireballs.first { it.fromBoss }
        val curPlayer = fbEngine.players.first()
        curPlayer.x = fb.x
        curPlayer.y = fb.y
        val livesBeforeFb = fbEngine.lives
        fbEngine.step(JumpEngine.FIXED_DT, PlayerInput.IDLE)
        assertEquals(livesBeforeFb - 1, fbEngine.lives)
        assertEquals(GameStatus.PLAYING, fbEngine.status)
        assertTrue(fbEngine.players.first().alive)

        // 4. Touching overlapping SPIKES tiles only costs 1 life
        var spikeLevelIdx = -1
        var spikeRow = -1
        var spikeCol = -1
        for (lvl in Levels.ALL) {
            for (r in 0 until lvl.height) {
                for (c in 0 until lvl.width - 1) {
                    if (Levels.charToTile(lvl.rows[r][c]) == TileType.SPIKES &&
                        Levels.charToTile(lvl.rows[r][c + 1]) == TileType.SPIKES
                    ) {
                        spikeLevelIdx = lvl.index
                        spikeRow = r
                        spikeCol = c
                        break
                    }
                }
                if (spikeRow >= 0) break
            }
            if (spikeRow >= 0) break
        }
        assertTrue(spikeLevelIdx >= 1 && spikeRow >= 0, "Expected adjacent SPIKES tiles in at least one level")
        val spikeEngine = JumpEngine(initialLevelIndex = spikeLevelIdx, mode = GameMode.SOLO, initialLives = 3)
        val pTile = spikeEngine.players.first()
        pTile.x = spikeCol + 0.6f // overlaps both (spikeRow, spikeCol) and (spikeRow, spikeCol + 1)
        pTile.y = spikeRow.toFloat()
        spikeEngine.step(JumpEngine.FIXED_DT, PlayerInput.IDLE)
        assertEquals(2, spikeEngine.lives, "Touching adjacent spikes should only cost 1 life")
        assertEquals(GameStatus.PLAYING, spikeEngine.status)
    }
}
