package com.jumponly.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs
import kotlin.math.floor

/**
 * New mechanics: longer boards, pipes (bonus forward / penalty backward) and four weapons.
 */
class JumpWeaponsPipesLevelsTest {

    private val dt = JumpEngine.FIXED_DT

    private fun stepFor(engine: JumpEngine, seconds: Float, input: PlayerInput = PlayerInput.IDLE) {
        repeat((seconds / dt).toInt()) {
            engine.step(dt, input)
            engine.drainSoundEvents()
        }
    }

    // ---------------- poziomy ----------------

    @Test
    fun everyLevelIsSubstantiallyWiderThanBefore() {
        for (lvl in Levels.ALL) {
            assertTrue(lvl.width >= 124, "Level ${lvl.code} should be widened, width=${lvl.width}")
            assertTrue(lvl.rows.all { it.length == lvl.width }, "Level ${lvl.code} rows out of sync")
        }
        val total = Levels.ALL.sumOf { it.width }
        assertTrue(total >= 26 * 124, "total width $total is smaller than expected after widening")
    }

    @Test
    fun everyLevelHasUsablePipesAndWeaponPickups() {
        for (lvl in Levels.ALL) {
            val grid = Array(lvl.height) { r -> Array(lvl.width) { c -> Levels.charToTile(lvl.rows[r][c]) } }
            assertTrue(lvl.pipes.isNotEmpty(), "Level ${lvl.code} should contain at least one pipe")

            for (pipe in lvl.pipes) {
                // entry: above the mouth column there must be a PIPE_TL/TR tile, and empty above it
                val mouthRow = (0 until lvl.height).firstOrNull { r ->
                    grid[r][pipe.entryCol] == TileType.PIPE_TL || grid[r][pipe.entryCol + 1] == TileType.PIPE_TR
                }
                assertNotNull(mouthRow, "Level ${lvl.code}: pipe entry ${pipe.entryCol} has no pipe mouth")
                val row = mouthRow!!
                assertTrue(!grid[row - 1][pipe.entryCol].solid, "Level ${lvl.code}: pipe mouth is covered")

                // exit: there must be ground and two free cells above it
                val groundRow = (lvl.height - 1 downTo 1).firstOrNull { r ->
                    grid[r][pipe.exitCol].solid && !grid[r - 1][pipe.exitCol].solid
                }
                assertNotNull(groundRow, "Level ${lvl.code}: pipe exit ${pipe.exitCol} has no ground")
                val g = groundRow!!
                assertTrue(!grid[g - 1][pipe.exitCol + 1].solid, "Level ${lvl.code}: pipe exit is walled off")
                assertTrue(!grid[g - 2][pipe.exitCol].solid, "Level ${lvl.code}: pipe exit has no headroom")

                if (pipe.kind == PipeKind.POSITIVE_FULL) {
                    assertTrue(pipe.exitCol > pipe.entryCol, "Level ${lvl.code}: bonus pipe must lead forward")
                } else {
                    assertTrue(pipe.exitCol < pipe.entryCol, "Level ${lvl.code}: penalty pipe must lead backward")
                }
            }

            val flat = lvl.rows.joinToString("")
            assertTrue(
                flat.any { it == '1' || it == '3' || it == '4' || it == 'm' },
                "Level ${lvl.code} should offer a weapon pickup"
            )

            // the world below
            val inner = lvl.innerWorld
            assertNotNull(inner, "Level ${lvl.code} should have an underground world")
            val innerRows = inner!!.rows
            assertEquals(Levels.HEIGHT, innerRows.size, "Level ${lvl.code}: underground must have 14 rows")
            assertTrue(innerRows.all { it.length == inner.width }, "Level ${lvl.code}: underground rows out of sync")
            val innerFlat = innerRows.joinToString("")
            assertTrue(innerFlat.count { it == 'o' } >= 10, "Level ${lvl.code}: underground should be full of coins")
            assertTrue(inner.pipes.any { it.kind == PipeKind.RETURN_TO_SURFACE }, "Level ${lvl.code}: missing return pipe")
            assertTrue(inner.pipes.any { it.kind == PipeKind.WRONG_LOOP }, "Level ${lvl.code}: missing wrong pipe")
            for (ip in inner.pipes) {
                val mouth = (0 until inner.height).firstOrNull { r ->
                    val t = Levels.charToTile(innerRows[r][ip.entryCol])
                    t == TileType.PIPE_TL || t == TileType.PIPE_TR
                }
                assertNotNull(mouth, "Level ${lvl.code}: underground pipe ${ip.entryCol} has no mouth")
            }
        }
    }

    @Test
    fun enemiesAreNeverEmbeddedInSolidTiles() {
        for (lvl in Levels.ALL) {
            for (r in 0 until lvl.height) {
                for (c in 0 until lvl.width) {
                    val ch = lvl.rows[r][c]
                    if (ch !in "gthrsfXYZ") continue
                    val here = Levels.charToTile(lvl.rows[r][c])
                    assertTrue(!here.solid, "Enemy '$ch' at ($r,$c) in ${lvl.code} sits inside a solid tile")
                }
            }
        }
    }

    // ---------------- rury ----------------

    @Test
    fun bonusPipeLeadsIntoUndergroundWorld() {
        val engine = JumpEngine(initialLevelIndex = 1, mode = GameMode.SOLO)
        val surfaceWidth = engine.level.width
        val pipe = engine.level.pipes.first { it.kind == PipeKind.POSITIVE_FULL }
        putPlayerOnPipe(engine, pipe.entryCol)

        stepFor(engine, 0.2f, PlayerInput(down = true))
        stepFor(engine, JumpEngine.PIPE_TRAVEL_TIME + 0.2f)

        assertTrue(engine.inInnerWorld, "pipe should drop the player into the world below")
        assertTrue(engine.level.code.endsWith("▼"), "underground level marker expected, got ${engine.level.code}")
        assertTrue(engine.level.width < surfaceWidth, "underground should be a small separate area")
        assertTrue(
            engine.items.count { it.kind == ItemKind.COIN } >= 10,
            "underground must be full of extra coins, found ${engine.items.size} items"
        )
        val p = engine.players.first()
        assertEquals(engine.level.innerWorld?.spawnCol ?: 2, p.x.toInt(), "player appears at the underground entrance")
        assertTrue(p.alive && engine.status == GameStatus.PLAYING)
    }

    @Test
    fun returnPipeBringsPlayerBackToTheSurface() {
        val engine = JumpEngine(initialLevelIndex = 1, mode = GameMode.SOLO)
        val surfacePipe = engine.level.pipes.first { it.kind == PipeKind.POSITIVE_FULL }
        putPlayerOnPipe(engine, surfacePipe.entryCol)
        stepFor(engine, 0.2f, PlayerInput(down = true))
        stepFor(engine, JumpEngine.PIPE_TRAVEL_TIME + 0.2f)
        assertTrue(engine.inInnerWorld)

        val returnPipe = engine.level.pipes.first { it.kind == PipeKind.RETURN_TO_SURFACE }
        putPlayerOnPipe(engine, returnPipe.entryCol)
        stepFor(engine, 0.2f, PlayerInput(down = true))
        stepFor(engine, JumpEngine.PIPE_TRAVEL_TIME + 0.2f)

        assertFalse(engine.inInnerWorld, "return pipe should bring the player back up")
        val p = engine.players.first()
        assertEquals(surfacePipe.exitCol.toFloat(), p.x, 0.6f, "player lands at the surface exit column")
        assertTrue(p.onGround, "must land on the surface ground")
    }

    @Test
    fun wrongPipeLoopsBackToUndergroundEntrance() {
        val engine = JumpEngine(initialLevelIndex = 1, mode = GameMode.SOLO)
        val surfacePipe = engine.level.pipes.first { it.kind == PipeKind.POSITIVE_FULL }
        putPlayerOnPipe(engine, surfacePipe.entryCol)
        stepFor(engine, 0.2f, PlayerInput(down = true))
        stepFor(engine, JumpEngine.PIPE_TRAVEL_TIME + 0.2f)
        assertTrue(engine.inInnerWorld)

        val spawnCol = engine.level.innerWorld?.spawnCol ?: 2
        val wrongPipe = engine.level.pipes.first { it.kind == PipeKind.WRONG_LOOP }
        putPlayerOnPipe(engine, wrongPipe.entryCol)
        stepFor(engine, 0.2f, PlayerInput(down = true))
        stepFor(engine, JumpEngine.PIPE_TRAVEL_TIME + 0.2f)

        assertTrue(engine.inInnerWorld, "wrong pipe keeps you underground")
        assertEquals(spawnCol.toFloat(), engine.players.first().x, 0.6f, "wrong pipe sends you back to the entrance")
    }

    @Test
    fun dyingUndergroundReturnsToTheSurfaceWithGrace() {
        val engine = JumpEngine(initialLevelIndex = 1, mode = GameMode.SOLO)
        val surfacePipe = engine.level.pipes.first { it.kind == PipeKind.POSITIVE_FULL }
        putPlayerOnPipe(engine, surfacePipe.entryCol)
        stepFor(engine, 0.2f, PlayerInput(down = true))
        stepFor(engine, JumpEngine.PIPE_TRAVEL_TIME + 0.2f)

        val livesBefore = engine.lives
        engine.players.first().y = engine.level.height + 3f
        stepFor(engine, 0.6f)

        assertFalse(engine.inInnerWorld, "death underground must not leave the player stuck below")
        assertEquals(livesBefore - 1, engine.lives)
        assertTrue(engine.players.first().hurtTimer > 0f, "respawn grace should be active")
        assertEquals(surfacePipe.exitCol.toFloat(), engine.players.first().x, 1.0f)
    }

    @Test
    fun penaltyPipeSendsPlayerBackwardsAndDrainsTime() {
        val engine = JumpEngine(initialLevelIndex = 2, mode = GameMode.SOLO)
        val pipe = engine.level.pipes.first { it.kind == PipeKind.NEGATIVE_EMPTY }
        putPlayerOnPipe(engine, pipe.entryCol)

        val coinsBefore = engine.coins
        val scoreBefore = engine.score
        val timeBefore = engine.timeLeft

        stepFor(engine, 0.2f, PlayerInput(down = true))
        stepFor(engine, JumpEngine.PIPE_TRAVEL_TIME + 0.2f)

        val p = engine.players.first()
        assertTrue(p.x < pipe.entryCol - 2f, "penalty pipe should move the player backwards, x=${p.x}")
        assertEquals(coinsBefore, engine.coins, "penalty pipe must not pay coins")
        assertEquals(scoreBefore, engine.score, "penalty pipe must not pay score")
        assertTrue(
            engine.timeLeft <= timeBefore - JumpEngine.NEGATIVE_PIPE_TIME_PENALTY_SEC + 0.01f,
            "penalty pipe must drain time: before=${timeBefore} after=${engine.timeLeft}"
        )
    }

    @Test
    fun playerCannotWalkIntoTileUnderPipeWithoutPressingDown() {
        val engine = JumpEngine(initialLevelIndex = 1, mode = GameMode.SOLO)
        val pipe = engine.level.pipes.first()
        putPlayerOnPipe(engine, pipe.entryCol)
        val x = engine.players.first().x

        stepFor(engine, 0.5f, PlayerInput.IDLE)

        assertEquals(0f, engine.players.first().pipeTimer, "standing still must not enter a pipe")
        assertTrue(abs(engine.players.first().x - x) < 0.5f, "player should stay put")
    }

    // ---------------- bronie ----------------

    @Test
    fun spreadWeaponFiresThreeProjectiles() {
        val engine = JumpEngine(initialLevelIndex = 3, mode = GameMode.SOLO)
        val p = engine.players.first()
        p.weapon = WeaponKind.SPREAD
        p.fireCooldown = 0f

        engine.step(dt, PlayerInput(firePressed = true))

        val shots = engine.fireballs.filter { !it.fromBoss && it.kind == WeaponKind.SPREAD }
        assertEquals(3, shots.size, "spread should fire a fan of three")
        assertTrue(shots.any { it.vy < 0f } && shots.any { it.vy > 0f }, "fan should be angled")
    }

    @Test
    fun fireFormAloneStillShootsClassicFireball() {
        val engine = JumpEngine(initialLevelIndex = 3, mode = GameMode.SOLO)
        val p = engine.players.first()
        p.form = PowerForm.FIRE
        p.weapon = null
        p.fireCooldown = 0f

        engine.step(dt, PlayerInput(firePressed = true))

        val shots = engine.fireballs.filter { !it.fromBoss }
        assertEquals(1, shots.size, "fire flower fires a single fireball")
        assertEquals(WeaponKind.FIRE, shots.first().kind)
    }

    @Test
    fun laserFliesFlatAndRapidIsFast() {
        val engine = JumpEngine(initialLevelIndex = 1, mode = GameMode.SOLO)
        val p = engine.players.first()
        p.weapon = WeaponKind.LASER
        p.fireCooldown = 0f
        engine.step(dt, PlayerInput(firePressed = true))
        val laser = engine.fireballs.first { !it.fromBoss && it.kind == WeaponKind.LASER }
        val y0 = laser.y
        repeat(8) { engine.step(dt, PlayerInput.IDLE) }
        assertEquals(y0, laser.y, 0.02f, "laser must not drop")
        assertTrue(abs(laser.vx) > 15f, "laser should be fast, vx=${laser.vx}")

        engine.fireballs.clear()
        engine.step(dt, PlayerInput.IDLE) // zresetuj krawędź przycisku
        p.weapon = WeaponKind.RAPID
        p.fireCooldown = 0f
        engine.step(dt, PlayerInput(firePressed = true))
        val rapid = engine.fireballs.first { !it.fromBoss && it.kind == WeaponKind.RAPID }
        assertTrue(abs(rapid.vx) > 12f, "rapid bullet should be fast")
        assertTrue(p.fireCooldown < 0.15f, "rapid should rearm quickly, cooldown=${p.fireCooldown}")
    }

    @Test
    fun takingAHitDropsTheWeapon() {
        val engine = JumpEngine(initialLevelIndex = 9, mode = GameMode.SOLO)
        repeat(10) { engine.step(dt, PlayerInput.IDLE) }
        val p = engine.players.first()
        p.weapon = WeaponKind.RAPID
        p.form = PowerForm.BIG
        p.hurtTimer = 0f

        val spikes = findTile(engine, TileType.SPIKES)
        assertNotNull(spikes, "stage 3-3 should contain spikes")
        p.x = spikes!!.second.toFloat()
        p.y = spikes.first.toFloat()
        stepFor(engine, 0.1f)

        assertEquals(null, p.weapon, "a hit must take the weapon away")
        assertEquals(PowerForm.SMALL, p.form, "and shrink the hero, like the old BIG form")
    }

    @Test
    fun snapshotCarriesWeaponAndProjectileKind() {
        val host = JumpEngine(initialLevelIndex = 4, mode = GameMode.COOP_ONLINE)
        repeat(5) { host.step(dt, PlayerInput.IDLE, PlayerInput.IDLE) }
        val p = host.players.first()
        p.weapon = WeaponKind.LASER
        p.form = PowerForm.BIG
        p.fireCooldown = 0f
        host.step(dt, PlayerInput(firePressed = true), PlayerInput.IDLE)

        val wire = host.encodeSnapshot()
        assertTrue(wire.contains("LASER"), "snapshot should mention the weapon")

        val guest = JumpEngine(initialLevelIndex = 4, mode = GameMode.COOP_ONLINE)
        guest.applySnapshot(wire)
        assertEquals(WeaponKind.LASER, guest.players.first().weapon, "guest must know the host's weapon")
        assertTrue(
            guest.fireballs.any { !it.fromBoss && it.kind == WeaponKind.LASER },
            "projectile kind must survive the round trip"
        )
    }

    @Test
    fun coopGuestFollowsHostIntoTheUnderground() {
        val host = JumpEngine(initialLevelIndex = 1, mode = GameMode.COOP_ONLINE)
        repeat(5) { host.step(dt, PlayerInput.IDLE, PlayerInput.IDLE) }
        val pipe = host.level.pipes.first { it.kind == PipeKind.POSITIVE_FULL }
        val p = host.players.first()
        var mouth = -1
        for (r in 0 until host.level.height) if (host.tiles[r][pipe.entryCol] == TileType.PIPE_TL) { mouth = r; break }
        p.x = pipe.entryCol.toFloat(); p.y = mouth - p.height; p.onGround = true
        repeat(4) { host.step(dt, PlayerInput.IDLE, PlayerInput.IDLE) }
        repeat(20) { host.step(dt, PlayerInput(down = true), PlayerInput.IDLE) }
        repeat(40) { host.step(dt, PlayerInput.IDLE, PlayerInput.IDLE) }
        assertTrue(host.inInnerWorld, "precondition: host is underground")

        val wire = host.encodeSnapshot()
        val guest = JumpEngine(initialLevelIndex = 1, mode = GameMode.COOP_ONLINE)
        guest.applySnapshot(wire)

        assertTrue(guest.inInnerWorld, "guest must follow the host below")
        assertEquals(host.level.code, guest.level.code)
        assertEquals(host.level.width, guest.level.width)
    }

    @Test
    fun legacySnapshotWithoutNewFieldsStillApplies() {
        val engine = JumpEngine(initialLevelIndex = 1, mode = GameMode.COOP_ONLINE)
        // rekord gracza w starym formacie (13 pol) — bez broni i stanu rury
        val legacy = "1|PLAYING|0|0|5|100.0|0|0~" +
            "1,MILO,3.0,11.1,0.0,0.0,1,SMALL,0,1,0.0,0.0,0~" +
            "~~0~0,1,5,8~"
        engine.applySnapshot(legacy)
        assertEquals(null, engine.players.first().weapon, "old snapshots simply carry no weapon")
        assertEquals(0f, engine.players.first().pipeTimer)
    }

    @Test
    fun widenedLevelsSurviveRandomPlayWithoutCrashing() {
        val rnd = kotlin.random.Random(4242)
        for (trial in 0 until 12) {
            val index = 1 + rnd.nextInt(Levels.ALL.size)
            val mode = if (trial % 3 == 0) GameMode.COOP_ONLINE else GameMode.SOLO
            val engine = JumpEngine(initialLevelIndex = index, mode = mode)
            val p = engine.players.first()
            p.weapon = WeaponKind.entries[rnd.nextInt(WeaponKind.entries.size)]
            for (f in 0 until 600) {
                val input = PlayerInput(
                    left = rnd.nextBoolean(),
                    right = rnd.nextInt(3) == 0,
                    jumpHeld = rnd.nextBoolean(),
                    runHeld = rnd.nextBoolean(),
                    firePressed = rnd.nextInt(4) == 0,
                    down = rnd.nextInt(20) == 0
                )
                engine.step(dt, input, input)
                engine.drainSoundEvents()
                assertTrue(engine.players.isNotEmpty(), "player list must never be empty")
                assertTrue(engine.fireballs.size < 200, "projectiles are leaking: ${engine.fireballs.size}")
            }
        }
    }

    // ---------------- new mechanics: ice slide, super jump, buster-cannon ----------------

    @Test
    fun positivePipePaysCoinsAndScore() {
        val engine = JumpEngine(initialLevelIndex = 1, mode = GameMode.SOLO)
        val pipe = engine.level.pipes.first { it.kind == PipeKind.POSITIVE_FULL }
        putPlayerOnPipe(engine, pipe.entryCol)

        val coinsBefore = engine.coins
        val scoreBefore = engine.score

        stepFor(engine, 0.2f, PlayerInput(down = true))
        stepFor(engine, JumpEngine.PIPE_TRAVEL_TIME + 0.2f)

        assertTrue(
            engine.coins >= coinsBefore + JumpEngine.POSITIVE_PIPE_COINS,
            "positive pipe should pay coins: before=${coinsBefore} after=${engine.coins}"
        )
        assertTrue(
            engine.score >= scoreBefore + JumpEngine.POSITIVE_PIPE_SCORE,
            "positive pipe should pay score"
        )
    }

    @Test
    fun iceTileSlidesPlayerForward() {
        // Ice levels (17) have an ice field — the player slides after moving across it.
        val engine = JumpEngine(initialLevelIndex = 17, mode = GameMode.SOLO)
        val p = engine.players.first()
        val ice = findTile(engine, TileType.ICE)
        assertNotNull(ice, "level 17 should contain ice tiles")
        val iceRow = ice!!.first
        val iceCol = ice.second
        // Place the player standing directly on top of the ice surface.
        p.x = iceCol.toFloat()
        p.y = (iceRow - p.height).coerceAtLeast(0f)
        p.vx = JumpEngine.ICE_SLIDE_SPEED
        p.vy = 0f
        p.onGround = true
        repeat(3) { engine.step(dt, PlayerInput.IDLE) }
        // Without input, the slide should keep the speed (bounded by the slide speed).
        assertTrue(
            p.vx > 3f,
            "player should keep sliding on ice, vx=${p.vx}"
        )
    }

    @Test
    fun superJumpItemGivesHigherJump() {
        val engine = JumpEngine(initialLevelIndex = 17, mode = GameMode.SOLO)
        val p = engine.players.first()
        // Remove ice influence: place the player on regular ground (row 12).
        p.x = 2f
        p.y = 11.1f
        p.vx = 0f
        p.vy = 0f
        p.onGround = true
        p.superJumpTimer = 0f
        repeat(3) { engine.step(dt, PlayerInput.IDLE) }

        // Normal jump.
        engine.step(dt, PlayerInput(jumpHeld = true))
        val normalVy = p.vy
        repeat(20) { engine.step(dt, PlayerInput.IDLE) }
        p.onGround = true
        p.vy = 0f

        // Super jump.
        p.superJumpTimer = JumpEngine.SUPER_JUMP_DURATION
        engine.step(dt, PlayerInput(jumpHeld = true))
        val superVy = p.vy

        assertTrue(
            superVy < normalVy,
            "super jump should be higher (more negative vy): normal=$normalVy super=$superVy"
        )
    }

    @Test
    fun megaWeaponFiresAndHitsBossTwice() {
        val engine = JumpEngine(initialLevelIndex = 1, mode = GameMode.SOLO)
        val p = engine.players.first()
        // Let the player settle on the ground first.
        repeat(5) { engine.step(dt, PlayerInput.IDLE) }
        p.weapon = WeaponKind.MEGA
        p.fireCooldown = 0f
        engine.step(dt, PlayerInput(firePressed = true))
        val shots = engine.fireballs.filter { !it.fromBoss && it.kind == WeaponKind.MEGA }
        assertEquals(1, shots.size, "mega should fire a single buster shot")

        // Place a boss overlapping the fireball path right in front of the player.
        val boss = EnemyEntity(
            id = 999, kind = EnemyKind.FOREST_GOLEM,
            x = p.x + 0.5f, y = p.y, vx = 0f
        )
        engine.enemies += boss
        val hpBefore = boss.hp
        // Step enough times for the fireball to collide with the boss.
        repeat(5) { engine.step(dt, PlayerInput.IDLE) }
        // MEGA hits the boss twice — hp drops by 2.
        assertEquals(hpBefore - 2, boss.hp, "mega should hit boss twice")
    }

    @Test
    fun newBossesHaveHigherHp() {
        assertTrue(EnemyKind.FOREST_GOLEM.maxHp > EnemyKind.SHADOW_BOSS.maxHp)
        assertTrue(EnemyKind.VOLCANO_KING.maxHp > EnemyKind.FOREST_GOLEM.maxHp)
        assertTrue(EnemyKind.FOREST_GOLEM.isBoss)
        assertTrue(EnemyKind.VOLCANO_KING.isBoss)
    }

    @Test
    fun levelsNowCountTwentySix() {
        assertEquals(26, Levels.ALL.size, "should have 26 levels after the extension")
        assertEquals(26, Levels.ALL.last().index)
    }

    // ---------------- pomocnicze ----------------

    private fun putPlayerOnPipe(engine: JumpEngine, entryCol: Int) {
        val p = engine.players.first()
        var mouthRow = -1
        for (r in 0 until engine.level.height) {
            val t = engine.tiles[r][entryCol]
            if (t == TileType.PIPE_TL || t == TileType.PIPE_TR) {
                mouthRow = r
                break
            }
        }
        assertTrue(mouthRow > 0, "pipe mouth not found in column $entryCol")
        p.x = entryCol.toFloat()
        p.y = mouthRow - p.height
        p.vx = 0f
        p.vy = 0f
        p.onGround = true
        // make sure the player stands steadily on the mouth
        repeat(4) { engine.step(dt, PlayerInput.IDLE) }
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
    private fun colOf(p: PlayerEntity) = floor(p.x + p.width / 2f).toInt()
}
