package com.jumponly.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.floor

/**
 * The control Y axis (virtual joystick / D-pad "down") and dropping through one-way platforms.
 *
 * "Down" has two uses: dropping through a cloud/co-op platform (already works) and entering a pipe
 * (next phase), so the input protocol was extended with a sixth symbol — backward compatible.
 */
class JumpInputAndDropThroughTest {

    private val dt = JumpEngine.FIXED_DT

    @Test
    fun downAxisSurvivesEncodeDecodeRoundTrip() {
        val input = PlayerInput(left = true, jumpHeld = true, down = true)
        val encoded = input.encode()
        assertEquals(6, encoded.length, "protocol should now carry six flags")
        val decoded = PlayerInput.decode(encoded)
        assertTrue(decoded.left)
        assertTrue(decoded.jumpHeld)
        assertTrue(decoded.down)
        assertFalse(decoded.right)
        assertFalse(decoded.firePressed)
    }

    @Test
    fun legacyFiveCharacterInputStillDecodes() {
        // Older P2P peers (v1.9.2 and earlier) send 5 symbols — they must not crash the decoder.
        val decoded = PlayerInput.decode("10110")
        assertTrue(decoded.left)
        assertFalse(decoded.right)
        assertTrue(decoded.jumpHeld)
        assertTrue(decoded.runHeld)
        assertFalse(decoded.firePressed)
        assertFalse(decoded.down, "missing sixth char must mean 'not pressing down'")
    }

    @Test
    fun downDropsThroughOneWayPlatform() {
        val scenario = findDropThroughScenario()
        assertTrue(scenario != null, "expected some level to have a one-way platform with floor below")

        val (levelIndex, row, col) = scenario!!
        val engine = JumpEngine(initialLevelIndex = levelIndex, mode = GameMode.SOLO)
        val p = engine.players.first()

        // Place the player on a platform and let them settle.
        p.x = col.toFloat() + 0.1f
        p.y = row - p.height
        repeat(6) { engine.step(dt, PlayerInput.IDLE) }

        assertEquals(row.toFloat(), floor(p.y + p.height + 0.05f), "player should stand on the platform")
        assertTrue(p.onGround, "player should rest on the one-way platform")

        // Without "down" nothing happens.
        repeat(10) { engine.step(dt, PlayerInput.IDLE) }
        assertEquals(row.toFloat(), floor(p.y + p.height + 0.05f), "without down the platform must hold")

        // With "down" the player passes through the platform.
        repeat(4) { engine.step(dt, PlayerInput(down = true)) }
        assertTrue(p.dropThroughTimer > 0f || p.y + p.height > row + 0.3f, "down should start a drop-through")
        repeat(20) { engine.step(dt, PlayerInput.IDLE) }
        assertTrue(
            floor(p.y + p.height) > row,
            "player should fall below the one-way platform, bottom=${p.y + p.height}, row=$row"
        )
    }

    @Test
    fun downDoesNotDropThroughSolidGround() {
        val engine = JumpEngine(initialLevelIndex = 1, mode = GameMode.SOLO)
        val p = engine.players.first()
        repeat(10) { engine.step(dt, PlayerInput.IDLE) }
        val groundRow = floor(p.y + p.height + 0.05f)

        repeat(30) { engine.step(dt, PlayerInput(down = true)) }

        assertEquals(groundRow, floor(p.y + p.height + 0.05f), "solid ground must never be dropped through")
        assertTrue(p.onGround, "player stays on the floor")
    }

    /** Szuka: kafel one-way w (row, col) i (row, col+1), a pod nimi lity grunt. */
    private fun findDropThroughScenario(): Triple<Int, Int, Int>? {
        for (level in Levels.ALL) {
            val grid = Array(level.height) { r -> Array(level.width) { c -> Levels.charToTile(level.rows[r][c]) } }
            for (r in 0 until level.height - 2) {
                for (c in 0 until level.width - 1) {
                    val here = grid[r][c]
                    val right = grid[r][c + 1]
                    if (!here.oneWay || !right.oneWay) continue
                    if (r + 1 >= level.height) continue
                    if (!grid[r + 1][c].solid || !grid[r + 1][c + 1].solid) continue
                    // need headroom above the platform so the player fits
                    if (r - 1 < 0 || grid[r - 1][c].solid) continue
                    if (c < 2) continue
                    return Triple(level.index, r, c)
                }
            }
        }
        return null
    }
}
