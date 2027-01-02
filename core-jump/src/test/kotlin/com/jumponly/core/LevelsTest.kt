package com.jumponly.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LevelsTest {

    @Test
    fun allLevelsHaveValidDimensionsSpawnsAndGoals() {
        assertEquals(26, Levels.ALL.size)
        assertEquals((1..26).toList(), Levels.ALL.map { it.index })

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

            when (lvl.index) {
                6 -> {
                    assertTrue(flat.contains('X'), "Ember Castle must have Spike King 'X'")
                    assertTrue(flat.contains('A'), "Ember Castle must have Axe 'A'")
                }
                12 -> {
                    assertTrue(flat.contains('Y'), "Frost Fortress must have Frost Titan 'Y'")
                    assertTrue(flat.contains('A'), "Frost Fortress must have Axe 'A'")
                }
                16 -> {
                    assertTrue(flat.contains('Z'), "Shadow Citadel must have Shadow Emperor 'Z'")
                    assertTrue(flat.contains('A'), "Shadow Citadel must have Axe 'A'")
                }
                19, 23 -> {
                    assertTrue(flat.contains('G'), "Level ${lvl.code} must have Forest Golem 'G'")
                    assertTrue(flat.contains('|'), "Level ${lvl.code} must have Flagpole '|'")
                    assertTrue(flat.contains('F'), "Level ${lvl.code} must have Flag Top 'F'")
                }
                26 -> {
                    assertTrue(flat.contains('V'), "Volcano Throne must have Volcano King 'V'")
                    assertTrue(flat.contains('|'), "Volcano Throne must have Flagpole '|'")
                    assertTrue(flat.contains('F'), "Volcano Throne must have Flag Top 'F'")
                }
                else -> {
                    assertTrue(flat.contains('|'), "Level ${lvl.code} must have Flagpole '|'")
                    assertTrue(flat.contains('F'), "Level ${lvl.code} must have Flag Top 'F'")
                }
            }
        }
    }

    @Test
    fun newLevelsFeatureNewEnemiesAndBosses() {
        val newFlat = Levels.ALL.filter { it.index >= 17 }.joinToString("") { it.rows.joinToString("") }
        assertTrue(newFlat.contains('l'), "New levels should contain Sliderr 'l'")
        assertTrue(newFlat.contains('a'), "New levels should contain Skyraid 'a'")
        assertTrue(newFlat.contains('G'), "New levels should contain Forest Golem 'G'")
        assertTrue(newFlat.contains('V'), "New levels should contain Volcano King 'V'")
        assertTrue(newFlat.contains('i'), "New levels should contain Ice 'i'")
        assertTrue(newFlat.contains('m'), "New levels should contain MEGA weapon 'm'")
        assertTrue(newFlat.contains('j'), "New levels should contain Super Jump 'j'")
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

    @Test
    fun allLevelsIncludeCoopOnlyBonusPlatformWithHeadroom() {
        for (lvl in Levels.ALL) {
            val flat = lvl.rows.joinToString("")
            assertTrue(flat.contains('2'), "Level ${lvl.code} must contain a 2P co-op platform '2'")
            for (r in 0 until lvl.height) {
                for (c in 0 until lvl.width) {
                    if (lvl.rows[r][c] == '2') {
                        assertTrue(r >= 2, "COOP_PLATFORM at ($r,$c) in ${lvl.code} needs headroom")
                        val above1 = Levels.charToTile(lvl.rows[r - 1][c])
                        val above2 = Levels.charToTile(lvl.rows[r - 2][c])
                        assertTrue(!above1.solid, "COOP_PLATFORM at ($r,$c) in ${lvl.code} is blocked 1 tile above")
                        assertTrue(!above2.solid, "COOP_PLATFORM at ($r,$c) in ${lvl.code} is blocked 2 tiles above")
                    }
                }
            }
        }
    }

    @Test
    fun noLevelHasUncrossableLavaGapWithoutPlatforms() {
        for (lvl in Levels.ALL) {
            val ground = lvl.rows[12]
            var c = 0
            while (c < lvl.width) {
                if (ground[c] == '~') {
                    val start = c
                    while (c < lvl.width && ground[c] == '~') c++
                    val len = c - start
                    if (len > 5) {
                        val hasStaticCover = (7..11).any { r ->
                            (start until c).any { col ->
                                val t = Levels.charToTile(lvl.rows[r][col])
                                t.solid || t.oneWay
                            }
                        }
                        val hasMovingCover = lvl.platforms.any { p ->
                            val minX = minOf(p.startX, p.endX)
                            val maxX = maxOf(p.startX, p.endX) + p.width
                            minX <= c && maxX >= start
                        }
                        assertTrue(
                            hasStaticCover || hasMovingCover,
                            "Level ${lvl.code} has uncrossable $len-tile lava gap at cols $start..${c - 1} without platforms"
                        )
                    }
                } else {
                    c++
                }
            }
        }
    }
}
