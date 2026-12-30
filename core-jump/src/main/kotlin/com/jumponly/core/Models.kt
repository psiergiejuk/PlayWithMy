package com.jumponly.core

enum class Language { PL, EN }

enum class AppTheme { SYSTEM, LIGHT, DARK, SEPIA, AMOLED }

enum class HeroCharacter {
    /** P1 — red cap explorer. */
    MILO,
    /** P2 — green cap explorer. */
    LUMI
}

enum class GameMode { SOLO, COOP_ONLINE }

enum class GameStatus {
    PLAYING,
    PAUSED,
    LEVEL_CLEAR,
    VICTORY,
    GAME_OVER
}

enum class LevelTheme {
    MEADOW,
    CAVE,
    SKY,
    VALLEY,
    DEPTHS,
    CASTLE,
    FOREST,
    ICE,
    DESERT,
    VOLCANO
}

enum class PowerForm { SMALL, BIG, FIRE }

/** Bronie „jak w Contra". `FIRE` to klasyczny kwiat ognia; reszta to pickupy z planszy. */
enum class WeaponKind {
    /** Fireball: a light arc, bounces off the floor. */
    FIRE,
    /** Spread: three projectiles in a fan. */
    SPREAD,
    /** Laser: bardzo szybki, bez grawitacji. */
    LASER,
    /** Rapid: fast, cheap projectiles, short cooldown. */
    RAPID,
    /** Buster-cannon: a single, powerful projectile with strong recoil. */
    MEGA
}

enum class TileType(
    val solid: Boolean = false,
    val oneWay: Boolean = false,
    val hazard: Boolean = false,
    /** Icy ground: solid, but slippery — the player slides long after leaving it. */
    val icy: Boolean = false
) {
    EMPTY,
    GROUND(solid = true),
    /** Ice ground: solid, but slippery — the player slides long after leaving it. */
    ICE(solid = true, icy = true),
    BRICK(solid = true),
    QUESTION_COIN(solid = true),
    QUESTION_POWER(solid = true),
    QUESTION_STAR(solid = true),
    QUESTION_ONEUP(solid = true),
    USED_BLOCK(solid = true),
    PIPE_TL(solid = true),
    PIPE_TR(solid = true),
    PIPE_BL(solid = true),
    PIPE_BR(solid = true),
    CLOUD_PLATFORM(oneWay = true),
    COOP_PLATFORM(oneWay = true),
    CASTLE_BLOCK(solid = true),
    BRIDGE(solid = true),
    SPRING(solid = true),
    LAVA(hazard = true),
    SPIKES(hazard = true),
    FLAGPOLE,
    FLAG_TOP,
    AXE
}

enum class EnemyKind {
    SHROOMLING,
    SHELLBACK,
    HOPPER,
    BOSS,
    SPIKY,
    FLIER,
    SHOOTER,
    FROST_BOSS,
    SHADOW_BOSS,
    /** Ice slider: moves fast and slippery on ice, cannot be stomped. */
    SLIDERR,
    /** Flying island-head: flies in a straight pattern, throws projectiles. */
    SKYRAID,
    /** Colossal Forest Golem: large, slow, attacks by stomping and throwing rocks. */
    FOREST_GOLEM,
    /** Great Volcano King: final erupting boss with two phases. */
    VOLCANO_KING;

    val isBoss: Boolean
        get() = this == BOSS || this == FROST_BOSS || this == SHADOW_BOSS ||
            this == FOREST_GOLEM || this == VOLCANO_KING

    val maxHp: Int
        get() = when (this) {
            BOSS -> 3
            FROST_BOSS -> 4
            SHADOW_BOSS -> 5
            FOREST_GOLEM -> 6
            VOLCANO_KING -> 8
            else -> 1
        }

    val defaultWidth: Float
        get() = when (this) {
            BOSS -> 1.55f
            FROST_BOSS -> 1.65f
            SHADOW_BOSS -> 1.80f
            FOREST_GOLEM -> 2.0f
            VOLCANO_KING -> 2.2f
            else -> 0.82f
        }

    val defaultHeight: Float
        get() = when (this) {
            BOSS -> 1.55f
            FROST_BOSS -> 1.65f
            SHADOW_BOSS -> 1.80f
            FOREST_GOLEM -> 2.0f
            VOLCANO_KING -> 2.2f
            else -> 0.82f
        }
}

enum class ItemKind {
    COIN,
    MUSHROOM,
    FIRE_ORB,
    STAR,
    ONE_UP,
    WEAPON_SPREAD,
    WEAPON_LASER,
    WEAPON_RAPID,
    /** Buster-cannon: powerful projectile with recoil (new weapon). */
    WEAPON_MEGA,
    /** Buster-item: super jump — long, higher jumps for a period. */
    SUPER_JUMP
}

enum class SoundEvent {
    JUMP,
    SPRING,
    COIN,
    BUMP,
    BREAK_BRICK,
    POWER_UP,
    FIREBALL,
    STOMP,
    HURT,
    ONE_UP,
    RESCUE,
    LEVEL_CLEAR,
    GAME_OVER,
    BOSS_HIT,
    AXE_DROP
}

data class PlayerInput(
    val left: Boolean = false,
    val right: Boolean = false,
    val jumpHeld: Boolean = false,
    val runHeld: Boolean = false,
    val firePressed: Boolean = false,
    /** Down direction (virtual joystick / D-pad). Pipe entry, drop through one-way platforms. */
    val down: Boolean = false
) {
    fun encode(): String = buildString {
        append(if (left) '1' else '0')
        append(if (right) '1' else '0')
        append(if (jumpHeld) '1' else '0')
        append(if (runHeld) '1' else '0')
        append(if (firePressed) '1' else '0')
        append(if (down) '1' else '0')
    }

    companion object {
        val IDLE = PlayerInput()

        fun decode(raw: String): PlayerInput {
            if (raw.length < 5) return IDLE
            return PlayerInput(
                left = raw[0] == '1',
                right = raw[1] == '1',
                jumpHeld = raw[2] == '1',
                runHeld = raw[3] == '1',
                firePressed = raw[4] == '1',
                // 6th char added after v1.9.2 — older P2P peers send 5 chars and simply have no Y axis.
                down = raw.length > 5 && raw[5] == '1'
            )
        }
    }
}

data class PlayerEntity(
    val id: Int,
    val character: HeroCharacter,
    var x: Float,
    var y: Float,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var facingRight: Boolean = true,
    var form: PowerForm = PowerForm.SMALL,
    var onGround: Boolean = false,
    var coyoteTimer: Float = 0f,
    var jumpBufferTimer: Float = 0f,
    var hurtTimer: Float = 0f,
    /** > 0 = the player just dropped off a one-way platform and ignores its collision. */
    var dropThroughTimer: Float = 0f,
    /** Active weapon from a pickup; `null` = none (FIRE form still gives a weapon, see [activeWeapon]). */
    var weapon: WeaponKind? = null,
    /** > 0 = being pulled into a pipe; controls locked, the player sinks "into the depths". */
    var pipeTimer: Float = 0f,
    /** Index of the used pipe in `LevelDef.pipes` (-1 = none). */
    var pipeIndex: Int = -1,
    var starTimer: Float = 0f,
    /** > 0 = active buster-item "super jump": higher, longer jumps. */
    var superJumpTimer: Float = 0f,
    /** > 0 = the player is sliding on ice (lasts briefly after leaving the ice). */
    var slideTimer: Float = 0f,
    /** Previous frame: whether the player stood on ice (for slide transition after leaving). */
    var wasOnIce: Boolean = false,
    var fireCooldown: Float = 0f,
    var bubbled: Boolean = false,
    var bubbleTimer: Float = 0f,
    var alive: Boolean = true,
    var animTime: Float = 0f,
    var reachedGoal: Boolean = false,
    var prevJumpHeld: Boolean = false,
    var prevFirePressed: Boolean = false,
    var standingOnPlayerId: Int = 0
) {
    val width: Float get() = if (form == PowerForm.SMALL) 0.72f else 0.76f
    val height: Float get() = if (form == PowerForm.SMALL) 0.90f else 1.62f
    val centerX: Float get() = x + width * 0.5f
    val centerY: Float get() = y + height * 0.5f

    /** The weapon actually used: pickup or fire flower (FIRE form). */
    val activeWeapon: WeaponKind?
        get() = weapon ?: if (form == PowerForm.FIRE) WeaponKind.FIRE else null
}

data class EnemyEntity(
    val id: Int,
    val kind: EnemyKind,
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float = 0f,
    var width: Float = kind.defaultWidth,
    var height: Float = kind.defaultHeight,
    var hp: Int = kind.maxHp,
    var inShell: Boolean = false,
    var shellMoving: Boolean = false,
    var squashTimer: Float = 0f,
    var alive: Boolean = true,
    var actionTimer: Float = 1.6f,
    var facingRight: Boolean = false,
    var animTime: Float = 0f,
    val homeX: Float = x,
    val baseY: Float = y
)

data class ItemEntity(
    val id: Int,
    val kind: ItemKind,
    var x: Float,
    var y: Float,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var riseTimer: Float = 0f,
    var alive: Boolean = true
)

data class FireballEntity(
    val id: Int,
    val fromBoss: Boolean,
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float = 0f,
    var life: Float = 3.0f,
    var alive: Boolean = true,
    /** Player projectile type (irrelevant for enemy projectiles). */
    val kind: WeaponKind = WeaponKind.FIRE
)

data class MovingPlatform(
    val id: Int,
    var x: Float,
    var y: Float,
    val width: Float,
    val height: Float = 0.45f,
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
    val speed: Float = 2.0f,
    var t: Float = 0f,
    var dir: Int = 1,
    var dx: Float = 0f,
    var dy: Float = 0f
)

data class Particle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var life: Float,
    val maxLife: Float,
    val colorArgb: Long,
    val size: Float = 0.2f
)

data class FloatingPopup(
    var x: Float,
    var y: Float,
    var text: String,
    var life: Float,
    val colorArgb: Long
)

data class BumpEffect(
    val row: Int,
    val col: Int,
    var timer: Float = 0.16f
)

data class PlatformSpec(
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
    val width: Float = 2.5f,
    val speed: Float = 2.0f
)

data class EnemySpawn(
    val kind: EnemyKind,
    val row: Int,
    val col: Int
)

enum class PipeKind {
    /**
     * "Positive" pipe (full of coins): transports the player through the pipe channel.
     * Podczas przejazdu zbiera monety i dodaje punkty; wychodzi w kierunku przodu.
     */
    POSITIVE_FULL,
    /**
     * "Negative" pipe (empty): transports the player through the pipe channel.
     * During travel it loses time (timeLeft) — a time trap; exits backward.
     */
    NEGATIVE_EMPTY,
    /** Underground pipe: exit to the surface at column [PipeSpec.exitCol]. */
    RETURN_TO_SURFACE,
    /** Wrong pipe in the underground: loops back to the underground entrance (wastes time). */
    WRONG_LOOP
}

/**
 * The world below ("inner world"): a separate, smaller board with extra coins,
 * entered via a pipe and exited via a pipe.
 */
data class InnerWorldDef(
    val rows: List<String>,
    val timeLimitSec: Int = 150,
    /** Pipes inside the underground: RETURN_TO_SURFACE and WRONG_LOOP. */
    val pipes: List<PipeSpec> = emptyList(),
    /** Column where the player appears after entering the underground. */
    val spawnCol: Int = 2
) {
    val height: Int get() = rows.size
    val width: Int get() = rows.firstOrNull()?.length ?: 0
}

/**
 * Pipe entrance. [entryCol] is the mouth column (the player stands over it and presses "down"),
 * [exitCol] is the exit column — the player appears over ground in this column.
 */
data class PipeSpec(
    val entryCol: Int,
    val exitCol: Int,
    val kind: PipeKind
)

data class LevelDef(
    val index: Int,
    val code: String,
    val namePl: String,
    val nameEn: String,
    val theme: LevelTheme,
    val rows: List<String>,
    val timeLimitSec: Int = 180,
    val platforms: List<PlatformSpec> = emptyList(),
    /** Pipes that can be entered (entry = stand over [PipeSpec.entryCol] and press "down"). */
    val pipes: List<PipeSpec> = emptyList(),
    /** The world below, reached via bonus pipes (null = no underground). */
    val innerWorld: InnerWorldDef? = null
) {
    val height: Int get() = rows.size
    val width: Int get() = rows.firstOrNull()?.length ?: 0
}

/** In-game control scheme: analog stick or four fixed directional buttons. */
enum class ControlScheme {
    /** Virtual stick (like PUBG): analog tilt, dead zone, auto-run. */
    STICK,
    /** Four fixed buttons: ◀ ▶ ▲ (jump) ▼ (drop through platform / enter pipe). */
    DPAD
}

data class GameSettings(
    val language: Language = Language.PL,
    val theme: AppTheme = AppTheme.SYSTEM,
    val soundEnabled: Boolean = true,
    val preferredHero: HeroCharacter = HeroCharacter.MILO,
    val controls: ControlScheme = ControlScheme.STICK
)

data class JumpStats(
    val levelsCleared: Int = 0,
    val unlockedLevel: Int = 1,
    val highScore: Int = 0,
    val totalCoins: Int = 0,
    val bestTimesSec: Map<Int, Int> = emptyMap()
)
