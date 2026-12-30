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
    /** Kula ognia: lekki łuk, odbija się od podłogi. */
    FIRE,
    /** Trójstrzał: trzy pociski w wachlarzu. */
    SPREAD,
    /** Laser: bardzo szybki, bez grawitacji. */
    LASER,
    /** Karabin: szybkie, tanie pociski, krótki cooldown. */
    RAPID,
    /** Buster-karabin: pojedynczy, silny pocisk o dużym uszkodzeniu i odruchu. */
    MEGA
}

enum class TileType(
    val solid: Boolean = false,
    val oneWay: Boolean = false,
    val hazard: Boolean = false,
    /** Lodowe gruncie: solid, ale poślizgliwe — gracz po jej opuszczeniu długo jezi ogonem. */
    val icy: Boolean = false
) {
    EMPTY,
    GROUND(solid = true),
    /** Lodowe grunty: solid, ale poślizgliwe — po opuszczeniu gracz długo jezi ogonem. */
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
    /** Lodowy płaz: porusza się po lodzie szybko i poślizgliwie, nie da się zhamować. */
    SLIDERR,
    /** Latająca wyspa-głowa: leci po prostym wzorcu, rzuca pociskami. */
    SKYRAID,
    /** Kolossalny Golem Lasu: duży, wolny, atakuje stompem i wyrzuca kamienie. */
    FOREST_GOLEM,
    /** Wielki Król Wulkanu: finałowy boss erupcyjny z dwiema  fazami. */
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
    /** Buster-karabin: silny pocisk z odruchem (nowa broń). */
    WEAPON_MEGA,
    /** Buster-item: super-skok — długie, wyższe skoki przez okres. */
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
    /** Kierunek w dół (wirtualny joystick / D-pad). Wejście do rury, zeskok z platformy „one-way". */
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
                // 6. znak dodano po v1.9.2 — starsi rozmówcy P2P wysyłają 5 znaków i po prostu nie mają osi Y.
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
    /** > 0 = gracz właśnie zeskoczył z platformy one-way i ignoruje jej kolizję. */
    var dropThroughTimer: Float = 0f,
    /** Aktywna broń z pickupu; `null` = brak (formularz FIRE i tak daje broń, patrz [activeWeapon]). */
    var weapon: WeaponKind? = null,
    /** > 0 = trwa wciąganie do rury; sterowanie zablokowane, gracz opada „w głąb". */
    var pipeTimer: Float = 0f,
    /** Indeks użytej rury w `LevelDef.pipes` (-1 = brak). */
    var pipeIndex: Int = -1,
    var starTimer: Float = 0f,
    /** > 0 = aktywny buster-item „super-skok": wyższe, dłuższe skoki. */
    var superJumpTimer: Float = 0f,
    /** > 0 = gracz poślizguje po lodzie (trwa przez krótki okres po opuszczeniu lódu). */
    var slideTimer: Float = 0f,
    /** Poprzednia klatka: czy gracz stał na lodzie (do przejścia poślizgu po opuszczeniu). */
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

    /** Broń faktycznie używana: pickup albo kwiat ognia (formularz FIRE). */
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
    /** Rodzaj pocisku gracza (dla pocisków wrogów bez znaczenia). */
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
     * Rura „plusowa" (pełna monet): transportuje gracza przez kanał pod rurą.
     * Podczas przejazdu zbiera monety i dodaje punkty; wychodzi w kierunku przodu.
     */
    POSITIVE_FULL,
    /**
     * Rura „minusowa" (pusta): transportuje gracza przez kanał pod rurą.
     * Podczas przejazdu traci czas (timeLeft) — pułapka czasowa; wychodzi w tył.
     */
    NEGATIVE_EMPTY,
    /** Rura w podziemiach: wyjście na powierzchnię w kolumnie [PipeSpec.exitCol]. */
    RETURN_TO_SURFACE,
    /** Zła rura w podziemiach: cofa do wejścia do podziemi (pętla, traci się czas). */
    WRONG_LOOP
}

/**
 * Świat pod spodem („inner world"): osobna, mniejsza plansza z ekstra monetami,
 * do której wchodzi się rurą i z której wraca się rurą.
 */
data class InnerWorldDef(
    val rows: List<String>,
    val timeLimitSec: Int = 150,
    /** Rury wewnątrz podziemi: RETURN_TO_SURFACE i WRONG_LOOP. */
    val pipes: List<PipeSpec> = emptyList(),
    /** Kolumna, w której gracz pojawia się po wejściu do podziemi. */
    val spawnCol: Int = 2
) {
    val height: Int get() = rows.size
    val width: Int get() = rows.firstOrNull()?.length ?: 0
}

/**
 * Wejście do rury. [entryCol] to kolumna gardzieli (gracz staje nad nią i naciska „w dół"),
 * [exitCol] to kolumna wyjścia — gracz pojawia się nad gruntem w tej kolumnie.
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
    /** Rury, do których można wejść (wejście = stanąć nad [PipeSpec.entryCol] i nacisnąć „w dół"). */
    val pipes: List<PipeSpec> = emptyList(),
    /** Świat pod spodem, do którego prowadzą rury bonusowe (null = brak podziemi). */
    val innerWorld: InnerWorldDef? = null
) {
    val height: Int get() = rows.size
    val width: Int get() = rows.firstOrNull()?.length ?: 0
}

/** Sposób sterowania w grze: analogowy drążek albo cztery stałe przyciski kierunkowe. */
enum class ControlScheme {
    /** Wirtualny drążek (jak w PUBG): analogowe wychylenie, martwa strefa, auto-bieg. */
    STICK,
    /** Cztery stałe przyciski: ◀ ▶ ▲ (skok) ▼ (zeskok z platformy / wejście w rurę). */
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
