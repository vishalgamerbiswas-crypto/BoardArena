package com.example.game

import kotlin.random.Random

/**
 * Dynamic Ludo board layout selected strictly by player count:
 * - 2, 3, or 4 players -> SQUARE (classic balanced 15x15 four-zone board)
 * - 5 or 6 players     -> CIRCULAR (expansive 6-zone circular ring board)
 */
enum class LudoBoardLayout(
    val displayName: String,
    val arms: Int,
    val cellsPerArm: Int,
    val totalTrackCells: Int,
    val homeEntrySteps: Int,
    val homeSteps: Int
) {
    SQUARE(
        displayName = "Square Board",
        arms = 4,
        cellsPerArm = 13,
        totalTrackCells = 52,
        homeEntrySteps = 51,
        homeSteps = 57
    ),
    CIRCULAR(
        displayName = "Circular Board",
        arms = 6,
        cellsPerArm = 13,
        totalTrackCells = 78,
        homeEntrySteps = 77,
        homeSteps = 83
    );

    companion object {
        fun forPlayerCount(playerCount: Int): LudoBoardLayout =
            if (playerCount <= 4) SQUARE else CIRCULAR
    }
}

/**
 * Unified automatic unique color assignment used across both Offline and Online modes.
 *
 * Guarantees:
 * - Every player receives a random color from the remaining unused pool.
 * - Once a color (e.g., Red) is assigned, it is immediately removed from the available pool.
 * - No two players can ever share the same color.
 */
object ColorAssigner {

    fun availableColors(
        gameType: GameType,
        alreadyAssigned: Collection<PlayerColor>
    ): List<PlayerColor> {
        val used = alreadyAssigned.toSet()
        return PlayerColor.paletteFor(gameType).filter { it !in used }
    }

    fun assignNextColor(
        gameType: GameType,
        alreadyAssigned: Collection<PlayerColor>,
        random: Random = Random.Default
    ): PlayerColor {
        val available = availableColors(gameType, alreadyAssigned)
        require(available.isNotEmpty()) {
            "All unique colors (${PlayerColor.paletteFor(gameType).size}) are already assigned for ${gameType.displayName}."
        }
        return available[random.nextInt(available.size)]
    }

    fun assignAllColors(
        gameType: GameType,
        playerCount: Int,
        random: Random = Random.Default
    ): List<PlayerColor> {
        val palette = PlayerColor.paletteFor(gameType)
        require(playerCount in 1..palette.size) {
            "Player count $playerCount out of bounds (1..${palette.size}) for ${gameType.displayName}."
        }
        val pool = palette.toMutableList()
        val result = ArrayList<PlayerColor>(playerCount)
        repeat(playerCount) {
            val pickIndex = random.nextInt(pool.size)
            result.add(pool.removeAt(pickIndex))
        }
        return result
    }

    /**
     * Balanced seat layout matching the dynamic board shape:
     * - Ludo 2p (Square): diagonally opposite corners [0, 2]
     * - Ludo 3p (Square): 3 corners [0, 1, 2]
     * - Ludo 4p (Square): all 4 corners [0, 1, 2, 3]
     * - Ludo 5p (Circular): 5 of 6 radial zones [0, 1, 2, 3, 4]
     * - Ludo 6p (Circular): all 6 radial zones [0, 1, 2, 3, 4, 5]
     * - Snakes & Ladders: sequential [0..count-1]
     */
    fun seatsForCapacity(gameType: GameType, count: Int): List<Int> {
        if (gameType == GameType.SNAKES_LADDERS) {
            return (0 until count).toList()
        }
        return when (count) {
            1 -> listOf(0)
            2 -> listOf(0, 2)
            3 -> listOf(0, 1, 2)
            4 -> listOf(0, 1, 2, 3)
            5 -> listOf(0, 1, 2, 3, 4)
            else -> listOf(0, 1, 2, 3, 4, 5)
        }
    }

    /**
     * Re-indexes players into balanced seats matching the actual player count when a match starts.
     */
    fun assignBalancedSeats(gameType: GameType, players: List<PlayerInfo>): List<PlayerInfo> {
        val seats = seatsForCapacity(gameType, players.size)
        return players.mapIndexed { idx, player ->
            player.copy(seatIndex = seats.getOrElse(idx) { idx })
        }
    }

    /**
     * Returns the next free seat index for a newly joining online player.
     */
    fun nextSeatIndex(
        gameType: GameType,
        maxPlayers: Int,
        usedSeats: Collection<Int>
    ): Int {
        val preferred = seatsForCapacity(gameType, maxPlayers)
        val used = usedSeats.toSet()
        return preferred.firstOrNull { it !in used }
            ?: (0 until maxPlayers).firstOrNull { it !in used }
            ?: 0
    }
}
