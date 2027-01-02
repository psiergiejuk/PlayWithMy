package com.jumponly.core

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Pure JVM fixed-timestep physics & gameplay engine for Skoczki / Jump Bros.
 * Zero Android dependencies — runs identically on JVM tests, Host, and Guest preview.
 */
class JumpEngine(
    initialLevelIndex: Int = 1,
    val mode: GameMode = GameMode.SOLO,
    val p1Character: HeroCharacter = HeroCharacter.MILO,
    val p2Character: HeroCharacter = HeroCharacter.LUMI,
    initialScore: Int = 0,
    initialCoins: Int = 0,
    initialLives: Int = if (mode == GameMode.COOP_ONLINE) 5 else 3
) {
    var level: LevelDef = Levels.byIndex(initialLevelIndex)
        private set

    lateinit var tiles: Array<Array<TileType>>
        private set

    var players: MutableList<PlayerEntity> = mutableListOf()
        private set

    var enemies: MutableList<EnemyEntity> = mutableListOf()
        private set

    var items: MutableList<ItemEntity> = mutableListOf()
        private set

    var fireballs: MutableList<FireballEntity> = mutableListOf()
        private set

    var platforms: MutableList<MovingPlatform> = mutableListOf()
        private set

    var particles: MutableList<Particle> = mutableListOf()
        private set

    var popups: MutableList<FloatingPopup> = mutableListOf()
        private set

    var bumps: MutableList<BumpEffect> = mutableListOf()
        private set

    var status: GameStatus = GameStatus.PLAYING
        private set

    var score: Int = initialScore
        private set

    var coins: Int = initialCoins
        private set

    var levelCoins: Int = 0
        private set

    var lives: Int = initialLives
        private set

    var timeLeft: Float = 180f
        private set

    var elapsedTime: Float = 0f
        private set

    var bossDefeated: Boolean = false
        private set

    var axeTriggered: Boolean = false
        private set

    private var bridgeCollapseTimer = 0f
    private var nextEntityId = 1
    private var pendingLevelReload = false
    /** Monotonic host simulation clock (seconds) included in snapshots for jitter-free guest interpolation. */
    private var simClock = 0f

    // --- Smooth state playback for the guest (buffered linear snapshot interpolation) ---
    /** Single-snapshot fallback targets: id -> [x, y]. */
    private val playerSnapTargets = HashMap<Int, FloatArray>()
    private val enemySnapTargets = HashMap<Int, FloatArray>()
    private val fireballSnapTargets = HashMap<Int, FloatArray>()
    private val itemSnapTargets = HashMap<Int, FloatArray>()
    private val platformSnapTargets = HashMap<Int, FloatArray>()

    private class SnapFrame(
        val simTime: Float,
        val players: HashMap<Int, FloatArray>,
        val enemies: HashMap<Int, FloatArray>,
        val fireballs: HashMap<Int, FloatArray>,
        val items: HashMap<Int, FloatArray>,
        val platforms: HashMap<Int, FloatArray>
    )

    private val snapBuffer = ArrayDeque<SnapFrame>()
    private var interpTime: Float = 0f
    private var interpInitialized: Boolean = false

    /** true = currently in the world below (the "innerWorld" level of the current board). */
    var inInnerWorld: Boolean = false
        private set

    /** Index of the surface board to which we return from the underground. */
    private var surfaceLevelIndex: Int = -1

    /** Surface column where the player appears after exiting a pipe. */
    private var surfaceReturnCol: Int = 2
    private val pendingSounds = mutableListOf<SoundEvent>()

    init {
        loadLevel(initialLevelIndex, keepPowerForms = false)
    }

    fun drainSoundEvents(): List<SoundEvent> {
        if (pendingSounds.isEmpty()) return emptyList()
        val copy = pendingSounds.toList()
        pendingSounds.clear()
        return copy
    }

    fun loadLevel(
        index: Int,
        keepPowerForms: Boolean = true,
        grantRespawnGrace: Boolean = false
    ) {
        inInnerWorld = false
        loadDef(Levels.byIndex(index), keepPowerForms, grantRespawnGrace)
    }

    /** Builds the underground-level definition from the parent's world below. */
    private fun buildInnerDef(parent: LevelDef): LevelDef? {
        val inner = parent.innerWorld ?: return null
        return LevelDef(
            index = parent.index,
            code = parent.code + "▼",
            namePl = parent.namePl + " — podziemia",
            nameEn = parent.nameEn + " — underground",
            theme = parent.theme,
            rows = inner.rows,
            timeLimitSec = inner.timeLimitSec,
            platforms = emptyList(),
            pipes = inner.pipes,
            innerWorld = null
        )
    }

    /** Shared loader: takes a ready definition (surface or underground). */
    private fun loadDef(
        def: LevelDef,
        keepPowerForms: Boolean,
        grantRespawnGrace: Boolean
    ) {
        val oldP1Form = players.getOrNull(0)?.form ?: PowerForm.SMALL
        val oldP2Form = players.getOrNull(1)?.form ?: PowerForm.SMALL

        level = def
        tiles = Array(level.height) { r ->
            Array(level.width) { c ->
                Levels.charToTile(level.rows[r][c])
            }
        }
        enemies.clear()
        items.clear()
        fireballs.clear()
        particles.clear()
        popups.clear()
        bumps.clear()
        platforms.clear()

        var p1x = 2f
        var p1y = 10f
        var p2x = 4f
        var p2y = 10f

        for (r in 0 until level.height) {
            for (c in 0 until level.width) {
                when (level.rows[r][c]) {
                    'P' -> { p1x = c.toFloat(); p1y = (r + 1) - 0.90f }
                    'Q' -> { p2x = c.toFloat(); p2y = (r + 1) - 0.90f }
                    'o' -> items += ItemEntity(nextEntityId++, ItemKind.COIN, c + 0.15f, r + 0.15f)
                    '1' -> items += ItemEntity(nextEntityId++, ItemKind.WEAPON_SPREAD, c + 0.1f, r + 0.1f)
                    '3' -> items += ItemEntity(nextEntityId++, ItemKind.WEAPON_LASER, c + 0.1f, r + 0.1f)
                    '4' -> items += ItemEntity(nextEntityId++, ItemKind.WEAPON_RAPID, c + 0.1f, r + 0.1f)
                    'm' -> items += ItemEntity(nextEntityId++, ItemKind.WEAPON_MEGA, c + 0.1f, r + 0.1f)
                    'j' -> items += ItemEntity(nextEntityId++, ItemKind.SUPER_JUMP, c + 0.1f, r + 0.1f)
                    'g' -> enemies += EnemyEntity(
                        id = nextEntityId++, kind = EnemyKind.SHROOMLING,
                        x = c.toFloat(), y = (r + 1) - 0.82f, vx = -ENEMY_SPEED
                    )
                    't' -> enemies += EnemyEntity(
                        id = nextEntityId++, kind = EnemyKind.SHELLBACK,
                        x = c.toFloat(), y = (r + 1) - 0.82f, vx = -ENEMY_SPEED * 0.9f
                    )
                    'h' -> enemies += EnemyEntity(
                        id = nextEntityId++, kind = EnemyKind.HOPPER,
                        x = c.toFloat(), y = (r + 1) - 0.82f, vx = -ENEMY_SPEED * 0.7f
                    )
                    's' -> enemies += EnemyEntity(
                        id = nextEntityId++, kind = EnemyKind.SPIKY,
                        x = c.toFloat(), y = (r + 1) - 0.82f, vx = -ENEMY_SPEED * 0.85f
                    )
                    'f' -> enemies += EnemyEntity(
                        id = nextEntityId++, kind = EnemyKind.FLIER,
                        x = c.toFloat(), y = r.toFloat(), vx = -ENEMY_SPEED * 1.05f
                    )
                    'r' -> enemies += EnemyEntity(
                        id = nextEntityId++, kind = EnemyKind.SHOOTER,
                        x = c.toFloat(), y = (r + 1) - 0.82f, vx = 0f, actionTimer = 1.9f
                    )
                    'l' -> enemies += EnemyEntity(
                        id = nextEntityId++, kind = EnemyKind.SLIDERR,
                        x = c.toFloat(), y = (r + 1) - 0.82f, vx = -ENEMY_SPEED * 1.6f
                    )
                    'a' -> enemies += EnemyEntity(
                        id = nextEntityId++, kind = EnemyKind.SKYRAID,
                        x = c.toFloat(), y = r.toFloat(), vx = -ENEMY_SPEED * 1.1f
                    )
                    'X' -> enemies += EnemyEntity(
                        id = nextEntityId++, kind = EnemyKind.BOSS,
                        x = c.toFloat(), y = (r + 1) - EnemyKind.BOSS.defaultHeight, vx = -2.2f
                    )
                    'Y' -> enemies += EnemyEntity(
                        id = nextEntityId++, kind = EnemyKind.FROST_BOSS,
                        x = c.toFloat(), y = (r + 1) - EnemyKind.FROST_BOSS.defaultHeight, vx = -2.5f
                    )
                    'Z' -> enemies += EnemyEntity(
                        id = nextEntityId++, kind = EnemyKind.SHADOW_BOSS,
                        x = c.toFloat(), y = (r + 1) - EnemyKind.SHADOW_BOSS.defaultHeight, vx = -2.8f
                    )
                    'G' -> enemies += EnemyEntity(
                        id = nextEntityId++, kind = EnemyKind.FOREST_GOLEM,
                        x = c.toFloat(), y = (r + 1) - EnemyKind.FOREST_GOLEM.defaultHeight, vx = -1.8f
                    )
                    'V' -> enemies += EnemyEntity(
                        id = nextEntityId++, kind = EnemyKind.VOLCANO_KING,
                        x = c.toFloat(), y = (r + 1) - EnemyKind.VOLCANO_KING.defaultHeight, vx = -2.0f
                    )
                }
            }
        }

        level.platforms.forEach { spec ->
            platforms += MovingPlatform(
                id = nextEntityId++,
                x = spec.startX,
                y = spec.startY,
                width = spec.width,
                startX = spec.startX,
                startY = spec.startY,
                endX = spec.endX,
                endY = spec.endY,
                speed = spec.speed
            )
        }

        val p1Form = if (keepPowerForms) oldP1Form else PowerForm.SMALL
        val p1 = PlayerEntity(
            id = 1,
            character = p1Character,
            x = p1x,
            y = p1y,
            form = p1Form
        )
        if (p1Form != PowerForm.SMALL) p1.y = (floor(p1y + 0.90f) - p1.height)

        if (grantRespawnGrace) p1.hurtTimer = SPAWN_INVULN_SEC
        players = mutableListOf(p1)
        if (mode == GameMode.COOP_ONLINE) {
            val p2Form = if (keepPowerForms) oldP2Form else PowerForm.SMALL
            val p2 = PlayerEntity(
                id = 2,
                character = p2Character,
                x = p2x,
                y = p2y,
                form = p2Form
            )
            if (p2Form != PowerForm.SMALL) p2.y = (floor(p2y + 0.90f) - p2.height)
            if (grantRespawnGrace) p2.hurtTimer = SPAWN_INVULN_SEC
            players += p2
        }

        timeLeft = level.timeLimitSec.toFloat()
        elapsedTime = 0f
        levelCoins = 0
        bossDefeated = false
        axeTriggered = false
        bridgeCollapseTimer = 0f
        pendingLevelReload = false
        status = GameStatus.PLAYING
        clearRemoteInterpolation()
    }

    fun restartRun() {
        score = 0
        coins = 0
        lives = if (mode == GameMode.COOP_ONLINE) 5 else 3
        loadLevel(level.index, keepPowerForms = false, grantRespawnGrace = true)
    }

    fun restartFromBeginning() {
        score = 0
        coins = 0
        lives = if (mode == GameMode.COOP_ONLINE) 5 else 3
        loadLevel(1, keepPowerForms = false, grantRespawnGrace = true)
    }

    fun nextLevel() {
        if (level.index < Levels.ALL.size) {
            loadLevel(level.index + 1, keepPowerForms = true)
        } else {
            status = GameStatus.VICTORY
        }
    }

    fun togglePause() {
        if (status == GameStatus.PLAYING) status = GameStatus.PAUSED
        else if (status == GameStatus.PAUSED) status = GameStatus.PLAYING
    }

    fun setPaused(paused: Boolean) {
        if (paused && status == GameStatus.PLAYING) status = GameStatus.PAUSED
        else if (!paused && status == GameStatus.PAUSED) status = GameStatus.PLAYING
    }

    fun teleportToPartner(playerId: Int) {
        if (mode != GameMode.COOP_ONLINE || status != GameStatus.PLAYING) return
        val me = players.firstOrNull { it.id == playerId } ?: return
        val partner = players.firstOrNull { it.id != playerId && it.alive && !it.bubbled } ?: return
        me.x = partner.x
        me.y = (partner.y - 1.2f).coerceAtLeast(1f)
        me.vx = 0f
        me.vy = 0f
        me.bubbled = false
        me.standingOnPlayerId = 0
        me.hurtTimer = 1.2f
        emitSound(SoundEvent.RESCUE)
        spawnPopup(me.centerX, me.y, "POP!", 0xFF67E8F9)
    }

    fun tileAt(row: Int, col: Int): TileType {
        if (row < 0) return TileType.EMPTY
        if (row >= level.height) return TileType.EMPTY
        if (col < 0 || col >= level.width) return TileType.CASTLE_BLOCK
        return tiles[row][col]
    }

    fun step(dtRaw: Float, p1Input: PlayerInput, p2Input: PlayerInput = PlayerInput.IDLE) {
        if (status != GameStatus.PLAYING) return
        val dt = dtRaw.coerceIn(0f, 0.05f)
        if (dt <= 0f) return

        simClock += dt
        elapsedTime += dt
        timeLeft = (timeLeft - dt).coerceAtLeast(0f)

        updatePlatforms(dt)
        updateBumps(dt)

        if (axeTriggered) {
            bridgeCollapseTimer -= dt
            if (bridgeCollapseTimer <= 0f) {
                bridgeCollapseTimer = 0.08f
                collapseNextBridgeTile()
            }
        }

        val inputs = listOf(p1Input, p2Input)
        val prevPlayerX = FloatArray(players.size) { players[it].x }
        val updateOrder = if (players.size == 2 && players[0].standingOnPlayerId == players[1].id) {
            listOf(1, 0)
        } else {
            players.indices.toList()
        }
        for (i in updateOrder) {
            val player = players[i]
            val input = inputs.getOrElse(i) { PlayerInput.IDLE }
            updatePlayer(player, input, dt, prevPlayerX)
            if (pendingLevelReload) break
        }
        if (consumePendingLevelReload()) return

        // Check co-op rescue bubble popping when alive partner touches bubbled player
        if (mode == GameMode.COOP_ONLINE && players.size == 2) {
            val a = players[0]
            val b = players[1]
            checkBubbleRescue(a, b)
            checkBubbleRescue(b, a)
        }

        updateEnemies(dt)
        if (consumePendingLevelReload()) return

        updateItems(dt)
        updateFireballs(dt)
        if (consumePendingLevelReload()) return

        updateParticlesAndPopups(dt)

        if (timeLeft <= 0f) {
            players.filter { it.alive && !it.bubbled }.forEach { losePlayerLife(it, fallOut = true) }
            if (consumePendingLevelReload()) return
        }

        checkVictoryAndGameOver()
    }

    private fun consumePendingLevelReload(): Boolean {
        if (!pendingLevelReload) return false
        pendingLevelReload = false
        if (inInnerWorld) {
            // Death in the underground: return to the surface at the entrance, with invulnerability.
            returnToSurface(landingCol = surfaceReturnCol, grantRespawnGrace = true)
            return true
        }
        loadLevel(level.index, keepPowerForms = false, grantRespawnGrace = true)
        return true
    }

    private fun updatePlatforms(dt: Float) {
        for (p in platforms) {
            val prevX = p.x
            val prevY = p.y
            val dist = sqrt((p.endX - p.startX) * (p.endX - p.startX) + (p.endY - p.startY) * (p.endY - p.startY))
            if (dist > 0.01f) {
                p.t += (p.speed / dist) * dt * p.dir
                if (p.t >= 1f) {
                    p.t = 1f
                    p.dir = -1
                } else if (p.t <= 0f) {
                    p.t = 0f
                    p.dir = 1
                }
                p.x = p.startX + (p.endX - p.startX) * p.t
                p.y = p.startY + (p.endY - p.startY) * p.t
            }
            p.dx = p.x - prevX
            p.dy = p.y - prevY
        }
    }

    private fun updateBumps(dt: Float) {
        val it = bumps.iterator()
        while (it.hasNext()) {
            val b = it.next()
            b.timer -= dt
            if (b.timer <= 0f) it.remove()
        }
    }

    private fun updatePlayer(p: PlayerEntity, input: PlayerInput, dt: Float, prevPlayerX: FloatArray) {
        if (!p.alive || p.reachedGoal) return

        // Being pulled into a pipe: controls locked, the player sinks into the depths, then teleports to the exit.
        if (p.pipeTimer > 0f) {
            p.pipeTimer = (p.pipeTimer - dt).coerceAtLeast(0f)
            p.vx = 0f
            p.vy = 0f
            p.y += dt * 2.6f
            p.prevJumpHeld = input.jumpHeld
            p.prevFirePressed = input.firePressed
            if (p.pipeTimer <= 0f) finishPipeTravel(p)
            return
        }

        p.animTime += dt
        if (p.hurtTimer > 0f) p.hurtTimer = (p.hurtTimer - dt).coerceAtLeast(0f)
        if (p.starTimer > 0f) p.starTimer = (p.starTimer - dt).coerceAtLeast(0f)
        if (p.fireCooldown > 0f) p.fireCooldown = (p.fireCooldown - dt).coerceAtLeast(0f)
        if (p.dropThroughTimer > 0f) p.dropThroughTimer = (p.dropThroughTimer - dt).coerceAtLeast(0f)
        if (p.superJumpTimer > 0f) p.superJumpTimer = (p.superJumpTimer - dt).coerceAtLeast(0f)
        if (p.slideTimer > 0f) p.slideTimer = (p.slideTimer - dt).coerceAtLeast(0f)

        // Co-op rescue bubble floats gently toward partner
        if (p.bubbled) {
            p.standingOnPlayerId = 0
            p.bubbleTimer += dt
            val partner = players.firstOrNull { it.id != p.id && it.alive && !it.bubbled }
            if (partner != null) {
                val tx = partner.x - p.x
                val ty = (partner.y - 1.4f) - p.y
                p.x += tx * (dt * 2.2f)
                p.y += ty * (dt * 2.2f)
                if (p.bubbleTimer > 6.5f && abs(tx) < 1.5f) {
                    popBubble(p)
                }
            }
            p.prevJumpHeld = input.jumpHeld
            p.prevFirePressed = input.firePressed
            return
        }

        val wasStandingOnId = p.standingOnPlayerId
        val jumpJustPressed = input.jumpHeld && !p.prevJumpHeld
        val fireJustPressed = input.firePressed && !p.prevFirePressed
        p.prevJumpHeld = input.jumpHeld
        p.prevFirePressed = input.firePressed

        // Horizontal movement
        val onIce = p.onGround && standsOnIcyTile(p)
        // Slide transition: leaving the ice, the player still slides briefly.
        if (p.wasOnIce && !onIce && abs(p.vx) > 2f) {
            p.slideTimer = 0.35f
        }
        p.wasOnIce = onIce
        val maxSpeed = when {
            onIce -> ICE_SLIDE_SPEED
            else -> if (input.runHeld) RUN_SPEED else WALK_SPEED
        }
        val moveDir = (if (input.right) 1f else 0f) - (if (input.left) 1f else 0f)
        if (moveDir != 0f) {
            p.facingRight = moveDir > 0f
            val accel = if (p.onGround) GROUND_ACCEL else AIR_ACCEL
            p.vx += moveDir * accel * dt
            if (abs(p.vx) > maxSpeed) {
                p.vx = if (p.vx > 0f) maxSpeed else -maxSpeed
            }
        } else {
            // Ice: minimal friction — the player slides if they were moving. After leaving the ice
            // they still slide briefly (slideTimer).
            val decel = when {
                onIce -> ICE_FRICTION
                p.slideTimer > 0f -> SLIDE_FRICTION
                else -> if (p.onGround) GROUND_FRICTION else AIR_FRICTION
            }
            if (abs(p.vx) <= decel * dt) p.vx = 0f
            else p.vx -= (if (p.vx > 0f) 1f else -1f) * decel * dt
        }

        // Coyote & jump buffering
        if (p.onGround) p.coyoteTimer = COYOTE_TIME else p.coyoteTimer = (p.coyoteTimer - dt).coerceAtLeast(0f)
        if (jumpJustPressed) p.jumpBufferTimer = JUMP_BUFFER_TIME else p.jumpBufferTimer = (p.jumpBufferTimer - dt).coerceAtLeast(0f)

        var jumpedOffPartner = false
        if (p.jumpBufferTimer > 0f && p.coyoteTimer > 0f) {
            jumpedOffPartner = p.standingOnPlayerId != 0
            val superJump = p.superJumpTimer > 0f
            p.vy = when {
                jumpedOffPartner -> COOP_BOOST_JUMP_VY
                superJump -> SUPER_JUMP_VY
                else -> JUMP_VY
            }
            p.onGround = false
            p.standingOnPlayerId = 0
            p.coyoteTimer = 0f
            p.jumpBufferTimer = 0f
            if (jumpedOffPartner) {
                emitSound(SoundEvent.SPRING)
                spawnParticles(p.centerX, p.y + p.height, 0xFF38BDF8, 8)
                spawnPopup(p.centerX, p.y - 0.1f, "BOOST!", 0xFF38BDF8)
            } else {
                emitSound(SoundEvent.JUMP)
            }
        }

        // Variable jump height (short hop when releasing jump while moving up)
        if (!input.jumpHeld && p.vy < -5.5f) {
            p.vy *= 0.86f
        }

        // Shooting — the weapon depends on the active weapon (fire / spread / laser / rapid)
        val weapon = p.activeWeapon
        if (fireJustPressed && weapon != null && p.fireCooldown <= 0f) {
            val activePlayerFireballs = fireballs.count { !it.fromBoss }
            if (activePlayerFireballs < maxProjectilesFor(weapon)) {
                p.fireCooldown = cooldownFor(weapon)
                spawnProjectiles(p, weapon)
                emitSound(SoundEvent.FIREBALL)
            }
        }

        // Gravity
        val grav = if (p.vy > 0f) GRAVITY * 1.15f else GRAVITY
        p.vy = (p.vy + grav * dt).coerceAtMost(MAX_FALL_SPEED)

        // Carry horizontally with partner if standing on their head
        val prevBottom = p.y + p.height
        if (wasStandingOnId != 0 && !jumpedOffPartner) {
            val hostIdx = players.indexOfFirst { it.id == wasStandingOnId }
            if (hostIdx >= 0) {
                val host = players[hostIdx]
                if (host.alive && !host.bubbled && !host.reachedGoal) {
                    val carryDx = host.x - prevPlayerX[hostIdx]
                    if (carryDx != 0f) {
                        val savedVx = p.vx
                        p.x = (p.x + carryDx).coerceIn(0f, (level.width - p.width).coerceAtLeast(0f))
                        p.vx = carryDx
                        resolveHorizontalTiles(p)
                        p.vx = savedVx
                    }
                }
            }
        }

        val wasOnGround = p.onGround
        val fallSpeed = p.vy

        // Move X and resolve solid walls
        p.x += p.vx * dt
        p.x = p.x.coerceIn(0f, (level.width - p.width).coerceAtLeast(0f))
        resolveHorizontalTiles(p)

        // Pipe entry: stand over the mouth and press "down"
        if (input.down && p.onGround && p.pipeTimer <= 0f) {
            val pipeIdx = findPipeUnder(p)
            if (pipeIdx >= 0) {
                p.pipeIndex = pipeIdx
                p.pipeTimer = PIPE_TRAVEL_TIME
                p.vx = 0f
                p.vy = 0f
                p.standingOnPlayerId = 0
                emitSound(SoundEvent.BUMP)
                return
            }
        }

        // Drop through a one-way platform (down direction)
        if (input.down && p.onGround && standsOnOneWayTile(p)) {
            p.dropThroughTimer = DROP_THROUGH_TIME
            p.onGround = false
        }

        // Move Y and resolve solid + one-way platforms + partner head-stand
        p.onGround = false
        p.standingOnPlayerId = 0
        p.y += p.vy * dt
        resolveVerticalTiles(p, prevBottom)
        resolveMovingPlatforms(p, prevBottom)
        if (!p.onGround && !jumpedOffPartner) {
            resolvePlayerStacking(p, prevBottom, wasStandingOnId)
        }

        // Landing dust — visual feedback (drawn by the existing particles)
        if (!wasOnGround && p.onGround && fallSpeed > LANDING_DUST_MIN_SPEED) {
            val strength = ((fallSpeed - LANDING_DUST_MIN_SPEED) / 10f).coerceIn(0.2f, 1f)
            spawnParticles(p.centerX, p.y + p.height, 0xFFE2E8F0, (3 + (strength * 5).toInt()))
        }

        // Check tiles overlapped for coins/hazards/goal
        checkPlayerTileInteractions(p)
        if (!p.alive || pendingLevelReload) return

        // Pit fall
        if (p.y > level.height + 1.5f) {
            losePlayerLife(p, fallOut = true)
        }
    }

    private fun maxProjectilesFor(weapon: WeaponKind): Int = when (weapon) {
        WeaponKind.FIRE -> 4
        WeaponKind.SPREAD -> 8
        WeaponKind.LASER -> 3
        WeaponKind.RAPID -> 10
        WeaponKind.MEGA -> 3
    }

    private fun cooldownFor(weapon: WeaponKind): Float = when (weapon) {
        WeaponKind.FIRE -> 0.25f
        WeaponKind.SPREAD -> 0.34f
        WeaponKind.LASER -> 0.30f
        WeaponKind.RAPID -> 0.09f
        WeaponKind.MEGA -> 0.55f
    }

    /** Creates projectile(s) for a given weapon. Coordinates counted from the player, direction from `facingRight`. */
    private fun spawnProjectiles(p: PlayerEntity, weapon: WeaponKind) {
        val dir = if (p.facingRight) 1f else -1f
        val muzzleX = if (p.facingRight) p.x + p.width else p.x - 0.35f
        val muzzleY = p.y + p.height * 0.4f
        fun spawn(vx: Float, vy: Float, life: Float) {
            fireballs += FireballEntity(
                id = nextEntityId++,
                fromBoss = false,
                x = muzzleX,
                y = muzzleY,
                vx = vx * dir,
                vy = vy,
                life = life,
                kind = weapon
            )
        }
        when (weapon) {
            WeaponKind.FIRE -> spawn(vx = 12.5f, vy = 1.5f, life = 3.0f)
            WeaponKind.SPREAD -> {
                spawn(vx = 11.0f, vy = -2.6f, life = 2.6f)
                spawn(vx = 12.0f, vy = 0.4f, life = 2.6f)
                spawn(vx = 11.0f, vy = 3.2f, life = 2.6f)
            }
            WeaponKind.LASER -> spawn(vx = 18.0f, vy = 0f, life = 1.6f)
            WeaponKind.RAPID -> spawn(vx = 15.0f, vy = 0.8f, life = 1.8f)
            WeaponKind.MEGA -> spawn(vx = MEGA_FIRE_VX, vy = 0f, life = 2.4f)
        }
    }

    private fun resolvePlayerStacking(p: PlayerEntity, prevBottom: Float, wasStandingOnId: Int) {
        if (players.size < 2 || p.vy < 0f) return
        for (other in players) {
            if (other.id == p.id || !other.alive || other.bubbled || other.reachedGoal) continue
            if (other.standingOnPlayerId == p.id) continue

            val overlapsX = p.x + p.width > other.x + 0.08f && p.x < other.x + other.width - 0.08f
            if (!overlapsX) continue

            val wasRiding = wasStandingOnId == other.id
            val topTolerance = if (wasRiding) 0.55f else 0.35f
            val bottomReach = if (wasRiding) other.y - 0.15f else other.y
            if (prevBottom <= other.y + topTolerance && p.y + p.height >= bottomReach) {
                val targetY = other.y - p.height
                val topRow = floor(targetY + 0.05f).toInt()
                val leftCol = floor(p.x + 0.06f).toInt()
                val rightCol = floor(p.x + p.width - 0.06f).toInt()
                if ((leftCol..rightCol).any { tileAt(topRow, it).solid }) {
                    p.y = topRow + 1f
                    p.vy = 0f
                    return
                }
                p.y = targetY
                p.vy = 0f
                p.onGround = true
                p.standingOnPlayerId = other.id
                return
            }
        }
    }

    private fun resolveHorizontalTiles(p: PlayerEntity) {
        val topRow = floor(p.y + 0.05f).toInt()
        val botRow = floor(p.y + p.height - 0.05f).toInt()

        if (p.vx > 0f) {
            val rightCol = floor(p.x + p.width).toInt()
            for (r in topRow..botRow) {
                if (tileAt(r, rightCol).solid) {
                    p.x = rightCol - p.width
                    p.vx = 0f
                    break
                }
            }
        } else if (p.vx < 0f) {
            val leftCol = floor(p.x).toInt()
            for (r in topRow..botRow) {
                if (tileAt(r, leftCol).solid) {
                    p.x = leftCol + 1f
                    p.vx = 0f
                    break
                }
            }
        }
    }

    /** Finds the pipe over whose mouth the player stands. Returns the index in `level.pipes` or -1. */
    private fun findPipeUnder(p: PlayerEntity): Int {
        val centerCol = floor(p.centerX).toInt()
        val belowRow = floor(p.y + p.height + 0.08f).toInt()
        val below = tileAt(belowRow, centerCol)
        if (below != TileType.PIPE_TL && below != TileType.PIPE_TR) return -1
        return level.pipes.indexOfFirst { spec ->
            centerCol == spec.entryCol || centerCol == spec.entryCol + 1
        }
    }

    /** Enters the world below via a pipe. Returns true if successful. */
    private fun enterInnerWorld(returnCol: Int): Boolean {
        val innerDef = buildInnerDef(level) ?: return false
        surfaceLevelIndex = level.index
        surfaceReturnCol = returnCol
        inInnerWorld = true
        loadDef(innerDef, keepPowerForms = true, grantRespawnGrace = false)
        val spawnCol = level.innerWorld?.spawnCol ?: 2
        placePlayerOnGround(spawnCol.coerceIn(0, level.width - 2))
        spawnPopup(players.firstOrNull()?.centerX ?: 0f, players.firstOrNull()?.y ?: 0f, "PODZIEMIA!", 0xFF34D399)
        emitSound(SoundEvent.RESCUE)
        return true
    }

    /** Returns to the surface (after exiting a pipe or dying in the underground). */
    private fun returnToSurface(landingCol: Int, grantRespawnGrace: Boolean) {
        val target = if (surfaceLevelIndex > 0) surfaceLevelIndex else level.index
        inInnerWorld = false
        loadDef(Levels.byIndex(target), keepPowerForms = true, grantRespawnGrace = grantRespawnGrace)
        placePlayerOnGround(landingCol.coerceIn(0, level.width - 2))
        if (grantRespawnGrace) {
            players.forEach { it.hurtTimer = SPAWN_INVULN_SEC }
        }
    }

    /** Places the player on the ground in the given column (at the first solid tile from the bottom). */
    private fun placePlayerOnGround(col: Int) {
        for (p in players) {
            val c = col.coerceIn(0, level.width - 1)
            var groundRow = level.height - 1
            for (r in level.height - 1 downTo 1) {
                if (tileAt(r, c).solid && !tileAt(r - 1, c).solid) {
                    groundRow = r
                    break
                }
            }
            p.x = c.toFloat()
            p.y = groundRow - p.height
            p.vx = 0f
            p.vy = 0f
            p.onGround = true
            p.dropThroughTimer = 0f
            p.pipeTimer = 0f
            p.pipeIndex = -1
            p.superJumpTimer = 0f
            p.slideTimer = 0f
            p.wasOnIce = false
        }
    }

    /** Finishes the pipe travel: teleport to the exit + optional reward for a bonus pipe. */
    private fun finishPipeTravel(p: PlayerEntity) {
        val idx = p.pipeIndex
        p.pipeIndex = -1
        p.pipeTimer = 0f
        if (idx !in level.pipes.indices) return
        val spec = level.pipes[idx]

        // Pipe channel travel: the visual sinking effect happens in [updatePlayer].
        spawnParticles(p.centerX, p.centerY, 0xFF94A3B8, 10)

        when (spec.kind) {
            // "Positive" pipe (full of coins): channel transport, collecting coins + score.
            // Coins/score are awarded on channel travel regardless of the destination.
            PipeKind.POSITIVE_FULL -> {
                coins += POSITIVE_PIPE_COINS
                score += POSITIVE_PIPE_SCORE
                levelCoins += POSITIVE_PIPE_COINS
                spawnPopup(players.firstOrNull()?.centerX ?: 0f, players.firstOrNull()?.y ?: 0f, "+${POSITIVE_PIPE_COINS}!", 0xFF34D399)
                for (i in 0 until POSITIVE_PIPE_COINS) {
                    spawnParticles(p.centerX + (i - 2) * 0.25f, p.centerY, 0xFFFACC15, 3)
                }
                emitSound(SoundEvent.POWER_UP)
                // If a surface level has an underground world, the pipe leads into it (Mario-style).
                if (!inInnerWorld && enterInnerWorld(returnCol = spec.exitCol)) return
                placePlayerOnGround(spec.exitCol)
            }

            // "Negative" pipe (empty): transport backward, loses time — a time trap.
            PipeKind.NEGATIVE_EMPTY -> {
                placePlayerOnGround(spec.exitCol)
                timeLeft = (timeLeft - NEGATIVE_PIPE_TIME_PENALTY_SEC).coerceAtLeast(0f)
                spawnPopup(
                    players.firstOrNull()?.centerX ?: 0f,
                    players.firstOrNull()?.y ?: 0f,
                    "-${NEGATIVE_PIPE_TIME_PENALTY_SEC.toInt()}s",
                    0xFFF87171
                )
                emitSound(SoundEvent.HURT)
            }

            // Exit from the underground to the surface — at the column saved on entry.
            PipeKind.RETURN_TO_SURFACE -> {
                val landing = if (inInnerWorld) surfaceReturnCol else spec.exitCol
                returnToSurface(landingCol = landing, grantRespawnGrace = false)
                spawnPopup(players.firstOrNull()?.centerX ?: 0f, players.firstOrNull()?.y ?: 0f, "NA GÓRĘ!", 0xFF34D399)
                emitSound(SoundEvent.POWER_UP)
            }

            // Wrong pipe: loops back to the underground entrance.
            PipeKind.WRONG_LOOP -> {
                val back = level.innerWorld?.spawnCol ?: 2
                placePlayerOnGround(back)
                spawnPopup(players.firstOrNull()?.centerX ?: 0f, players.firstOrNull()?.y ?: 0f, "ZŁA RURA!", 0xFFF87171)
                emitSound(SoundEvent.BUMP)
            }
        }
    }

    /** Is the player standing on a tile that is only "one-way" (cloud, co-op platform)? */
    private fun standsOnOneWayTile(p: PlayerEntity): Boolean {
        val row = floor(p.y + p.height + 0.08f).toInt()
        val leftCol = floor(p.x + 0.06f).toInt()
        val rightCol = floor(p.x + p.width - 0.06f).toInt()
        if (leftCol > rightCol) return false
        return (leftCol..rightCol).any { tileAt(row, it).oneWay }
    }

    /** Is the player standing on an ice tile (slide)? */
    private fun standsOnIcyTile(p: PlayerEntity): Boolean {
        val row = floor(p.y + p.height + 0.08f).toInt()
        val leftCol = floor(p.x + 0.06f).toInt()
        val rightCol = floor(p.x + p.width - 0.06f).toInt()
        if (leftCol > rightCol) return false
        return (leftCol..rightCol).any { tileAt(row, it).icy }
    }

    private fun resolveVerticalTiles(p: PlayerEntity, prevBottom: Float) {
        val leftCol = floor(p.x + 0.06f).toInt()
        val rightCol = floor(p.x + p.width - 0.06f).toInt()

        if (p.vy >= 0f) {
            val botRow = floor(p.y + p.height).toInt()
            for (c in leftCol..rightCol) {
                val t = tileAt(botRow, c)
                if (t.solid) {
                    p.y = botRow - p.height
                    if (t == TileType.SPRING) {
                        p.vy = SPRING_VY
                        p.onGround = false
                        emitSound(SoundEvent.SPRING)
                        spawnParticles(c + 0.5f, botRow.toFloat(), 0xFF38BDF8, 6)
                    } else {
                        p.vy = 0f
                        p.onGround = true
                    }
                    break
                } else if (t.oneWay && p.dropThroughTimer <= 0f && prevBottom <= botRow + 0.16f) {
                    p.y = botRow - p.height
                    p.vy = 0f
                    p.onGround = true
                    break
                }
            }
        } else {
            val topRow = floor(p.y).toInt()
            var hitCol = -1
            var bestDist = Float.MAX_VALUE
            for (c in leftCol..rightCol) {
                if (tileAt(topRow, c).solid) {
                    val dist = abs((c + 0.5f) - p.centerX)
                    if (dist < bestDist) {
                        bestDist = dist
                        hitCol = c
                    }
                }
            }
            if (hitCol >= 0) {
                p.y = topRow + 1f
                p.vy = 1.2f
                bumpTile(p, topRow, hitCol)
            }
        }
    }

    private fun resolveMovingPlatforms(p: PlayerEntity, prevBottom: Float) {
        if (p.vy < 0f) return
        for (plat in platforms) {
            val overlapsX = p.x + p.width > plat.x + 0.05f && p.x < plat.x + plat.width - 0.05f
            if (overlapsX && prevBottom <= plat.y + 0.25f && p.y + p.height >= plat.y) {
                p.y = plat.y - p.height
                p.x = (p.x + plat.dx).coerceIn(0f, level.width - p.width)
                p.vy = 0f
                p.onGround = true
                return
            }
        }
    }

    private fun bumpTile(p: PlayerEntity, row: Int, col: Int) {
        if (row !in 0 until level.height || col !in 0 until level.width) return
        val tile = tiles[row][col]
        when (tile) {
            TileType.QUESTION_COIN -> {
                tiles[row][col] = TileType.USED_BLOCK
                bumps += BumpEffect(row, col)
                addCoin(col + 0.5f, row - 0.4f)
            }
            TileType.QUESTION_POWER -> {
                tiles[row][col] = TileType.USED_BLOCK
                bumps += BumpEffect(row, col)
                val spawnKind = if (p.form == PowerForm.SMALL) ItemKind.MUSHROOM else ItemKind.FIRE_ORB
                items += ItemEntity(
                    id = nextEntityId++,
                    kind = spawnKind,
                    x = col + 0.1f,
                    y = row - 0.05f,
                    vx = if (spawnKind == ItemKind.MUSHROOM) 2.2f else 0f,
                    riseTimer = 0.35f
                )
                emitSound(SoundEvent.BUMP)
            }
            TileType.QUESTION_STAR -> {
                tiles[row][col] = TileType.USED_BLOCK
                bumps += BumpEffect(row, col)
                items += ItemEntity(
                    id = nextEntityId++,
                    kind = ItemKind.STAR,
                    x = col + 0.1f,
                    y = row - 0.05f,
                    vx = 3.2f,
                    vy = -6f,
                    riseTimer = 0.3f
                )
                emitSound(SoundEvent.BUMP)
            }
            TileType.QUESTION_ONEUP -> {
                tiles[row][col] = TileType.USED_BLOCK
                bumps += BumpEffect(row, col)
                items += ItemEntity(
                    id = nextEntityId++,
                    kind = ItemKind.ONE_UP,
                    x = col + 0.1f,
                    y = row - 0.05f,
                    vx = 2.4f,
                    riseTimer = 0.35f
                )
                emitSound(SoundEvent.BUMP)
            }
            TileType.BRICK -> {
                if (p.form != PowerForm.SMALL) {
                    tiles[row][col] = TileType.EMPTY
                    score += 50
                    emitSound(SoundEvent.BREAK_BRICK)
                    spawnParticles(col + 0.5f, row + 0.5f, 0xFFB45309, 10)
                } else {
                    bumps += BumpEffect(row, col)
                    emitSound(SoundEvent.BUMP)
                }
            }
            else -> emitSound(SoundEvent.BUMP)
        }
        // Knock enemies standing right on top of the bumped block
        for (e in enemies) {
            if (!e.alive || e.kind == EnemyKind.BOSS) continue
            if (e.x + e.width > col && e.x < col + 1f && abs((e.y + e.height) - row) < 0.35f) {
                defeatEnemy(e, bonus = 200)
            }
        }
    }

    private fun checkPlayerTileInteractions(p: PlayerEntity) {
        val leftCol = floor(p.x + 0.05f).toInt()
        val rightCol = floor(p.x + p.width - 0.05f).toInt()
        val topRow = floor(p.y + 0.05f).toInt()
        val botRow = floor(p.y + p.height - 0.05f).toInt()

        for (r in topRow..botRow) {
            for (c in leftCol..rightCol) {
                when (tileAt(r, c)) {
                    TileType.LAVA -> {
                        losePlayerLife(p, fallOut = true)
                        return
                    }
                    TileType.SPIKES -> {
                        damagePlayer(p)
                        if (!p.alive || pendingLevelReload) return
                    }
                    TileType.FLAGPOLE, TileType.FLAG_TOP -> {
                        if (!p.reachedGoal) {
                            p.reachedGoal = true
                            val bonus = ((level.height - r).coerceAtLeast(1)) * 100
                            score += bonus + (timeLeft.toInt() * 5)
                            spawnPopup(p.centerX, p.y, "+$bonus", 0xFFFDE047)
                            emitSound(SoundEvent.LEVEL_CLEAR)
                        }
                    }
                    TileType.AXE -> {
                        if (!axeTriggered) {
                            axeTriggered = true
                            bossDefeated = true
                            tiles[r][c] = TileType.EMPTY
                            bridgeCollapseTimer = 0.06f
                            emitSound(SoundEvent.AXE_DROP)
                            spawnParticles(c + 0.5f, r + 0.5f, 0xFFFACC15, 14)
                            score += 1000
                            spawnPopup(c + 0.5f, r - 0.4f, "+1000", 0xFFFACC15)
                            enemies.filter { it.kind.isBoss && it.alive }.forEach {
                                it.alive = false
                                spawnParticles(it.x + it.width / 2f, it.y + it.height / 2f, 0xFFEF4444, 18)
                            }
                            players.filter { it.alive }.forEach { it.reachedGoal = true }
                        }
                    }
                    else -> Unit
                }
            }
        }
    }

    private fun collapseNextBridgeTile() {
        for (r in 0 until level.height) {
            for (c in level.width - 1 downTo 0) {
                if (tiles[r][c] == TileType.BRIDGE) {
                    tiles[r][c] = TileType.EMPTY
                    spawnParticles(c + 0.5f, r + 0.5f, 0xFF92400E, 6)
                    return
                }
            }
        }
    }

    private fun updateEnemies(dt: Float) {
        val it = enemies.iterator()
        while (it.hasNext()) {
            val e = it.next()
            if (!e.alive) {
                it.remove()
                continue
            }
            if (e.squashTimer > 0f) {
                e.squashTimer -= dt
                if (e.squashTimer <= 0f) it.remove()
                continue
            }

            e.animTime += dt

            when {
                e.kind.isBoss -> {
                    e.vy = (e.vy + GRAVITY * dt).coerceAtMost(MAX_FALL_SPEED)
                    updateBoss(e, dt)
                }
                e.kind == EnemyKind.FLIER -> {
                    updateFlier(e, dt)
                }
                e.kind == EnemyKind.SHOOTER -> {
                    e.vy = (e.vy + GRAVITY * dt).coerceAtMost(MAX_FALL_SPEED)
                    updateShooter(e, dt)
                }
                e.kind == EnemyKind.SLIDERR -> {
                    // Ice slider: fast, slippery — after bouncing off a wall it starts sliding.
                    e.vy = (e.vy + GRAVITY * dt).coerceAtMost(MAX_FALL_SPEED)
                    if (onSolidGround(e)) {
                        val aheadCol = floor(if (e.vx > 0f) e.x + e.width + 0.1f else e.x - 0.1f).toInt()
                        val belowRow = floor(e.y + e.height + 0.15f).toInt()
                        val ahead = tileAt(belowRow, aheadCol)
                        if (ahead.icy) {
                            // On ice: slide — gentle acceleration up to the slide speed.
                            if (abs(e.vx) < ICE_SLIDE_SPEED) {
                                e.vx += (if (e.vx > 0f) 1f else -1f) * ICE_SLIDE_SPEED * 0.35f * dt
                            }
                        } else if (!ahead.solid) {
                            // Edge — bounce.
                            e.vx = -e.vx
                        }
                    }
                    moveEnemyWithCollisions(e, dt)
                }
                e.kind == EnemyKind.SKYRAID -> {
                    updateSkyraid(e, dt)
                }
                else -> {
                    e.vy = (e.vy + GRAVITY * dt).coerceAtMost(MAX_FALL_SPEED)
                    if (e.kind == EnemyKind.HOPPER && abs(e.vy) < 0.05f && onSolidGround(e)) {
                        e.actionTimer -= dt
                        if (e.actionTimer <= 0f) {
                            e.vy = -10.5f
                            e.actionTimer = 1.4f
                        }
                    }
                    if (e.kind == EnemyKind.SPIKY && onSolidGround(e)) {
                        val aheadCol = floor(if (e.vx > 0f) e.x + e.width + 0.1f else e.x - 0.1f).toInt()
                        val belowRow = floor(e.y + e.height + 0.15f).toInt()
                        if (!tileAt(belowRow, aheadCol).solid) {
                            e.vx = -e.vx
                        }
                    }
                    moveEnemyWithCollisions(e, dt)
                }
            }

            // Moving shell knocks out other enemies
            if (e.kind == EnemyKind.SHELLBACK && e.inShell && e.shellMoving) {
                for (other in enemies) {
                    if (other.id == e.id || !other.alive || other.squashTimer > 0f) continue
                    if (overlaps(e.x, e.y, e.width, e.height, other.x, other.y, other.width, other.height)) {
                        if (other.kind.isBoss) {
                            hitBoss(other)
                            e.vx = -e.vx
                        } else {
                            defeatEnemy(other, bonus = 200)
                        }
                    }
                }
            }

            // Check enemy vs players
            for (p in players) {
                if (!p.alive || p.bubbled || p.reachedGoal) continue
                if (!overlaps(p.x, p.y, p.width, p.height, e.x, e.y, e.width, e.height)) continue

                if (p.starTimer > 0f) {
                    if (e.kind.isBoss) hitBoss(e) else defeatEnemy(e, bonus = 300)
                    continue
                }

                val isStomp = p.vy > 0f && (p.y + p.height - p.vy * dt) <= e.y + e.height * 0.55f
                if (isStomp) {
                    if (e.kind == EnemyKind.SPIKY) {
                        damagePlayer(p)
                        if (pendingLevelReload) return
                    } else {
                        p.vy = -11.8f
                        if (e.kind.isBoss) {
                            hitBoss(e)
                        } else if (e.kind == EnemyKind.SHELLBACK && !e.inShell) {
                            e.inShell = true
                            e.shellMoving = false
                            e.vx = 0f
                            e.height = 0.62f
                            e.y += 0.2f
                            score += 100
                            emitSound(SoundEvent.STOMP)
                            spawnPopup(e.x + e.width / 2f, e.y, "+100", 0xFFFDE047)
                        } else if (e.kind == EnemyKind.SHELLBACK && e.inShell && !e.shellMoving) {
                            e.shellMoving = true
                            e.vx = if (p.centerX < e.x + e.width / 2f) SHELL_SPEED else -SHELL_SPEED
                            emitSound(SoundEvent.STOMP)
                        } else {
                            defeatEnemy(e, bonus = 100)
                        }
                    }
                } else if (e.kind == EnemyKind.SHELLBACK && e.inShell && !e.shellMoving) {
                    e.shellMoving = true
                    e.vx = if (p.centerX < e.x + e.width / 2f) SHELL_SPEED else -SHELL_SPEED
                    p.x += if (e.vx > 0f) -0.25f else 0.25f
                    emitSound(SoundEvent.BUMP)
                } else {
                    damagePlayer(p)
                    if (pendingLevelReload) return
                }
            }

            if (e.y > level.height + 2f) {
                if (e.kind.isBoss) {
                    bossDefeated = true
                    players.filter { it.alive }.forEach { it.reachedGoal = true }
                }
                e.alive = false
            }
        }
    }

    private fun updateFlier(e: EnemyEntity, dt: Float) {
        e.x += e.vx * dt
        if (e.x < e.homeX - 4.5f) {
            e.x = e.homeX - 4.5f
            e.vx = abs(e.vx)
        } else if (e.x > e.homeX + 4.5f) {
            e.x = e.homeX + 4.5f
            e.vx = -abs(e.vx)
        }
        val midRow = floor(e.y + e.height * 0.5f).toInt()
        val frontCol = floor(if (e.vx > 0f) e.x + e.width else e.x).toInt()
        if (tileAt(midRow, frontCol).solid) {
            e.vx = -e.vx
        }
        e.facingRight = e.vx > 0f
        e.y = (e.baseY + kotlin.math.sin(e.animTime * 3.4f) * 0.95f).coerceIn(1.2f, level.height - 2.5f)
    }

    /** Flying island-head: flies in a gentle wavy straight pattern, throws projectiles at the player. */
    private fun updateSkyraid(e: EnemyEntity, dt: Float) {
        e.x += e.vx * dt
        if (e.x < e.homeX - 5f) {
            e.x = e.homeX - 5f
            e.vx = abs(e.vx)
        } else if (e.x > e.homeX + 5f) {
            e.x = e.homeX + 5f
            e.vx = -abs(e.vx)
        }
        e.facingRight = e.vx > 0f
        e.y = (e.baseY + kotlin.math.sin(e.animTime * 2.2f) * 1.2f).coerceIn(1.5f, level.height - 2.8f)

        // Attack: throws a projectile at the nearest nearby player.
        val target = players.filter { it.alive && !it.bubbled }
            .minByOrNull { abs(it.centerX - (e.x + e.width / 2f)) }
        if (target != null) {
            e.facingRight = target.centerX > e.x + e.width / 2f
            val dist = abs(target.centerX - (e.x + e.width / 2f))
            e.actionTimer -= dt
            if (e.actionTimer <= 0f && dist < 16f) {
                e.actionTimer = 2.4f
                val dir = if (e.facingRight) 1f else -1f
                fireballs += FireballEntity(
                    id = nextEntityId++,
                    fromBoss = true,
                    x = if (dir > 0f) e.x + e.width else e.x - 0.45f,
                    y = e.y + e.height * 0.35f,
                    vx = dir * 5.5f,
                    vy = 0f,
                    life = 3.4f
                )
                emitSound(SoundEvent.FIREBALL)
            }
        }
    }

    private fun updateShooter(e: EnemyEntity, dt: Float) {
        moveEnemyWithCollisions(e, dt)
        val target = players.filter { it.alive && !it.bubbled }
            .minByOrNull { abs(it.centerX - (e.x + e.width / 2f)) }
        if (target != null) {
            e.facingRight = target.centerX > e.x + e.width / 2f
            val dist = abs(target.centerX - (e.x + e.width / 2f))
            e.actionTimer -= dt
            if (e.actionTimer <= 0f && dist < 14f) {
                e.actionTimer = 2.6f
                val dir = if (e.facingRight) 1f else -1f
                fireballs += FireballEntity(
                    id = nextEntityId++,
                    fromBoss = true,
                    x = if (dir > 0f) e.x + e.width else e.x - 0.45f,
                    y = e.y + e.height * 0.35f,
                    vx = dir * 6.0f,
                    vy = 0f,
                    life = 3.2f
                )
                emitSound(SoundEvent.FIREBALL)
            }
        }
    }

    private fun updateBoss(boss: EnemyEntity, dt: Float) {
        boss.facingRight = players.firstOrNull { it.alive }?.let { it.centerX > boss.x + boss.width / 2f } ?: false
        moveEnemyWithCollisions(boss, dt)
        boss.actionTimer -= dt
        if (boss.actionTimer <= 0f) {
            val enraged = boss.kind == EnemyKind.SHADOW_BOSS && boss.hp <= 2
            val hpHalf = boss.kind == EnemyKind.VOLCANO_KING && boss.hp <= boss.kind.maxHp / 2
            boss.actionTimer = when (boss.kind) {
                EnemyKind.FROST_BOSS -> 1.85f
                EnemyKind.SHADOW_BOSS -> if (enraged) 1.35f else 1.75f
                EnemyKind.FOREST_GOLEM -> 2.3f
                EnemyKind.VOLCANO_KING -> if (hpHalf) 1.5f else 2.0f
                else -> 2.1f
            }
            if (onSolidGround(boss)) {
                boss.vy = when (boss.kind) {
                    EnemyKind.FROST_BOSS -> -11.2f
                    EnemyKind.SHADOW_BOSS -> -12.0f
                    EnemyKind.FOREST_GOLEM -> -9.0f
                    EnemyKind.VOLCANO_KING -> -11.5f
                    else -> -10.0f
                }
            }
            val dir = if (boss.facingRight) 1f else -1f
            val spawnX = if (dir > 0f) boss.x + boss.width else boss.x - 0.5f
            val speed = when (boss.kind) {
                EnemyKind.FROST_BOSS -> 7.4f
                EnemyKind.SHADOW_BOSS -> if (enraged) 8.4f else 7.6f
                EnemyKind.FOREST_GOLEM -> 5.6f
                EnemyKind.VOLCANO_KING -> if (hpHalf) 8.2f else 6.6f
                else -> 6.8f
            }
            fireballs += FireballEntity(
                id = nextEntityId++,
                fromBoss = true,
                x = spawnX,
                y = boss.y + boss.height * 0.48f,
                vx = dir * speed,
                vy = 0f,
                life = 4.0f
            )
            if (boss.kind == EnemyKind.FROST_BOSS) {
                fireballs += FireballEntity(
                    id = nextEntityId++,
                    fromBoss = true,
                    x = spawnX,
                    y = boss.y + boss.height * 0.15f,
                    vx = dir * (speed * 0.92f),
                    vy = 0f,
                    life = 3.8f
                )
            } else if (boss.kind == EnemyKind.SHADOW_BOSS) {
                fireballs += FireballEntity(
                    id = nextEntityId++,
                    fromBoss = true,
                    x = spawnX,
                    y = boss.y + boss.height * 0.25f,
                    vx = dir * (speed * 0.85f),
                    vy = -4.2f,
                    life = 4.0f
                )
            } else if (boss.kind == EnemyKind.FOREST_GOLEM) {
                // The Golem throws two rocks: one flat, one with an arc.
                fireballs += FireballEntity(
                    id = nextEntityId++,
                    fromBoss = true,
                    x = spawnX,
                    y = boss.y + boss.height * 0.15f,
                    vx = dir * (speed * 0.8f),
                    vy = -3.5f,
                    life = 4.2f
                )
            } else if (boss.kind == EnemyKind.VOLCANO_KING) {
                // Volcano King: in the second phase, spits fiery projectiles in three directions.
                fireballs += FireballEntity(
                    id = nextEntityId++,
                    fromBoss = true,
                    x = spawnX,
                    y = boss.y + boss.height * 0.2f,
                    vx = dir * (speed * 0.9f),
                    vy = -2.0f,
                    life = 4.0f
                )
                if (hpHalf) {
                    fireballs += FireballEntity(
                        id = nextEntityId++,
                        fromBoss = true,
                        x = spawnX,
                        y = boss.y + boss.height * 0.1f,
                        vx = dir * (speed * 0.7f),
                        vy = -5.5f,
                        life = 4.0f
                    )
                }
            }
            emitSound(SoundEvent.FIREBALL)
        }
    }

    private fun hitBoss(boss: EnemyEntity) {
        boss.hp -= 1
        emitSound(SoundEvent.BOSS_HIT)
        spawnParticles(boss.x + boss.width / 2f, boss.y + boss.height / 2f, 0xFFF97316, 12)
        if (boss.hp <= 0) {
            boss.alive = false
            bossDefeated = true
            val bossBonus = when (boss.kind) {
                EnemyKind.VOLCANO_KING -> 5000
                EnemyKind.FOREST_GOLEM -> 4000
                else -> 2000
            }
            score += bossBonus
            spawnPopup(boss.x + boss.width / 2f, boss.y, "+$bossBonus!", 0xFFFDE047)
            emitSound(SoundEvent.LEVEL_CLEAR)
            players.filter { it.alive }.forEach { it.reachedGoal = true }
        }
    }

    private fun moveEnemyWithCollisions(e: EnemyEntity, dt: Float) {
        e.x += e.vx * dt
        val topRow = floor(e.y + 0.08f).toInt()
        val botRow = floor(e.y + e.height - 0.08f).toInt()
        if (e.vx > 0f) {
            val col = floor(e.x + e.width).toInt()
            if ((topRow..botRow).any { tileAt(it, col).solid }) {
                e.x = col - e.width
                e.vx = -e.vx
            }
        } else if (e.vx < 0f) {
            val col = floor(e.x).toInt()
            if ((topRow..botRow).any { tileAt(it, col).solid }) {
                e.x = col + 1f
                e.vx = -e.vx
            }
        }
        e.facingRight = e.vx > 0f

        e.y += e.vy * dt
        val leftCol = floor(e.x + 0.08f).toInt()
        val rightCol = floor(e.x + e.width - 0.08f).toInt()
        if (e.vy >= 0f) {
            val bot = floor(e.y + e.height).toInt()
            if ((leftCol..rightCol).any { tileAt(bot, it).solid }) {
                e.y = bot - e.height
                e.vy = 0f
            }
        }
    }

    private fun onSolidGround(e: EnemyEntity): Boolean {
        val bot = floor(e.y + e.height + 0.08f).toInt()
        val leftCol = floor(e.x + 0.1f).toInt()
        val rightCol = floor(e.x + e.width - 0.1f).toInt()
        return (leftCol..rightCol).any { tileAt(bot, it).solid }
    }

    private fun defeatEnemy(e: EnemyEntity, bonus: Int) {
        if (e.squashTimer > 0f || !e.alive) return
        e.squashTimer = 0.25f
        e.vx = 0f
        score += bonus
        emitSound(SoundEvent.STOMP)
        spawnPopup(e.x + e.width / 2f, e.y, "+$bonus", 0xFFFDE047)
        spawnParticles(e.x + e.width / 2f, e.y + e.height / 2f, 0xFFD97706, 6)
    }

    private fun updateItems(dt: Float) {
        val it = items.iterator()
        while (it.hasNext()) {
            val item = it.next()
            if (!item.alive) {
                it.remove()
                continue
            }

            if (item.riseTimer > 0f) {
                item.riseTimer -= dt
                item.y -= dt * 2.5f
                continue
            }

            if (item.kind != ItemKind.COIN && item.kind != ItemKind.FIRE_ORB) {
                item.vy = (item.vy + GRAVITY * 0.7f * dt).coerceAtMost(MAX_FALL_SPEED)
                item.x += item.vx * dt
                val col = floor(if (item.vx > 0f) item.x + 0.75f else item.x).toInt()
                if (tileAt(floor(item.y + 0.35f).toInt(), col).solid) {
                    item.vx = -item.vx
                }
                item.y += item.vy * dt
                val bot = floor(item.y + 0.78f).toInt()
                if (item.vy >= 0f && (tileAt(bot, floor(item.x + 0.15f).toInt()).solid || tileAt(bot, floor(item.x + 0.6f).toInt()).solid)) {
                    item.y = bot - 0.78f
                    item.vy = if (item.kind == ItemKind.STAR) -10.5f else 0f
                }
            }

            // Collect check
            for (p in players) {
                if (!p.alive || p.bubbled) continue
                if (overlaps(p.x, p.y, p.width, p.height, item.x, item.y, 0.72f, 0.72f)) {
                    collectItem(p, item)
                    item.alive = false
                    break
                }
            }
            if (item.y > level.height + 2f) item.alive = false
        }
    }

    private fun giveWeapon(p: PlayerEntity, kind: WeaponKind, label: String, color: Long) {
        p.weapon = kind
        if (p.form == PowerForm.SMALL) {
            val bottom = p.y + p.height
            p.form = PowerForm.BIG
            p.y = bottom - p.height
        }
        p.fireCooldown = 0f
        score += 500
        emitSound(SoundEvent.POWER_UP)
        spawnPopup(p.centerX, p.y, label, color)
    }

    private fun collectItem(p: PlayerEntity, item: ItemEntity) {
        when (item.kind) {
            ItemKind.COIN -> addCoin(item.x + 0.35f, item.y)
            ItemKind.MUSHROOM -> {
                if (p.form == PowerForm.SMALL) {
                    val bottom = p.y + p.height
                    p.form = PowerForm.BIG
                    p.y = bottom - p.height
                }
                score += 1000
                emitSound(SoundEvent.POWER_UP)
                spawnPopup(p.centerX, p.y, "+1000", 0xFF86EFAC)
            }
            ItemKind.FIRE_ORB -> {
                val bottom = p.y + p.height
                p.form = PowerForm.FIRE
                p.weapon = null // formularz FIRE sam daje kulę ognia
                p.y = bottom - p.height
                score += 1000
                emitSound(SoundEvent.POWER_UP)
                spawnPopup(p.centerX, p.y, "FIRE!", 0xFFFDBA74)
            }
            ItemKind.WEAPON_SPREAD -> giveWeapon(p, WeaponKind.SPREAD, "SPREAD!", 0xFFA3E635)
            ItemKind.WEAPON_LASER -> giveWeapon(p, WeaponKind.LASER, "LASER!", 0xFF67E8F9)
            ItemKind.WEAPON_RAPID -> giveWeapon(p, WeaponKind.RAPID, "RAPID!", 0xFFF472B6)
            ItemKind.WEAPON_MEGA -> giveWeapon(p, WeaponKind.MEGA, "MEGA!", 0xFFFB7185)
            ItemKind.SUPER_JUMP -> {
                p.superJumpTimer = SUPER_JUMP_DURATION
                score += 500
                emitSound(SoundEvent.POWER_UP)
                spawnPopup(p.centerX, p.y, "SUPER JUMP!", 0xFFA3E635)
            }
            ItemKind.STAR -> {
                p.starTimer = 9.0f
                score += 1000
                emitSound(SoundEvent.POWER_UP)
                spawnPopup(p.centerX, p.y, "STAR!", 0xFFFDE047)
            }
            ItemKind.ONE_UP -> {
                lives += 1
                emitSound(SoundEvent.ONE_UP)
                spawnPopup(p.centerX, p.y, "1UP!", 0xFF4ADE80)
            }
        }
    }

    private fun addCoin(x: Float, y: Float) {
        coins += 1
        levelCoins += 1
        score += 100
        emitSound(SoundEvent.COIN)
        spawnPopup(x, y, "+100", 0xFFFDE047)
        spawnParticles(x, y, 0xFFFACC15, 5)
        if (coins % 50 == 0) {
            lives += 1
            emitSound(SoundEvent.ONE_UP)
            spawnPopup(x, y - 0.6f, "1UP!", 0xFF4ADE80)
        }
    }

    private fun updateFireballs(dt: Float) {
        val it = fireballs.iterator()
        while (it.hasNext()) {
            val fb = it.next()
            fb.life -= dt
            if (fb.life <= 0f || !fb.alive) {
                it.remove()
                continue
            }
            fb.x += fb.vx * dt
            if (!fb.fromBoss) {
                val noGravity = fb.kind == WeaponKind.LASER
                if (!noGravity) {
                    fb.vy = (fb.vy + GRAVITY * 0.8f * dt).coerceAtMost(12f)
                    fb.y += fb.vy * dt
                    val bot = floor(fb.y + 0.35f).toInt()
                    val col = floor(fb.x + 0.18f).toInt()
                    if (tileAt(bot, col).solid && fb.vy > 0f) {
                        fb.y = bot - 0.35f
                        fb.vy = -8.5f
                    }
                }
                if (tileAt(floor(fb.y + 0.15f).toInt(), floor(fb.x + 0.18f).toInt()).solid) {
                    spawnParticles(fb.x, fb.y, 0xFFF97316, 4)
                    it.remove()
                    continue
                }
                var hit = false
                for (e in enemies) {
                    if (!e.alive || e.squashTimer > 0f) continue
                    if (overlaps(fb.x, fb.y, 0.35f, 0.35f, e.x, e.y, e.width, e.height)) {
                        if (e.kind.isBoss) {
                            // The buster-cannon hits the boss twice (double damage).
                            hitBoss(e)
                            if (fb.kind == WeaponKind.MEGA) hitBoss(e)
                        } else {
                            defeatEnemy(e, bonus = 200)
                        }
                        hit = true
                        break
                    }
                }
                if (hit) it.remove()
            } else {
                // Boss / shooter ember (horizontal or gently arcing)
                if (fb.vy != 0f) {
                    fb.vy = (fb.vy + GRAVITY * 0.25f * dt).coerceAtMost(8f)
                    fb.y += fb.vy * dt
                }
                for (p in players) {
                    if (!p.alive || p.bubbled) continue
                    if (overlaps(fb.x, fb.y, 0.5f, 0.5f, p.x, p.y, p.width, p.height)) {
                        if (p.starTimer <= 0f) damagePlayer(p)
                        fb.alive = false
                        if (pendingLevelReload) return
                        break
                    }
                }
                if (!fb.alive || fb.x < 0f || fb.x > level.width) it.remove()
            }
        }
    }

    private fun updateParticlesAndPopups(dt: Float) {
        val pit = particles.iterator()
        while (pit.hasNext()) {
            val pt = pit.next()
            pt.life -= dt
            pt.vy += GRAVITY * 0.5f * dt
            pt.x += pt.vx * dt
            pt.y += pt.vy * dt
            if (pt.life <= 0f) pit.remove()
        }
        val popIt = popups.iterator()
        while (popIt.hasNext()) {
            val pop = popIt.next()
            pop.life -= dt
            pop.y -= dt * 1.4f
            if (pop.life <= 0f) popIt.remove()
        }
    }

    private fun damagePlayer(p: PlayerEntity) {
        if (p.hurtTimer > 0f || p.starTimer > 0f || p.bubbled || !p.alive) return
        if (p.form != PowerForm.SMALL || p.weapon != null || p.superJumpTimer > 0f) {
            val bottom = p.y + p.height
            p.form = PowerForm.SMALL
            p.weapon = null
            p.superJumpTimer = 0f
            p.y = bottom - p.height
            p.hurtTimer = 2.0f
            emitSound(SoundEvent.HURT)
            spawnParticles(p.centerX, p.centerY, 0xFFEF4444, 8)
        } else {
            losePlayerLife(p, fallOut = false)
        }
    }

    private fun losePlayerLife(p: PlayerEntity, fallOut: Boolean) {
        if (!p.alive || p.bubbled) return
        p.form = PowerForm.SMALL
        p.standingOnPlayerId = 0
        emitSound(SoundEvent.HURT)

        val hasAlivePartner = mode == GameMode.COOP_ONLINE &&
            players.any { it.id != p.id && it.alive && !it.bubbled }

        if (lives > 1 && hasAlivePartner) {
            lives -= 1
            p.bubbled = true
            p.bubbleTimer = 0f
            p.vx = 0f
            p.vy = 0f
            p.hurtTimer = 1.0f
            if (fallOut) {
                val partner = players.first { it.id != p.id && it.alive && !it.bubbled }
                p.x = partner.x - 1.5f
                p.y = (partner.y - 2f).coerceAtLeast(1.5f)
            }
            spawnPopup(p.centerX, p.y, "BUBBLE!", 0xFF67E8F9)
        } else if (lives > 1 && mode == GameMode.SOLO) {
            lives -= 1
            p.alive = false
            pendingLevelReload = true
        } else {
            lives = (lives - 1).coerceAtLeast(0)
            p.alive = false
        }
    }

    private fun checkBubbleRescue(bubbled: PlayerEntity, rescuer: PlayerEntity) {
        if (!bubbled.alive || !bubbled.bubbled || !rescuer.alive || rescuer.bubbled) return
        if (bubbled.bubbleTimer < 0.7f) return
        if (overlaps(bubbled.x, bubbled.y, bubbled.width, bubbled.height, rescuer.x, rescuer.y, rescuer.width, rescuer.height)) {
            popBubble(bubbled)
        }
    }

    private fun popBubble(p: PlayerEntity) {
        p.bubbled = false
        p.bubbleTimer = 0f
        p.vy = -6f
        p.hurtTimer = 1.8f
        emitSound(SoundEvent.RESCUE)
        spawnParticles(p.centerX, p.centerY, 0xFF67E8F9, 10)
    }

    private fun checkVictoryAndGameOver() {
        val alivePlayers = players.filter { it.alive }
        val activePlayers = alivePlayers.filter { !it.bubbled }
        if (activePlayers.isEmpty()) {
            // Avoid soft-lock when the last surviving co-op partner is trapped in a rescue bubble
            alivePlayers.forEach { it.alive = false; it.bubbled = false }
            status = GameStatus.GAME_OVER
            emitSound(SoundEvent.GAME_OVER)
            return
        }
        val anyReached = alivePlayers.any { it.reachedGoal }
        if (anyReached) {
            status = if (level.index >= Levels.ALL.size) GameStatus.VICTORY else GameStatus.LEVEL_CLEAR
        }
    }

    private fun overlaps(
        ax: Float, ay: Float, aw: Float, ah: Float,
        bx: Float, by: Float, bw: Float, bh: Float
    ): Boolean = ax < bx + bw && ax + aw > bx && ay < by + bh && ay + ah > by

    private fun emitSound(event: SoundEvent) {
        pendingSounds += event
    }

    private fun spawnParticles(x: Float, y: Float, colorArgb: Long, count: Int) {
        for (i in 0 until count) {
            val angle = (i.toFloat() / count) * 6.283f
            val speed = 2.0f + (i % 3) * 1.4f
            particles += Particle(
                x = x,
                y = y,
                vx = kotlin.math.cos(angle) * speed,
                vy = kotlin.math.sin(angle) * speed - 3.0f,
                life = 0.45f,
                maxLife = 0.45f,
                colorArgb = colorArgb
            )
        }
    }

    private fun spawnPopup(x: Float, y: Float, text: String, colorArgb: Long) {
        popups += FloatingPopup(x = x, y = y, text = text, life = 0.8f, colorArgb = colorArgb)
    }

    /**
     * Compact pipe-delimited snapshot for P2P host->guest sync (~15 Hz, zero org.json dependency).
     */
    fun encodeSnapshot(): String = buildString {
        append(level.index).append('|')
        append(status.name).append('|')
        append(score).append('|')
        append(coins).append('|')
        append(lives).append('|')
        append(f2(timeLeft)).append('|')
        append(if (inInnerWorld) 1 else 0).append('|')
        append(if (axeTriggered) 1 else 0).append('|')
        append(if (bossDefeated) 1 else 0).append('|')
        append(f4(simClock)).append('~')

        // Players
        append(players.joinToString(";") { p ->
            listOf(
                p.id, p.character.name, f3(p.x), f3(p.y), f2(p.vx), f2(p.vy),
                if (p.facingRight) 1 else 0, p.form.name,
                if (p.bubbled) 1 else 0, if (p.alive) 1 else 0,
                f2(p.hurtTimer), f2(p.starTimer), if (p.reachedGoal) 1 else 0,
                // additions after v1.9.2: weapon and pipe-pull state
                p.weapon?.name ?: "-", f2(p.pipeTimer),
                // buster-items: super jump and ice slide
                f2(p.superJumpTimer), f2(p.slideTimer),
                // grounded flag for accurate walk/shadow animations on guest
                if (p.onGround) 1 else 0
            ).joinToString(",")
        }).append('~')

        // Changed non-static tiles (only bumped/broken blocks & axe/bridge diffs to keep payload tiny)
        val diffs = mutableListOf<String>()
        for (r in 0 until level.height) {
            for (c in 0 until level.width) {
                val orig = Levels.charToTile(level.rows[r][c])
                val cur = tiles[r][c]
                if (cur != orig) diffs += "$r,$c,${cur.ordinal}"
            }
        }
        append(diffs.joinToString(";")).append('~')

        // Enemies
        append(enemies.joinToString(";") { e ->
            listOf(
                e.id, e.kind.ordinal, f3(e.x), f3(e.y), f2(e.vx),
                e.hp, if (e.inShell) 1 else 0, if (e.squashTimer > 0f) 1 else 0,
                if (e.facingRight) 1 else 0
            ).joinToString(",")
        }).append('~')

        // Items
        append(items.joinToString(";") { it ->
            "${it.id},${it.kind.ordinal},${f3(it.x)},${f3(it.y)}"
        }).append('~')

        // Fireballs
        append(fireballs.joinToString(";") { fb ->
            "${fb.id},${if (fb.fromBoss) 1 else 0},${f3(fb.x)},${f3(fb.y)},${fb.kind.name}"
        }).append('~')

        // Platforms
        append(platforms.joinToString(";") { pl ->
            "${pl.id},${f3(pl.x)},${f3(pl.y)}"
        })
    }

    fun applySnapshot(raw: String, smooth: Boolean = false) {
        // The guest renders at 60-120 fps while snapshots arrive at ~30 Hz.
        // We buffer timestamped snapshots and linearly interpolate between them so motion
        // maintains constant velocity without 30 Hz sawtooth jitter/vibration.
        val oldPlayers = if (smooth) players.associate { it.id to floatArrayOf(it.x, it.y) } else emptyMap()
        val oldAnimTimes = players.associate { it.id to it.animTime }
        val oldEnemies = if (smooth) enemies.associate { it.id to floatArrayOf(it.x, it.y) } else emptyMap()
        val oldFireballs = if (smooth) fireballs.associate { it.id to floatArrayOf(it.x, it.y) } else emptyMap()
        val oldItems = if (smooth) items.associate { it.id to floatArrayOf(it.x, it.y) } else emptyMap()
        val oldPlatforms = if (smooth) platforms.associate { it.id to floatArrayOf(it.x, it.y) } else emptyMap()

        val sections = raw.split('~')
        if (sections.size < 7) return
        val hdr = sections[0].split('|')
        if (hdr.size < 8) return

        val snapLevel = hdr[0].toIntOrNull() ?: return
        // Header: [0]=level [1]=status [2]=score [3]=coins [4]=lives [5]=time [6]=inner [7]=axe [8]=boss [9]=simClock
        // (old format without [6] shifts indices — we detect it by length)
        val hasInnerFlag = hdr.size >= 9
        val wantInner = hasInnerFlag && hdr[6] == "1"
        val axeIdx = if (hasInnerFlag) 7 else 6
        val bossIdx = axeIdx + 1
        val snapSimTime = if (hdr.size >= 10) hdr[9].toFloatOrNull() else null

        var levelChanged = false
        if (snapLevel != level.index) {
            inInnerWorld = false
            loadLevel(snapLevel, keepPowerForms = true)
            levelChanged = true
        }
        val innerDef = buildInnerDef(Levels.byIndex(if (snapLevel > 0) snapLevel else level.index))
        if (wantInner != inInnerWorld && innerDef != null) {
            if (wantInner) {
                surfaceLevelIndex = snapLevel
                inInnerWorld = true
                loadDef(innerDef, keepPowerForms = true, grantRespawnGrace = false)
            } else {
                inInnerWorld = false
                loadDef(Levels.byIndex(surfaceLevelIndex.takeIf { it > 0 } ?: snapLevel), keepPowerForms = true, grantRespawnGrace = false)
            }
            levelChanged = true
        }
        status = runCatching { GameStatus.valueOf(hdr[1]) }.getOrDefault(GameStatus.PLAYING)
        score = hdr[2].toIntOrNull() ?: score
        coins = hdr[3].toIntOrNull() ?: coins
        lives = hdr[4].toIntOrNull() ?: lives
        timeLeft = hdr[5].toFloatOrNull() ?: timeLeft
        axeTriggered = hdr.getOrNull(axeIdx) == "1"
        bossDefeated = hdr.getOrNull(bossIdx) == "1"

        // Players
        val pTokens = sections[1].split(';').filter { it.isNotBlank() }
        if (pTokens.isNotEmpty()) {
            val nextPlayers = mutableListOf<PlayerEntity>()
            for (tok in pTokens) {
                val f = tok.split(',')
                if (f.size < 13) continue
                val id = f[0].toIntOrNull() ?: continue
                val ch = runCatching { HeroCharacter.valueOf(f[1]) }.getOrDefault(HeroCharacter.MILO)
                val vy = f[5].toFloatOrNull() ?: 0f
                val onGround = f.getOrNull(17)?.let { it == "1" } ?: (abs(vy) < 0.05f)
                nextPlayers += PlayerEntity(
                    id = id,
                    character = ch,
                    x = f[2].toFloatOrNull() ?: 0f,
                    y = f[3].toFloatOrNull() ?: 0f,
                    vx = f[4].toFloatOrNull() ?: 0f,
                    vy = vy,
                    facingRight = f[6] == "1",
                    form = runCatching { PowerForm.valueOf(f[7]) }.getOrDefault(PowerForm.SMALL),
                    onGround = onGround,
                    bubbled = f[8] == "1",
                    alive = f[9] == "1",
                    hurtTimer = f[10].toFloatOrNull() ?: 0f,
                    starTimer = f[11].toFloatOrNull() ?: 0f,
                    animTime = oldAnimTimes[id] ?: 0f,
                    reachedGoal = f[12] == "1",
                    weapon = f.getOrNull(13)?.takeIf { it != "-" && it != "null" }
                        ?.let { runCatching { WeaponKind.valueOf(it) }.getOrNull() },
                    pipeTimer = f.getOrNull(14)?.toFloatOrNull() ?: 0f,
                    superJumpTimer = f.getOrNull(15)?.toFloatOrNull() ?: 0f,
                    slideTimer = f.getOrNull(16)?.toFloatOrNull() ?: 0f
                )
            }
            if (nextPlayers.isNotEmpty()) players = nextPlayers
        }

        // Tile diffs
        for (r in 0 until level.height) {
            for (c in 0 until level.width) {
                tiles[r][c] = Levels.charToTile(level.rows[r][c])
            }
        }
        val tileTypes = TileType.entries
        sections[2].split(';').filter { it.isNotBlank() }.forEach { tok ->
            val f = tok.split(',')
            if (f.size == 3) {
                val r = f[0].toIntOrNull() ?: return@forEach
                val c = f[1].toIntOrNull() ?: return@forEach
                val ord = f[2].toIntOrNull() ?: return@forEach
                if (r in 0 until level.height && c in 0 until level.width && ord in tileTypes.indices) {
                    tiles[r][c] = tileTypes[ord]
                }
            }
        }

        // Enemies
        val enemyKinds = EnemyKind.entries
        enemies.clear()
        sections[3].split(';').filter { it.isNotBlank() }.forEach { tok ->
            val f = tok.split(',')
            if (f.size >= 9) {
                val kind = enemyKinds.getOrNull(f[1].toIntOrNull() ?: 0) ?: return@forEach
                val inShell = f[6] == "1"
                enemies += EnemyEntity(
                    id = f[0].toIntOrNull() ?: 0,
                    kind = kind,
                    x = f[2].toFloatOrNull() ?: 0f,
                    y = f[3].toFloatOrNull() ?: 0f,
                    vx = f[4].toFloatOrNull() ?: 0f,
                    hp = f[5].toIntOrNull() ?: 1,
                    inShell = inShell,
                    width = kind.defaultWidth,
                    height = if (inShell) 0.62f else kind.defaultHeight,
                    squashTimer = if (f[7] == "1") 0.15f else 0f,
                    facingRight = f[8] == "1"
                )
            }
        }

        // Items
        val itemKinds = ItemKind.entries
        items.clear()
        sections[4].split(';').filter { it.isNotBlank() }.forEach { tok ->
            val f = tok.split(',')
            if (f.size >= 4) {
                val kind = itemKinds.getOrNull(f[1].toIntOrNull() ?: 0) ?: return@forEach
                items += ItemEntity(
                    id = f[0].toIntOrNull() ?: 0,
                    kind = kind,
                    x = f[2].toFloatOrNull() ?: 0f,
                    y = f[3].toFloatOrNull() ?: 0f
                )
            }
        }

        // Fireballs
        fireballs.clear()
        sections[5].split(';').filter { it.isNotBlank() }.forEach { tok ->
            val f = tok.split(',')
            if (f.size >= 4) {
                fireballs += FireballEntity(
                    id = f[0].toIntOrNull() ?: 0,
                    fromBoss = f[1] == "1",
                    x = f[2].toFloatOrNull() ?: 0f,
                    y = f[3].toFloatOrNull() ?: 0f,
                    vx = 0f,
                    kind = f.getOrNull(4)?.let { runCatching { WeaponKind.valueOf(it) }.getOrNull() }
                        ?: WeaponKind.FIRE
                )
            }
        }

        // Platforms
        sections[6].split(';').filter { it.isNotBlank() }.forEachIndexed { idx, tok ->
            val f = tok.split(',')
            if (f.size >= 3 && idx < platforms.size) {
                platforms[idx].x = f[1].toFloatOrNull() ?: platforms[idx].x
                platforms[idx].y = f[2].toFloatOrNull() ?: platforms[idx].y
            }
        }

        if (!smooth || levelChanged) {
            clearRemoteInterpolation()
            return
        }

        val framePlayers = HashMap<Int, FloatArray>(players.size)
        for (p in players) framePlayers[p.id] = floatArrayOf(p.x, p.y)
        val frameEnemies = HashMap<Int, FloatArray>(enemies.size)
        for (e in enemies) frameEnemies[e.id] = floatArrayOf(e.x, e.y)
        val frameFireballs = HashMap<Int, FloatArray>(fireballs.size)
        for (f in fireballs) frameFireballs[f.id] = floatArrayOf(f.x, f.y)
        val frameItems = HashMap<Int, FloatArray>(items.size)
        for (it in items) frameItems[it.id] = floatArrayOf(it.x, it.y)
        val framePlatforms = HashMap<Int, FloatArray>(platforms.size)
        for (pl in platforms) framePlatforms[pl.id] = floatArrayOf(pl.x, pl.y)

        if (snapSimTime != null) {
            if (snapBuffer.isNotEmpty() && snapSimTime < snapBuffer.last().simTime - 0.5f) {
                clearRemoteInterpolation()
            }
            if (snapBuffer.isEmpty()) {
                snapBuffer.addLast(
                    SnapFrame(snapSimTime, framePlayers, frameEnemies, frameFireballs, frameItems, framePlatforms)
                )
                interpTime = snapSimTime
                interpInitialized = false
            } else if (snapSimTime > snapBuffer.last().simTime + 0.0001f) {
                if (!interpInitialized) {
                    // Transition seamlessly from single-snapshot ease to buffered linear interpolation:
                    // anchor the first keyframe at the current rendered positions so there is zero jump.
                    val anchorTime = snapBuffer.last().simTime
                    val anchorPlayers = HashMap<Int, FloatArray>(players.size)
                    for (p in players) {
                        val prev = oldPlayers[p.id]
                        anchorPlayers[p.id] = if (prev != null && abs(p.x - prev[0]) + abs(p.y - prev[1]) <= SNAP_HARD_DISTANCE) {
                            floatArrayOf(prev[0], prev[1])
                        } else {
                            floatArrayOf(p.x, p.y)
                        }
                    }
                    val anchorEnemies = HashMap<Int, FloatArray>(enemies.size)
                    for (e in enemies) {
                        val prev = oldEnemies[e.id]
                        anchorEnemies[e.id] = if (prev != null && abs(e.x - prev[0]) + abs(e.y - prev[1]) <= SNAP_HARD_DISTANCE) {
                            floatArrayOf(prev[0], prev[1])
                        } else {
                            floatArrayOf(e.x, e.y)
                        }
                    }
                    val anchorFireballs = HashMap<Int, FloatArray>(fireballs.size)
                    for (f in fireballs) {
                        val prev = oldFireballs[f.id]
                        anchorFireballs[f.id] = if (prev != null && abs(f.x - prev[0]) + abs(f.y - prev[1]) <= SNAP_HARD_DISTANCE) {
                            floatArrayOf(prev[0], prev[1])
                        } else {
                            floatArrayOf(f.x, f.y)
                        }
                    }
                    val anchorItems = HashMap<Int, FloatArray>(items.size)
                    for (it in items) {
                        val prev = oldItems[it.id]
                        anchorItems[it.id] = if (prev != null && abs(it.x - prev[0]) + abs(it.y - prev[1]) <= SNAP_HARD_DISTANCE) {
                            floatArrayOf(prev[0], prev[1])
                        } else {
                            floatArrayOf(it.x, it.y)
                        }
                    }
                    val anchorPlatforms = HashMap<Int, FloatArray>(platforms.size)
                    for (pl in platforms) {
                        val prev = oldPlatforms[pl.id]
                        anchorPlatforms[pl.id] = if (prev != null && abs(pl.x - prev[0]) + abs(pl.y - prev[1]) <= SNAP_HARD_DISTANCE) {
                            floatArrayOf(prev[0], prev[1])
                        } else {
                            floatArrayOf(pl.x, pl.y)
                        }
                    }
                    snapBuffer.clear()
                    snapBuffer.addLast(
                        SnapFrame(anchorTime, anchorPlayers, anchorEnemies, anchorFireballs, anchorItems, anchorPlatforms)
                    )
                    interpTime = anchorTime
                    interpInitialized = true
                }
                snapBuffer.addLast(
                    SnapFrame(snapSimTime, framePlayers, frameEnemies, frameFireballs, frameItems, framePlatforms)
                )
                while (snapBuffer.size > 16) snapBuffer.removeFirst()
            }
        }

        // Keep rendered positions at their previous values (unless teleport/respawn) so receiving
        // a snapshot never causes a sudden mid-frame jump; advanceRemoteInterpolation moves them smoothly.
        playerSnapTargets.clear()
        for (p in players) {
            val prev = oldPlayers[p.id] ?: continue
            val tx = p.x
            val ty = p.y
            if (abs(tx - prev[0]) + abs(ty - prev[1]) > SNAP_HARD_DISTANCE) continue
            p.x = prev[0]
            p.y = prev[1]
            playerSnapTargets[p.id] = floatArrayOf(tx, ty)
        }
        enemySnapTargets.clear()
        for (e in enemies) {
            val prev = oldEnemies[e.id] ?: continue
            val tx = e.x
            val ty = e.y
            if (abs(tx - prev[0]) + abs(ty - prev[1]) > SNAP_HARD_DISTANCE) continue
            e.x = prev[0]
            e.y = prev[1]
            enemySnapTargets[e.id] = floatArrayOf(tx, ty)
        }
        fireballSnapTargets.clear()
        for (f in fireballs) {
            val prev = oldFireballs[f.id] ?: continue
            val tx = f.x
            val ty = f.y
            if (abs(tx - prev[0]) + abs(ty - prev[1]) > SNAP_HARD_DISTANCE) continue
            f.x = prev[0]
            f.y = prev[1]
            fireballSnapTargets[f.id] = floatArrayOf(tx, ty)
        }
        itemSnapTargets.clear()
        for (it in items) {
            val prev = oldItems[it.id] ?: continue
            val tx = it.x
            val ty = it.y
            if (abs(tx - prev[0]) + abs(ty - prev[1]) > SNAP_HARD_DISTANCE) continue
            it.x = prev[0]
            it.y = prev[1]
            itemSnapTargets[it.id] = floatArrayOf(tx, ty)
        }
        platformSnapTargets.clear()
        for (pl in platforms) {
            val prev = oldPlatforms[pl.id] ?: continue
            val tx = pl.x
            val ty = pl.y
            if (abs(tx - prev[0]) + abs(ty - prev[1]) > SNAP_HARD_DISTANCE) continue
            pl.x = prev[0]
            pl.y = prev[1]
            platformSnapTargets[pl.id] = floatArrayOf(tx, ty)
        }
    }

    private fun clearRemoteInterpolation() {
        playerSnapTargets.clear()
        enemySnapTargets.clear()
        fireballSnapTargets.clear()
        itemSnapTargets.clear()
        platformSnapTargets.clear()
        snapBuffer.clear()
        interpTime = 0f
        interpInitialized = false
    }

    /**
     * Called every frame on the guest: smoothly interpolates objects between buffered snapshots
     * (constant-velocity motion without 30 Hz staircase vibration) and animates local effects.
     */
    fun advanceRemoteInterpolation(dt: Float) {
        if (dt <= 0f) return
        val step = dt.coerceAtMost(0.05f)
        if (interpInitialized && snapBuffer.size >= 2) {
            val latestTime = snapBuffer.last().simTime
            val targetTime = latestTime - SNAP_INTERP_DELAY
            val drift = targetTime - interpTime
            if (abs(drift) > SNAP_RESYNC_THRESHOLD) {
                interpTime = targetTime
            } else {
                // Deadband absorbs normal 30 Hz snapshot arrival cadence so rate stays at exact 1.0x
                val excess = when {
                    drift > SNAP_DRIFT_DEADBAND -> drift - SNAP_DRIFT_DEADBAND
                    drift < -SNAP_DRIFT_DEADBAND -> drift + SNAP_DRIFT_DEADBAND
                    else -> 0f
                }
                val rate = (1f + excess * 1.5f).coerceIn(0.85f, 1.15f)
                interpTime = (interpTime + step * rate).coerceAtMost(latestTime)
            }
            while (snapBuffer.size > 2 && snapBuffer[1].simTime <= interpTime) {
                snapBuffer.removeFirst()
            }
            val s0 = snapBuffer[0]
            val s1 = snapBuffer[1]
            val span = s1.simTime - s0.simTime
            val alpha = if (span > 0.0001f) ((interpTime - s0.simTime) / span).coerceIn(0f, 1f) else 1f
            for (p in players) {
                val p1 = s1.players[p.id] ?: continue
                val p0 = s0.players[p.id]
                if (p0 == null || abs(p1[0] - p0[0]) + abs(p1[1] - p0[1]) > SNAP_HARD_DISTANCE) {
                    p.x = p1[0]
                    p.y = p1[1]
                } else {
                    p.x = p0[0] + (p1[0] - p0[0]) * alpha
                    p.y = p0[1] + (p1[1] - p0[1]) * alpha
                }
            }
            for (e in enemies) {
                val e1 = s1.enemies[e.id] ?: continue
                val e0 = s0.enemies[e.id]
                if (e0 == null || abs(e1[0] - e0[0]) + abs(e1[1] - e0[1]) > SNAP_HARD_DISTANCE) {
                    e.x = e1[0]
                    e.y = e1[1]
                } else {
                    e.x = e0[0] + (e1[0] - e0[0]) * alpha
                    e.y = e0[1] + (e1[1] - e0[1]) * alpha
                }
            }
            for (f in fireballs) {
                val f1 = s1.fireballs[f.id] ?: continue
                val f0 = s0.fireballs[f.id]
                if (f0 == null || abs(f1[0] - f0[0]) + abs(f1[1] - f0[1]) > SNAP_HARD_DISTANCE) {
                    f.x = f1[0]
                    f.y = f1[1]
                } else {
                    f.x = f0[0] + (f1[0] - f0[0]) * alpha
                    f.y = f0[1] + (f1[1] - f0[1]) * alpha
                }
            }
            for (it in items) {
                val i1 = s1.items[it.id] ?: continue
                val i0 = s0.items[it.id]
                if (i0 == null || abs(i1[0] - i0[0]) + abs(i1[1] - i0[1]) > SNAP_HARD_DISTANCE) {
                    it.x = i1[0]
                    it.y = i1[1]
                } else {
                    it.x = i0[0] + (i1[0] - i0[0]) * alpha
                    it.y = i0[1] + (i1[1] - i0[1]) * alpha
                }
            }
            for (pl in platforms) {
                val pl1 = s1.platforms[pl.id] ?: continue
                val pl0 = s0.platforms[pl.id]
                if (pl0 == null || abs(pl1[0] - pl0[0]) + abs(pl1[1] - pl0[1]) > SNAP_HARD_DISTANCE) {
                    pl.x = pl1[0]
                    pl.y = pl1[1]
                } else {
                    pl.x = pl0[0] + (pl1[0] - pl0[0]) * alpha
                    pl.y = pl0[1] + (pl1[1] - pl0[1]) * alpha
                }
            }
        } else {
            val k = (1f - kotlin.math.exp(-step / SNAP_SMOOTH_TAU)).coerceIn(0f, 1f)
            for (p in players) {
                val t = playerSnapTargets[p.id] ?: continue
                p.x += (t[0] - p.x) * k
                p.y += (t[1] - p.y) * k
            }
            for (e in enemies) {
                val t = enemySnapTargets[e.id] ?: continue
                e.x += (t[0] - e.x) * k
                e.y += (t[1] - e.y) * k
            }
            for (f in fireballs) {
                val t = fireballSnapTargets[f.id] ?: continue
                f.x += (t[0] - f.x) * k
                f.y += (t[1] - f.y) * k
            }
            for (it in items) {
                val t = itemSnapTargets[it.id] ?: continue
                it.x += (t[0] - it.x) * k
                it.y += (t[1] - it.y) * k
            }
            for (pl in platforms) {
                val t = platformSnapTargets[pl.id] ?: continue
                pl.x += (t[0] - pl.x) * k
                pl.y += (t[1] - pl.y) * k
            }
        }
        for (p in players) {
            p.animTime += step
        }
        updateParticlesAndPopups(step)
    }

    private fun f2(value: Float): String = (kotlin.math.round(value * 100f) / 100f).toString()

    private fun f3(value: Float): String = (kotlin.math.round(value * 1000f) / 1000f).toString()

    private fun f4(value: Float): String = (kotlin.math.round(value * 10000.0) / 10000.0).toFloat().toString()

    companion object {
        const val FIXED_DT = 1f / 60f

        /** Above this many tiles of difference we treat it as a teleport/respawn — a jump without smoothing. */
        const val SNAP_HARD_DISTANCE = 5f

        /** Time constant for single-snapshot easing fallback (seconds). */
        const val SNAP_SMOOTH_TAU = 0.045f

        /** Target interpolation buffer delay behind latest host snapshot (seconds) to absorb network jitter. */
        const val SNAP_INTERP_DELAY = 0.055f

        /** Deadband around [SNAP_INTERP_DELAY] (seconds) so normal 30 Hz snapshot cadence does not modulate playback rate. */
        const val SNAP_DRIFT_DEADBAND = 0.025f

        /** Above this drift (seconds), hard-sync interpolation clock (e.g. after a long stall). */
        const val SNAP_RESYNC_THRESHOLD = 0.25f
        const val WALK_SPEED = 6.2f
        const val RUN_SPEED = 8.8f
        const val GROUND_ACCEL = 36f
        const val AIR_ACCEL = 22f
        const val GROUND_FRICTION = 32f
        const val AIR_FRICTION = 8f
        /** Ice friction — a fraction of normal; the player slides long. */
        const val ICE_FRICTION = 2.2f
        /** Strengthened friction during sliding after leaving ice (gradually returns to normal). */
        const val SLIDE_FRICTION = 8f
        /** Max ice-slide speed — slightly higher than running. */
        const val ICE_SLIDE_SPEED = 10.5f
        const val GRAVITY = 38.0f
        const val JUMP_VY = -16.8f
        const val COOP_BOOST_JUMP_VY = -19.0f
        const val SPRING_VY = -22.5f
        const val MAX_FALL_SPEED = 22f
        const val COYOTE_TIME = 0.11f
        const val JUMP_BUFFER_TIME = 0.12f
        const val ENEMY_SPEED = 2.1f
        const val SHELL_SPEED = 11.0f

        /** How long after pressing "down" the player ignores one-way platform collision. */
        const val DROP_THROUGH_TIME = 0.22f

        /** Time to pull the player into a pipe (sinking + teleport to the exit). */
        const val PIPE_TRAVEL_TIME = 0.45f

        /** Amount of time drained for traveling through an empty (negative) pipe. */
        const val NEGATIVE_PIPE_TIME_PENALTY_SEC = 8f

        /** Number of coins collected while traveling through a full (positive) pipe. */
        const val POSITIVE_PIPE_COINS = 5

        /** Score amount for traveling through a full (positive) pipe. */
        const val POSITIVE_PIPE_SCORE = 500

        /** Czas trwania buster-itema „super-skok". */
        const val SUPER_JUMP_DURATION = 9.0f

        /** Multiplier of jump force for the super jump. */
        const val SUPER_JUMP_VY = -22.5f

        /** Projectile speed of the buster-cannon (MEGA) and its recoil. */
        const val MEGA_FIRE_VX = 16.0f

        /** Minimum fall speed at which landing raises dust. */
        const val LANDING_DUST_MIN_SPEED = 7f

        /** Invulnerability window after respawn — the player blinks and loses no lives to enemies/spikes. */
        const val SPAWN_INVULN_SEC = 2.0f
    }
}
