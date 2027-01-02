package com.jumponly.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs

/**
 * Smoothness for the second player in online co-op.
 *
 * The host runs the game at 60 Hz and sends snapshots ~40 times per second. The guest does not run
 * [JumpEngine.step] — without interpolation its world would jump every ~25 ms, which looks like
 * flickering. These tests ensure the guest eases toward the network position each frame.
 */
class JumpCoopSmoothnessTest {

    private val dt = JumpEngine.FIXED_DT
    private val idle = PlayerInput.IDLE

    private fun hostEngine() = JumpEngine(initialLevelIndex = 1, mode = GameMode.COOP_ONLINE)

    private fun guestEngine() = JumpEngine(initialLevelIndex = 1, mode = GameMode.COOP_ONLINE)

    @Test
    fun guestGlidesTowardSnapshotInsteadOfJumping() {
        val host = hostEngine()
        val guest = guestEngine()
        val run = PlayerInput(right = true)
        repeat(90) { host.step(dt, run, idle) }
        host.drainSoundEvents()

        val hostX = host.players.first().x
        val guestStartX = guest.players.first().x

        guest.applySnapshot(host.encodeSnapshot(), smooth = true)
        val afterApplyX = guest.players.first().x
        assertEquals(
            guestStartX, afterApplyX, 0.001f,
            "płynny snapshot nie może teleportować gracza — ma tylko zapisać cel"
        )

        // 6 frames after a snapshot: the player should have moved, but not yet reached the target
        repeat(6) { guest.advanceRemoteInterpolation(dt) }
        val midX = guest.players.first().x
        assertTrue(midX > guestStartX + 0.01f, "po kilku klatkach gracz musi już płynnie się ruszać (x=$midX)")
        assertTrue(midX < hostX - 0.01f, "po 6 klatkach nie może jeszcze dojść do pozycji z sieci (x=$midX, cel=$hostX)")

        repeat(40) { guest.advanceRemoteInterpolation(dt) }
        assertTrue(
            abs(guest.players.first().x - hostX) < 0.05f,
            "po ~0,75 s gość musi dogonić pozycję z sieci (x=${guest.players.first().x}, cel=$hostX)"
        )
    }

    @Test
    fun interpolationIsSmoothAndNeverOvershoots() {
        val host = hostEngine()
        val guest = guestEngine()
        val run = PlayerInput(right = true)
        repeat(120) { host.step(dt, run, idle) }
        host.drainSoundEvents()

        val snapshot = host.encodeSnapshot()
        val targetX = host.players.first().x
        guest.applySnapshot(snapshot, smooth = true)

        var prev = guest.players.first().x
        var maxJump = 0f
        repeat(60) {
            guest.advanceRemoteInterpolation(dt)
            val x = guest.players.first().x
            maxJump = maxOf(maxJump, abs(x - prev))
            assertTrue(x >= prev - 0.0001f, "ruch nie może się cofać (było $prev, jest $x)")
            assertTrue(x <= targetX + 0.001f, "nie może przestrzelić celu (x=$x, cel=$targetX)")
            prev = x
        }
        // 60 frames * ~0.14 tiles is the upper bound; a single jump cannot be huge
        assertTrue(maxJump < 1.2f, "pojedyncza klatka nie może skakać o $maxJump kafelka")
    }

    @Test
    fun bigJumpsSnapImmediately() {
        val host = hostEngine()
        val guest = guestEngine()
        repeat(30) { host.step(dt, idle, idle) }
        host.drainSoundEvents()

        // teleport/respawn: difference above SNAP_HARD_DISTANCE -> no smoothing
        host.players.first().x += 20f
        guest.applySnapshot(host.encodeSnapshot(), smooth = true)
        assertEquals(
            host.players.first().x, guest.players.first().x, 0.6f,
            "duży skok (teleport) musi być natychmiastowy"
        )
    }

    @Test
    fun snapshotStillUpdatesScoreStatusAndEnemiesInstantly() {
        val host = hostEngine()
        val guest = guestEngine()
        repeat(60) { host.step(dt, PlayerInput(right = true), idle) }
        host.drainSoundEvents()

        // we set score and coins in the snapshot header (engine setters are private)
        val parts = host.encodeSnapshot().split('~').toMutableList()
        val hdr = parts[0].split('|').toMutableList()
        hdr[2] = "777"
        hdr[3] = "42"
        parts[0] = hdr.joinToString("|")
        guest.applySnapshot(parts.joinToString("~"), smooth = true)

        assertEquals(42, guest.coins)
        assertEquals(777, guest.score)
        assertEquals(host.enemies.size, guest.enemies.size)
        assertEquals(host.players.size, guest.players.size)
    }

    @Test
    fun guestAdvancesParticlesWithoutRunningGameLogic() {
        val host = hostEngine()
        val guest = guestEngine()
        // trigger particles: fall from a height (landing dust)
        host.players.first().y -= 3f
        repeat(120) { host.step(dt, idle, idle) }
        host.drainSoundEvents()
        val snapshot = host.encodeSnapshot()
        guest.applySnapshot(snapshot, smooth = true)
        guest.particles.clear()
        guest.particles += Particle(x = 5f, y = 5f, vx = 2f, vy = 0f, life = 1f, maxLife = 1f, colorArgb = 0xFFFFFFFF)

        repeat(10) { guest.advanceRemoteInterpolation(dt) }

        val p = guest.particles.firstOrNull()
        assertTrue(p == null || p.x > 5f, "gość musi animować cząstki mimo braku step()")
        assertTrue(p == null || p.life < 1f, "cząstki muszą się starzeć")
        // a logika gry stoi: bez step() czas poziomu nie leci sam
        val timeBefore = guest.timeLeft
        repeat(10) { guest.advanceRemoteInterpolation(dt) }
        assertEquals(timeBefore, guest.timeLeft, 0.0001f, "interpolacja nie może liczyć logiki gry")
    }

    @Test
    fun interpolationSurvivesLevelEnterAndLeavesNoStaleTargets() {
        val host = hostEngine()
        val guest = guestEngine()
        val snapshot = host.encodeSnapshot()
        guest.applySnapshot(snapshot, smooth = true)

        // level change: the target must be cleared, and the player must land on the spawn
        host.nextLevel()
        repeat(5) { host.step(dt, idle, idle) }
        host.drainSoundEvents()
        guest.applySnapshot(host.encodeSnapshot(), smooth = true)
        repeat(30) { guest.advanceRemoteInterpolation(dt) }

        assertEquals(host.level.index, guest.level.index)
        assertEquals(host.players.first().x, guest.players.first().x, 0.1f)
    }

    @Test
    fun continuousStreamHasConstantVelocityWithout30HzVibration() {
        val host = hostEngine()
        val guest = guestEngine()
        host.enemies.clear()
        val sprint = PlayerInput(right = true, runHeld = true)

        // Warm up to steady-state running speed on host
        repeat(20) { host.step(dt, sprint, idle) }
        host.drainSoundEvents()
        guest.applySnapshot(host.encodeSnapshot(), smooth = false)

        val frameDeltas = mutableListOf<Float>()
        var prevX = guest.players.first().x
        for (frame in 0 until 55) {
            host.step(dt, sprint, idle)
            host.drainSoundEvents()
            // Send snapshots at 30 Hz (every 2nd 60 Hz frame)
            if (frame % 2 == 0) {
                guest.applySnapshot(host.encodeSnapshot(), smooth = true)
            }
            guest.advanceRemoteInterpolation(dt)
            val curX = guest.players.first().x
            if (frame >= 15) {
                frameDeltas += (curX - prevX)
            }
            prevX = curX
        }

        // Check consecutive frame-to-frame velocity jitter (the old exponential smoother oscillated ~0.054 tiles)
        var maxJitter = 0f
        for (i in 1 until frameDeltas.size) {
            maxJitter = maxOf(maxJitter, abs(frameDeltas[i] - frameDeltas[i - 1]))
        }
        assertTrue(
            maxJitter < 0.005f,
            "ruch gościa nie może drgać klatka po klatce przy 30 Hz snapshotach (maxJitter=$maxJitter)"
        )
        val avgDelta = frameDeltas.average().toFloat()
        assertTrue(avgDelta > 0.13f, "gość musi poruszać się z prędkością biegu (avgDelta=$avgDelta)")
    }

    @Test
    fun guestPreservesOnGroundAndAnimTimeAcrossSnapshots() {
        val host = hostEngine()
        val guest = guestEngine()
        val run = PlayerInput(right = true)
        repeat(20) { host.step(dt, run, idle) }
        host.drainSoundEvents()

        guest.applySnapshot(host.encodeSnapshot(), smooth = true)
        assertTrue(guest.players.first().onGround, "gość musi otrzymywać flagę onGround ze snapshotu")

        repeat(10) { guest.advanceRemoteInterpolation(dt) }
        val animBefore = guest.players.first().animTime
        assertTrue(animBefore > 0.1f, "animTime musi rosnąć na gościu")

        host.step(dt, run, idle)
        guest.applySnapshot(host.encodeSnapshot(), smooth = true)
        assertTrue(
            guest.players.first().animTime >= animBefore,
            "kolejny snapshot nie może resetować animTime gościa"
        )
    }
}
