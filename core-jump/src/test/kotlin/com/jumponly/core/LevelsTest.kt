package com.jumponly.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LevelsTest {

    @Test
    fun allSixLevelsHaveValidDimensionsSpawnsAndGoals() {
        assertEquals(6, Levels.ALL.size)
        for (lvl in Levels.ALL) {
            assertEquals(Levels.HEIGHT, lvl.height, "Level ${lvl.code} must have ${Levels.HEIGHT} rows")
            assertTrue(lvl.width >= 60, "Level ${lvl.code} too narrow")
            assertTrue(lvl.rows.all { it.length == lvl.width }, "Level ${lvl.code} inconsistent row width")

            val flat = lvl.rows.joinToString("")
            assertEquals(1, flat.count { it == 'P' }, "Level ${lvl.code} must have exactly one P1 spawn")
            assertEquals(1, flat.count { it == 'Q' }, "Level ${lvl.code} must have exactly one P2 spawn")

            for (r in 0 until lvl.height - 1) {
                for (c in 0 until lvl.width) {
                    val ch = lvl.rows[r][c]
                    if (ch == '?' || ch == 'M' || ch == '*' || ch == 'U') {
                        val below = Levels.charToTile(lvl.rows[r + 1][c])
                        assertTrue(!below.solid, "Block '$ch' at ($r,$c) in ${lvl.code} is blocked underneath")
                    }
                }
            }

            if (lvl.index == 6) {
                assertTrue(flat.contains('X'), "Castle finale must have Boss 'X'")
                assertTrue(flat.contains('A'), "Castle finale must have Axe 'A'")
            } else {
                assertTrue(flat.contains('|'), "Level ${lvl.code} must have Flagpole '|'")
            }
        }
    }

    @Test
    fun playerSpawnsHaveSolidGroundDirectlyBelow() {
        for (lvl in Levels.ALL) {
            for (r in 0 until lvl.height) {
                for (c in 0 until lvl.width) {
                    val ch = lvl.rows[r][c]
                    if (ch == 'P' || ch == 'Q') {
                        assertTrue(r + 1 < lvl.height, "Spawn out of bounds in ${lvl.code}")
                        val below = Levels.charToTile(lvl.rows[r + 1][c])
                        assertTrue(below.solid, "Spawn '$ch' in ${lvl.code} must stand on solid ground")
                    }
                }
            }
        }
    }
}
