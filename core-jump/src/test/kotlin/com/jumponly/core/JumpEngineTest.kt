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
    fun castleAxeTriggersBridgeCollapseAndVictory() {
        val engine = JumpEngine(initialLevelIndex = 6, mode = GameMode.SOLO)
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

        assertTrue(engine.axeTriggered)
        assertTrue(engine.bossDefeated)
        assertEquals(GameStatus.VICTORY, engine.status)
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
}
