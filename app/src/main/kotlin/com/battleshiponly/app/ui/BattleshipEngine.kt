package com.battleshiponly.app.ui

import androidx.lifecycle.ViewModel
import kotlin.random.Random

const val BS_SIZE = 10

val CLASSIC_FLEET_SIZES = listOf(4, 3, 3, 2, 2, 2, 1, 1, 1, 1)

enum class BsDifficulty { EASY, MEDIUM, HARD, EXPERT }

enum class BsPhase { SETUP, PLAYING, PLAYER_WON, ENEMY_WON }

enum class BsCellState {
    EMPTY,
    SHIP,
    MISS,
    HIT,
    SUNK
}

data class BsPos(val row: Int, val col: Int) {
    fun inBounds(): Boolean = row in 0 until BS_SIZE && col in 0 until BS_SIZE
}

data class BsShip(
    val id: Int,
    val cells: List<BsPos>,
    val hits: Set<BsPos> = emptySet()
) {
    val size: Int get() = cells.size
    val isSunk: Boolean get() = cells.isNotEmpty() && hits.size >= cells.size
}

data class BsShotOutcome(
    val pos: BsPos,
    val hit: Boolean,
    val sunk: Boolean,
    val sunkShipCells: List<BsPos> = emptyList(),
    val allSunk: Boolean = false
)

data class BsBoard(
    val ships: List<BsShip> = emptyList(),
    val shots: Map<BsPos, BsCellState> = emptyMap() // MISS, HIT, SUNK
) {
    val shipCells: Set<BsPos> by lazy { ships.flatMap { it.cells }.toSet() }
    val allShipsSunk: Boolean get() = ships.isNotEmpty() && ships.all { it.isSunk }
    val remainingShipsCount: Int get() = ships.count { !it.isSunk }

    fun cellStateForOwner(pos: BsPos): BsCellState {
        shots[pos]?.let { return it }
        return if (pos in shipCells) BsCellState.SHIP else BsCellState.EMPTY
    }

    fun cellStateForAttacker(pos: BsPos): BsCellState {
        return shots[pos] ?: BsCellState.EMPTY
    }

    fun canPlaceShip(start: BsPos, length: Int, horizontal: Boolean): Boolean {
        val cells = computeShipCells(start, length, horizontal) ?: return false
        for (c in cells) {
            for (dr in -1..1) {
                for (dc in -1..1) {
                    val neighbor = BsPos(c.row + dr, c.col + dc)
                    if (neighbor in shipCells) return false
                }
            }
        }
        return true
    }

    fun placeShip(start: BsPos, length: Int, horizontal: Boolean): BsBoard? {
        if (!canPlaceShip(start, length, horizontal)) return null
        val cells = computeShipCells(start, length, horizontal) ?: return null
        val nextId = (ships.maxOfOrNull { it.id } ?: 0) + 1
        return copy(ships = ships + BsShip(id = nextId, cells = cells))
    }

    fun receiveShot(pos: BsPos): Pair<BsBoard, BsShotOutcome>? {
        if (!pos.inBounds() || pos in shots) return null
        val hitShipIdx = ships.indexOfFirst { pos in it.cells }
        if (hitShipIdx < 0) {
            val nextShots = shots + (pos to BsCellState.MISS)
            return copy(shots = nextShots) to BsShotOutcome(pos = pos, hit = false, sunk = false)
        }

        val hitShip = ships[hitShipIdx]
        val updatedShip = hitShip.copy(hits = hitShip.hits + pos)
        val nextShips = ships.toMutableList().apply { this[hitShipIdx] = updatedShip }
        val nextShots = shots.toMutableMap()

        if (updatedShip.isSunk) {
            for (c in updatedShip.cells) {
                nextShots[c] = BsCellState.SUNK
            }
            // Automatically mark surrounding halo cells as water (standard Polish no-touch rule)
            for (c in updatedShip.cells) {
                for (dr in -1..1) {
                    for (dc in -1..1) {
                        val n = BsPos(c.row + dr, c.col + dc)
                        if (n.inBounds() && n !in nextShots) {
                            nextShots[n] = BsCellState.MISS
                        }
                    }
                }
            }
        } else {
            nextShots[pos] = BsCellState.HIT
        }

        val nextBoard = copy(ships = nextShips, shots = nextShots)
        return nextBoard to BsShotOutcome(
            pos = pos,
            hit = true,
            sunk = updatedShip.isSunk,
            sunkShipCells = if (updatedShip.isSunk) updatedShip.cells else emptyList(),
            allSunk = nextBoard.allShipsSunk
        )
    }

    fun applyRemoteShotResult(outcome: BsShotOutcome): BsBoard {
        val nextShots = shots.toMutableMap()
        if (!outcome.hit) {
            nextShots[outcome.pos] = BsCellState.MISS
            return copy(shots = nextShots)
        }
        if (outcome.sunk && outcome.sunkShipCells.isNotEmpty()) {
            for (c in outcome.sunkShipCells) {
                nextShots[c] = BsCellState.SUNK
            }
            for (c in outcome.sunkShipCells) {
                for (dr in -1..1) {
                    for (dc in -1..1) {
                        val n = BsPos(c.row + dr, c.col + dc)
                        if (n.inBounds() && n !in nextShots) {
                            nextShots[n] = BsCellState.MISS
                        }
                    }
                }
            }
            val nextId = (ships.maxOfOrNull { it.id } ?: 0) + 1
            val sunkShip = BsShip(id = nextId, cells = outcome.sunkShipCells, hits = outcome.sunkShipCells.toSet())
            return copy(ships = ships + sunkShip, shots = nextShots)
        } else {
            nextShots[outcome.pos] = BsCellState.HIT
            return copy(shots = nextShots)
        }
    }

    companion object {
        fun computeShipCells(start: BsPos, length: Int, horizontal: Boolean): List<BsPos>? {
            if (length <= 0) return null
            val list = ArrayList<BsPos>(length)
            for (i in 0 until length) {
                val p = if (horizontal) BsPos(start.row, start.col + i) else BsPos(start.row + i, start.col)
                if (!p.inBounds()) return null
                list.add(p)
            }
            return list
        }

        fun randomFleet(random: Random = Random.Default): BsBoard {
            for (restart in 0 until 50) {
                var board = BsBoard()
                var ok = true
                for (size in CLASSIC_FLEET_SIZES) {
                    var placed = false
                    for (attempt in 0 until 120) {
                        val horiz = random.nextBoolean()
                        val r = random.nextInt(BS_SIZE)
                        val c = random.nextInt(BS_SIZE)
                        val next = board.placeShip(BsPos(r, c), size, horiz)
                        if (next != null) {
                            board = next
                            placed = true
                            break
                        }
                    }
                    if (!placed) {
                        ok = false
                        break
                    }
                }
                if (ok && board.ships.size == CLASSIC_FLEET_SIZES.size) return board
            }
            return BsBoard()
        }
    }
}

class BattleshipAi(private val random: Random = Random.Default) {

    fun chooseShot(targetBoard: BsBoard, difficulty: BsDifficulty): BsPos? {
        val unshot = mutableListOf<BsPos>()
        for (r in 0 until BS_SIZE) {
            for (c in 0 until BS_SIZE) {
                val p = BsPos(r, c)
                if (p !in targetBoard.shots) unshot.add(p)
            }
        }
        if (unshot.isEmpty()) return null

        if (difficulty == BsDifficulty.EASY) {
            return unshot.random(random)
        }

        // Target mode: find active unsunk hits
        val activeHits = targetBoard.shots.entries
            .filter { it.value == BsCellState.HIT }
            .map { it.key }

        if (activeHits.isNotEmpty()) {
            val targetCandidates = computeTargetCandidates(activeHits, targetBoard.shots, difficulty != BsDifficulty.MEDIUM)
            if (targetCandidates.isNotEmpty()) {
                return targetCandidates.random(random)
            }
        }

        // Hunt mode
        return when (difficulty) {
            BsDifficulty.EASY, BsDifficulty.MEDIUM -> unshot.random(random)
            BsDifficulty.HARD -> {
                val hasMultiCellLeft = targetBoard.ships.any { !it.isSunk && it.size >= 2 }
                val parity = if (hasMultiCellLeft) unshot.filter { (it.row + it.col) % 2 == 0 } else emptyList()
                if (parity.isNotEmpty()) parity.random(random) else unshot.random(random)
            }
            BsDifficulty.EXPERT -> chooseHighestProbabilityCell(targetBoard, unshot)
        }
    }

    private fun computeTargetCandidates(
        activeHits: List<BsPos>,
        shots: Map<BsPos, BsCellState>,
        useLineOrientation: Boolean
    ): List<BsPos> {
        if (useLineOrientation && activeHits.size >= 2) {
            val sameRow = activeHits.all { it.row == activeHits[0].row }
            val sameCol = activeHits.all { it.col == activeHits[0].col }
            if (sameRow) {
                val r = activeHits[0].row
                val minC = activeHits.minOf { it.col }
                val maxC = activeHits.maxOf { it.col }
                val ends = listOf(BsPos(r, minC - 1), BsPos(r, maxC + 1))
                    .filter { it.inBounds() && it !in shots }
                if (ends.isNotEmpty()) return ends
            } else if (sameCol) {
                val c = activeHits[0].col
                val minR = activeHits.minOf { it.row }
                val maxR = activeHits.maxOf { it.row }
                val ends = listOf(BsPos(minR - 1, c), BsPos(maxR + 1, c))
                    .filter { it.inBounds() && it !in shots }
                if (ends.isNotEmpty()) return ends
            }
        }

        val dirs = listOf(BsPos(-1, 0), BsPos(1, 0), BsPos(0, -1), BsPos(0, 1))
        val neighbors = mutableSetOf<BsPos>()
        for (h in activeHits) {
            for (d in dirs) {
                val n = BsPos(h.row + d.row, h.col + d.col)
                if (n.inBounds() && n !in shots) neighbors.add(n)
            }
        }
        return neighbors.toList()
    }

    private fun chooseHighestProbabilityCell(targetBoard: BsBoard, unshot: List<BsPos>): BsPos {
        val remainingSizes = targetBoard.ships.filter { !it.isSunk }.map { it.size }
            .ifEmpty { listOf(1) }
        val heat = Array(BS_SIZE) { IntArray(BS_SIZE) }
        val blocked = targetBoard.shots.keys

        for (size in remainingSizes) {
            // Horizontal placements
            for (r in 0 until BS_SIZE) {
                for (c in 0..(BS_SIZE - size)) {
                    var fits = true
                    for (k in 0 until size) {
                        if (BsPos(r, c + k) in blocked) {
                            fits = false
                            break
                        }
                    }
                    if (fits) {
                        for (k in 0 until size) heat[r][c + k]++
                    }
                }
            }
            // Vertical placements
            if (size > 1) {
                for (r in 0..(BS_SIZE - size)) {
                    for (c in 0 until BS_SIZE) {
                        var fits = true
                        for (k in 0 until size) {
                            if (BsPos(r + k, c) in blocked) {
                                fits = false
                                break
                            }
                        }
                        if (fits) {
                            for (k in 0 until size) heat[r + k][c]++
                        }
                    }
                }
            }
        }

        var bestHeat = -1
        val bestCells = mutableListOf<BsPos>()
        for (p in unshot) {
            val h = heat[p.row][p.col]
            if (h > bestHeat) {
                bestHeat = h
                bestCells.clear()
                bestCells.add(p)
            } else if (h == bestHeat) {
                bestCells.add(p)
            }
        }
        return bestCells.random(random)
    }
}

data class BsGameState(
    val phase: BsPhase = BsPhase.SETUP,
    val playerBoard: BsBoard = BsBoard.randomFleet(),
    val enemyBoard: BsBoard = BsBoard.randomFleet(),
    val isPlayerTurn: Boolean = true,
    val difficulty: BsDifficulty = BsDifficulty.MEDIUM,
    val placementHorizontal: Boolean = true,
    val lastMessagePl: String = "Rozstaw flotę lub kliknij Start!",
    val lastMessageEn: String = "Place your fleet or tap Start!",
    val playerWins: Int = 0,
    val enemyWins: Int = 0,
    val playerShots: Int = 0,
    val playerHits: Int = 0
) {
    val nextShipSizeToPlace: Int?
        get() = CLASSIC_FLEET_SIZES.getOrNull(playerBoard.ships.size)
    val isFleetReady: Boolean
        get() = playerBoard.ships.size == CLASSIC_FLEET_SIZES.size
    val isGameOver: Boolean
        get() = phase == BsPhase.PLAYER_WON || phase == BsPhase.ENEMY_WON
}

class BattleshipController(
    difficulty: BsDifficulty = BsDifficulty.MEDIUM,
    private val ai: BattleshipAi = BattleshipAi(),
    private val random: Random = Random.Default
) {
    var state: BsGameState = BsGameState(
        playerBoard = BsBoard.randomFleet(random),
        enemyBoard = BsBoard.randomFleet(random),
        difficulty = difficulty
    )
        private set

    fun randomizePlayerFleet() {
        if (state.phase != BsPhase.SETUP) return
        state = state.copy(
            playerBoard = BsBoard.randomFleet(random),
            lastMessagePl = "Wylosowano nową flotę — kliknij Start!",
            lastMessageEn = "Randomized fleet — tap Start!"
        )
    }

    fun clearPlayerFleet() {
        if (state.phase != BsPhase.SETUP) return
        state = state.copy(
            playerBoard = BsBoard(),
            lastMessagePl = "Kliknij planszę, aby ustawić 4-masztowiec",
            lastMessageEn = "Tap board to place 4-cell ship"
        )
    }

    fun togglePlacementOrientation() {
        state = state.copy(placementHorizontal = !state.placementHorizontal)
    }

    fun placeNextShipAt(pos: BsPos): Boolean {
        if (state.phase != BsPhase.SETUP) return false
        val size = state.nextShipSizeToPlace ?: return false
        val placed = state.playerBoard.placeShip(pos, size, state.placementHorizontal) ?: return false
        val nextSize = CLASSIC_FLEET_SIZES.getOrNull(placed.ships.size)
        state = state.copy(
            playerBoard = placed,
            lastMessagePl = if (nextSize != null) "Ustaw $nextSize-masztowiec" else "Flota gotowa — kliknij Start!",
            lastMessageEn = if (nextSize != null) "Place $nextSize-cell ship" else "Fleet ready — tap Start!"
        )
        return true
    }

    fun setDifficulty(difficulty: BsDifficulty) {
        state = state.copy(difficulty = difficulty)
    }

    fun startBattle(): Boolean {
        if (state.phase != BsPhase.SETUP || !state.isFleetReady) return false
        state = state.copy(
            phase = BsPhase.PLAYING,
            enemyBoard = BsBoard.randomFleet(random),
            isPlayerTurn = true,
            playerShots = 0,
            playerHits = 0,
            lastMessagePl = "Twoja kolej — strzelaj w planszę przeciwnika!",
            lastMessageEn = "Your turn — fire at enemy waters!"
        )
        return true
    }

    fun playerFireAt(pos: BsPos): BsShotOutcome? {
        if (state.phase != BsPhase.PLAYING || !state.isPlayerTurn) return null
        val (nextEnemy, outcome) = state.enemyBoard.receiveShot(pos) ?: return null
        val won = outcome.allSunk
        state = state.copy(
            enemyBoard = nextEnemy,
            phase = if (won) BsPhase.PLAYER_WON else BsPhase.PLAYING,
            isPlayerTurn = if (won) false else outcome.hit, // Hit = bonus shot!
            playerShots = state.playerShots + 1,
            playerHits = state.playerHits + if (outcome.hit) 1 else 0,
            playerWins = state.playerWins + if (won) 1 else 0,
            lastMessagePl = when {
                won -> "Zwycięstwo! Zatopiłeś całą flotę!"
                outcome.sunk -> "Trafiony zatopiony! Strzelasz dalej!"
                outcome.hit -> "Trafiony! Strzelasz dalej!"
                else -> "Pudło! Kolej komputera..."
            },
            lastMessageEn = when {
                won -> "Victory! You sank the entire fleet!"
                outcome.sunk -> "Hit & Sunk! Shoot again!"
                outcome.hit -> "Hit! Shoot again!"
                else -> "Miss! Computer's turn..."
            }
        )
        return outcome
    }

    fun playAiShot(): BsShotOutcome? {
        if (state.phase != BsPhase.PLAYING || state.isPlayerTurn) return null
        val target = ai.chooseShot(state.playerBoard, state.difficulty) ?: return null
        val (nextPlayer, outcome) = state.playerBoard.receiveShot(target) ?: return null
        val lost = outcome.allSunk
        state = state.copy(
            playerBoard = nextPlayer,
            phase = if (lost) BsPhase.ENEMY_WON else BsPhase.PLAYING,
            isPlayerTurn = if (lost) false else !outcome.hit, // AI keeps shooting on hit
            enemyWins = state.enemyWins + if (lost) 1 else 0,
            lastMessagePl = when {
                lost -> "Przegrana — komputer zatopił Twoją flotę!"
                outcome.sunk -> "Komputer zatopił Twój statek! Strzela dalej..."
                outcome.hit -> "Komputer trafił! Strzela dalej..."
                else -> "Komputer spudłował — Twoja kolej!"
            },
            lastMessageEn = when {
                lost -> "Defeat — computer sank your fleet!"
                outcome.sunk -> "Computer sank your ship! Shooting again..."
                outcome.hit -> "Computer hit! Shooting again..."
                else -> "Computer missed — your turn!"
            }
        )
        return outcome
    }

    fun newMatch() {
        state = state.copy(
            phase = BsPhase.SETUP,
            playerBoard = BsBoard.randomFleet(random),
            enemyBoard = BsBoard.randomFleet(random),
            isPlayerTurn = true,
            playerShots = 0,
            playerHits = 0,
            lastMessagePl = "Rozstaw flotę lub kliknij Start!",
            lastMessageEn = "Place your fleet or tap Start!"
        )
    }
}

class BattleshipViewModel : ViewModel() {
    val controller = BattleshipController()
}
