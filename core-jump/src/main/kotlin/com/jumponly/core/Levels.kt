package com.jumponly.core

/**
 * 6 handcrafted original retro co-op levels across 2 worlds (3 stages each).
 *
 * Legend:
 *   '.' empty         '#' ground        'B' brick         '?' ?-coin block
 *   'M' ?-power-up    '*' ?-star        'U' ?-1UP         'o' floating coin
 *   '[' PIPE_TL       ']' PIPE_TR       '{' PIPE_BL       '}' PIPE_BR
 *   'C' one-way cloud 'K' castle block  '=' bridge        '~' lava
 *   '^' spikes        'S' spring pad    '|' flagpole      'F' flag top
 *   'A' boss axe      'P' P1 spawn      'Q' P2 spawn
 *   'g' Shroomling    't' Shellback     'h' Hopper        'X' Boss (Spike King)
 */
object Levels {
    const val HEIGHT = 14

    val ALL: List<LevelDef> = listOf(
        // 1-1: Słoneczna Łąka (intro level: ?-blocks, coin arcs, pipes, enemies, brick staircase, flagpole)
        level(
            index = 1,
            code = "1-1",
            namePl = "Słoneczna Łąka",
            nameEn = "Sunny Meadow",
            theme = LevelTheme.MEADOW,
            timeLimitSec = 180,
            rows = listOf(
                "............................................................................",
                "............................................................................",
                "............................................................................",
                "............................................................................",
                "................................................................F...........",
                ".......................oo.......................................|...........",
                "......................o..o..............................oo......|...........",
                "........................................................o..o....|...........",
                "............?M?....................B*BB......?..................|...........",
                "..............................................g.......#.........|...........",
                ".....................[]...[]..[].............###.....##.........|...........",
                "..P..Q....g..o...o...{}...{}..{}...g..t..g..#####...###...S.....|...KKKKKKK.",
                "###################################..####..###############...###############",
                "###################################..####..###############...###############"
            )
        ),

        // 1-2: Kryształowa Jaskinia (underground theme, brick ceilings, elevated coin paths, moving bridge)
        level(
            index = 2,
            code = "1-2",
            namePl = "Kryształowa Jaskinia",
            nameEn = "Crystal Cave",
            theme = LevelTheme.CAVE,
            timeLimitSec = 180,
            platforms = listOf(
                PlatformSpec(startX = 30f, startY = 10.5f, endX = 38.5f, endY = 10.5f, width = 3f, speed = 2.4f)
            ),
            rows = listOf(
                "KKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKK",
                "KKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKK",
                "K..........................................................................K",
                "K................................................................F.........K",
                "K........ooooooo.................................................|.........K",
                "K.......BBBBBBBBB.............oooo...............................|.........K",
                "K............................CCCCCC..........o..o..o.............|.........K",
                "K...........................................BBBBBBBBB............|.........K",
                "K.........B??B..M.UBB...................................B?B......|.........K",
                "K........................[].........o..o.........................|.........K",
                "K.....o..o...............{}............................###..S....|.........K",
                "K..P.Q..g..g..t...g..t...{}....g...........t..g..g....####.......|...KKKK..K",
                "KKKKKKKKKKKKKKKKKKKKKK..KKKKK............KKKKKKKKKKKKKKKKKKKK..KKKKKKKKKKKKK",
                "KKKKKKKKKKKKKKKKKKKKKK..KKKKK............KKKKKKKKKKKKKKKKKKKK..KKKKKKKKKKKKK"
            )
        ),

        // 1-3: Mosty w Chmurach (bright sky, one-way cloud islands, trampolines, moving vertical/horiz platforms)
        level(
            index = 3,
            code = "1-3",
            namePl = "Mosty w Chmurach",
            nameEn = "Sky Bridges",
            theme = LevelTheme.SKY,
            timeLimitSec = 180,
            platforms = listOf(
                PlatformSpec(startX = 27f, startY = 10.5f, endX = 27f, endY = 6.5f, width = 3f, speed = 2.1f),
                PlatformSpec(startX = 47f, startY = 9.5f, endX = 53f, endY = 9.5f, width = 3f, speed = 2.6f)
            ),
            rows = listOf(
                "............................................................................",
                "............................................................................",
                "............................................................................",
                ".........................o.o.o..................................F...........",
                "........................CCCCCCC.................................|...........",
                "................o.o.............................................|...........",
                "...............CCCCC...M....................o..o................|...........",
                "...................................CCC.....BBBBBB...?...........|...........",
                "........?...?.........g.........................................|...........",
                ".....o..o................................o..........h...........|...........",
                "............CCCC...CCCC.......CCC......CCCCC.............S......|...........",
                "..P..Q....h......................................o.......###....|...KKKKKKK.",
                "########...####..######..........####..#####...#####..######################",
                "########...####..######..........####..#####...#####..######################"
            )
        ),

        // 2-1: Złota Dolina (sunset, taller pipes, mixed hoppers & shellbacks, star bonus run)
        level(
            index = 4,
            code = "2-1",
            namePl = "Złota Dolina",
            nameEn = "Golden Valley",
            theme = LevelTheme.VALLEY,
            timeLimitSec = 190,
            rows = listOf(
                "................................................................................",
                "................................................................................",
                "................................................................................",
                "................................................................................",
                "....................................................................F...........",
                ".................o..o..o............................................|...........",
                "................BBBBBBBBB.....................oooo..................|...........",
                ".............................................CCCCCC.................|...........",
                "........B?U?B.................B*.M.B................................|...........",
                ".......................[].............[].....................#......|...........",
                "..............[]...[]..{}...h....t....{}....[]..............##......|...........",
                "..P..Q..g..t..{}...{}..{}.............{}....{}...g..h..t...###..S...|...KKKKKKK.",
                "#################..################################...#####..###################",
                "#################..################################...#####..###################"
            )
        ),

        // 2-2: Kamienne Podziemia (lava pits, moving bridges, star power-up, springs)
        level(
            index = 5,
            code = "2-2",
            namePl = "Kamienne Podziemia",
            nameEn = "Stone Depths",
            theme = LevelTheme.DEPTHS,
            timeLimitSec = 190,
            platforms = listOf(
                PlatformSpec(startX = 20f, startY = 9.5f, endX = 28f, endY = 9.5f, width = 3f, speed = 2.8f),
                PlatformSpec(startX = 48f, startY = 10.0f, endX = 56f, endY = 7.5f, width = 3f, speed = 2.4f)
            ),
            rows = listOf(
                "KKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKK",
                "K..............................................................................K",
                "K...................................................................F..........K",
                "K...................................................................|..........K",
                "K..........................................ooo......................|..........K",
                "K.............o.o.o.......................KKKKK.....................|..........K",
                "K............KKKKKKK................................................|..........K",
                "K..............................B*B.........................o..o.....|..........K",
                "K......BM?B.............................h..g..............BBBBBB....|..........K",
                "K....................................KKKKKKKKK...t..................|..........K",
                "K...o..o..........S.........................................S.......|..........K",
                "K.P..Q...g..t...####.........####...g...t..g....###........####.....|...KKKK...K",
                "KKKKKKKKKKKKKKKKKKK~~~~~~~~~KKKKKK~~KKKKKKKKKKK~~~~KKKKKKKKKKKKK~~~KKKKKKKKKKKKK",
                "KKKKKKKKKKKKKKKKKKK~~~~~~~~~KKKKKK~~KKKKKKKKKKK~~~~KKKKKKKKKKKKK~~~KKKKKKKKKKKKK"
            )
        ),

        // 2-3: Zamek Ognia (boss bridge battle against Spike King — 3 stomps OR hit the AXE 'A'!)
        level(
            index = 6,
            code = "2-3",
            namePl = "Zamek Ognia",
            nameEn = "Ember Castle",
            theme = LevelTheme.CASTLE,
            timeLimitSec = 220,
            platforms = listOf(
                PlatformSpec(startX = 30f, startY = 9.5f, endX = 37f, endY = 9.5f, width = 3f, speed = 2.5f)
            ),
            rows = listOf(
                "KKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKK",
                "K..............................................................................K",
                "K..............................................................................K",
                "K..............................................................................K",
                "K..............................................................................K",
                "K..............................................................................K",
                "K................o..o..o.......................................................K",
                "K...............KKKKKKKKK...........................................o..o..o....K",
                "K......BM?B.................................B*..MB................KKKKKK..K....K",
                "K..............................................................................K",
                "K........................................................X...........A.........K",
                "K.P..Q...g..t...###.....g..t...####........h..t..g..===================KKKKKKK.K",
                "KKKKKKKKKKKKKKKKKKK~~~~KKKKKKK~~~~~KKKKKKKKKKKKKKKKK~~~~~~~~~~~~~~~~~~~KKKKKKK.K",
                "KKKKKKKKKKKKKKKKKKK~~~~KKKKKKK~~~~~KKKKKKKKKKKKKKKKK~~~~~~~~~~~~~~~~~~~KKKKKKKKK"
            )
        )
    )

    fun byIndex(index: Int): LevelDef =
        ALL.firstOrNull { it.index == index } ?: ALL.first()

    private fun level(
        index: Int,
        code: String,
        namePl: String,
        nameEn: String,
        theme: LevelTheme,
        timeLimitSec: Int,
        rows: List<String>,
        platforms: List<PlatformSpec> = emptyList()
    ): LevelDef {
        val targetWidth = rows.maxOf { it.length }
        val normalized = rows.map { it.padEnd(targetWidth, '.') }
        return LevelDef(
            index = index,
            code = code,
            namePl = namePl,
            nameEn = nameEn,
            theme = theme,
            rows = normalized,
            timeLimitSec = timeLimitSec,
            platforms = platforms
        )
    }

    fun charToTile(ch: Char): TileType = when (ch) {
        '#' -> TileType.GROUND
        'B' -> TileType.BRICK
        '?' -> TileType.QUESTION_COIN
        'M' -> TileType.QUESTION_POWER
        '*' -> TileType.QUESTION_STAR
        'U' -> TileType.QUESTION_ONEUP
        '[' -> TileType.PIPE_TL
        ']' -> TileType.PIPE_TR
        '{' -> TileType.PIPE_BL
        '}' -> TileType.PIPE_BR
        'C' -> TileType.CLOUD_PLATFORM
        'K' -> TileType.CASTLE_BLOCK
        '=' -> TileType.BRIDGE
        '~' -> TileType.LAVA
        '^' -> TileType.SPIKES
        'S' -> TileType.SPRING
        '|' -> TileType.FLAGPOLE
        'F' -> TileType.FLAG_TOP
        'A' -> TileType.AXE
        else -> TileType.EMPTY
    }
}
