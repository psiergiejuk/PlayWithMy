package com.jumponly.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.floor

/**
 * Regression for the report "the app closes when a life is lost in single-player mode"
 * and for the death chain after respawn.
 *
 * 1. Losing a life in SOLO must not throw an exception (historically: ConcurrentModificationException
 *    in updateEnemies, because losePlayerLife called loadLevel inside the iteration over enemies).
 * 2. After respawn the player gets an invulnerability window SPAWN_INVULN_SEC and is really resistant
 *    to enemies and spikes, so they do not die immediately in the same spot.
 */
class JumpRespawnInvulnTest {

    private val dt = JumpEngine.FIXED_DT

    private fun stepFor(engine: JumpEngine, seconds: Float, input: PlayerInput = PlayerInput.IDLE) {
        val frames = (seconds / dt).toInt()
        repeat(frames) {
            engine.step(dt, input)
            engine.drainSoundEvents()
        }
    }

    /** Kills the player by falling into a pit (a path independent of hurtTimer). */
    private fun killByPit(engine: JumpEngine) {
        val livesBefore = engine.lives
        val p = engine.players.first()
        p.y = engine.level.height + 3f
        var guard = 0
        while (engine.lives == livesBefore && guard++ < 60) {
            engine.step(dt, PlayerInput.IDLE)
            engine.drainSoundEvents()
        }
        check(engine.lives == livesBefore - 1) { "expected exactly one life lost, lives=${engine.lives}" }
    }

    @Test
    fun soloLifeLossNeverThrowsOnAnyStage() {
        for (index in 1..Levels.ALL.size) {
            val engine = JumpEngine(initialLevelIndex = index, mode = GameMode.SOLO)
            stepFor(engine, 0.5f)
            val livesBefore = engine.lives
            killByPit(engine)
            assertEquals(livesBefore - 1, engine.lives, "stage $index: life should be consumed")
            assertEquals(1, engine.players.size, "stage $index: solo must keep exactly one player")
            assertTrue(engine.players.first().alive, "stage $index: player must respawn alive")
            assertEquals(GameStatus.PLAYING, engine.status, "stage $index: run must continue")
        }
    }

    @Test
    fun respawnGrantsInvulnerabilityWindow() {
        val engine = JumpEngine(initialLevelIndex = 1, mode = GameMode.SOLO)
        stepFor(engine, 0.5f)
        killByPit(engine)

        val respawned = engine.players.first()
        assertTrue(
            respawned.hurtTimer >= JumpEngine.SPAWN_INVULN_SEC - 0.05f,
            "expected spawn invulnerability right after respawn, got hurtTimer=${respawned.hurtTimer}"
        )
    }

    @Test
    fun invulnerabilityExpiresAfterWindow() {
        val engine = JumpEngine(initialLevelIndex = 1, mode = GameMode.SOLO)
        stepFor(engine, 0.5f)
        killByPit(engine)

        stepFor(engine, JumpEngine.SPAWN_INVULN_SEC - 0.2f)
        assertTrue(engine.players.first().hurtTimer > 0f, "invulnerability should still be active")

        stepFor(engine, 0.4f)
        assertEquals(0f, engine.players.first().hurtTimer, "invulnerability should have expired")
    }

    @Test
    fun hazardsDoNotKillDuringSpawnInvulnerability() {
        val engine = JumpEngine(initialLevelIndex = 9, mode = GameMode.SOLO)
        stepFor(engine, 0.5f)
        killByPit(engine)
        val livesAfterDeath = engine.lives
        val p = engine.players.first()
        assertTrue(p.hurtTimer > 0f, "precondition: player must be invulnerable")

        val spikes = findTile(engine, TileType.SPIKES)
        assertTrue(spikes != null, "stage 3-3 should contain spikes")
        p.x = spikes!!.second.toFloat()
        p.y = spikes.first.toFloat()
        stepFor(engine, 0.1f)

        assertEquals(livesAfterDeath, engine.lives, "spikes must not drain a life while invulnerable")
    }

    @Test
    fun spawnInvulnerabilityIsNotPermanent() {
        val engine = JumpEngine(initialLevelIndex = 9, mode = GameMode.SOLO)
        stepFor(engine, 0.5f)
        killByPit(engine)
        val livesAfterDeath = engine.lives
        val p = engine.players.first()

        p.hurtTimer = 0f
        val spikes = findTile(engine, TileType.SPIKES)!!
        p.x = spikes.second.toFloat()
        p.y = spikes.first.toFloat()
        stepFor(engine, 0.1f)

        assertEquals(livesAfterDeath - 1, engine.lives, "once the window ends hazards must hurt again")
    }

    @Test
    fun runRestartAlsoGrantsGrace() {
        val engine = JumpEngine(initialLevelIndex = 3, mode = GameMode.SOLO)
        engine.restartRun()
        assertTrue(
            engine.players.first().hurtTimer > 0f,
            "restarting a run should also protect the player briefly"
        )
    }

    @Test
    fun respawnedPlayerCanWalkAwayFromDangerousSpawn() {
        // On 12 of 16 boards an idle player died in <=10 s. With the invulnerability window it must
        // let them walk away from the spawn point without immediate death.
        val engine = JumpEngine(initialLevelIndex = 2, mode = GameMode.SOLO)
        stepFor(engine, 0.5f)
        killByPit(engine)
        val livesAfterDeath = engine.lives
        val startX = engine.players.first().x

        stepFor(engine, 1.2f, PlayerInput(right = true, runHeld = true))

        assertEquals(livesAfterDeath, engine.lives, "player must survive long enough to move away")
        assertTrue(engine.players.first().x > startX + 2f, "player should cover ground during the window")
        assertFalse(engine.players.first().hurtTimer > 3f, "hurtTimer must count down, not stick")
    }

    private fun findTile(engine: JumpEngine, type: TileType): Pair<Int, Int>? {
        for (r in 0 until engine.level.height) {
            for (c in 0 until engine.level.width) {
                if (engine.tiles[r][c] == type) return r to c
            }
        }
        return null
    }

    @Suppress("unused")
    private fun bottomOf(p: PlayerEntity) = p.y + p.height
}
