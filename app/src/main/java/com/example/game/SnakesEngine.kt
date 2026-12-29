package com.example.game

import kotlin.random.Random

/**
 * Pure deterministic engine for classic Snakes & Ladders supporting 2 to 10 players
 * on a shared 1-100 serpentine board.
 */
data class SnakesBoardState(
    /** Map of PlayerColor.name -> current board square (0 = start off-board, 1..100). */
    val positions: Map<String, Int> = emptyMap(),
    val lastFromSquare: Int = 0,
    val lastToSquare: Int = 0,
    val lastMovedColor: String = ""
) {
    fun positionFor(color: PlayerColor): Int = positions[color.name] ?: 0

    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "positions" to positions,
        "lastFromSquare" to lastFromSquare,
        "lastToSquare" to lastToSquare,
        "lastMovedColor" to lastMovedColor
    )

    companion object {
        fun initialFor(players: List<PlayerInfo>): SnakesBoardState = SnakesBoardState(
            positions = players.associate { it.color.name to 0 },
            lastFromSquare = 0,
            lastToSquare = 0,
            lastMovedColor = ""
        )

        fun fromFirestoreMap(map: Map<*, *>?): SnakesBoardState {
            if (map == null) return SnakesBoardState()
            val rawPos = map["positions"] as? Map<*, *>
            val parsedPos = buildMap<String, Int> {
                rawPos?.forEach { (k, v) ->
                    val key = k as? String ?: return@forEach
                    put(key, (v as? Number)?.toInt() ?: 0)
                }
            }
            return SnakesBoardState(
                positions = parsedPos,
                lastFromSquare = (map["lastFromSquare"] as? Number)?.toInt() ?: 0,
                lastToSquare = (map["lastToSquare"] as? Number)?.toInt() ?: 0,
                lastMovedColor = map["lastMovedColor"] as? String ?: ""
            )
        }
    }
}

enum class SnakesEventType {
    MOVE,
    LADDER,
    SNAKE,
    OVERSHOOT,
    WIN
}

data class SnakesTurnOutcome(
    val newState: SnakesBoardState,
    val diceValue: Int,
    val fromSquare: Int,
    val intermediateSquare: Int,
    val finalSquare: Int,
    val nextTurnIndex: Int,
    val turnsDelta: Int,
    val roundsDelta: Int,
    val consumedTestRollKey: String?,
    val winnerPlayer: PlayerInfo?,
    val eventType: SnakesEventType,
    val message: String,
    val extraTurnGranted: Boolean = false
)

object SnakesEngine {
    const val BOARD_SIZE = 100
    const val GRID_DIM = 10

    /** Balanced ladders: bottom square -> top square (always strictly ascending). */
    val LADDERS: Map<Int, Int> = mapOf(
        3 to 22,
        8 to 30,
        17 to 43,
        28 to 55,
        40 to 63,
        51 to 67,
        62 to 81,
        74 to 92
    )

    /** Balanced snakes: head square -> tail square (always strictly descending). */
    val SNAKES: Map<Int, Int> = mapOf(
        25 to 5,
        36 to 14,
        48 to 26,
        56 to 38,
        69 to 46,
        79 to 58,
        94 to 71,
        98 to 77
    )

    /**
     * Converts a board square (1..100) to (col, row) coordinates where row=0 is the BOTTOM row
     * and row=9 is the TOP row (classic serpentine boustrophedon layout).
     */
    fun squareToGrid(square: Int): Pair<Int, Int> {
        val s = square.coerceIn(1, BOARD_SIZE) - 1
        val row = s / GRID_DIM
        val offset = s % GRID_DIM
        val col = if (row % 2 == 0) offset else (GRID_DIM - 1 - offset)
        return col to row
    }

    /**
     * Resolves a full turn for the active player, automatically climbing ladders,
     * sliding down snakes, enforcing exact-100 winning, and consuming any pending test roll.
     */
    fun rollAndMove(
        players: List<PlayerInfo>,
        currentTurnIndex: Int,
        state: SnakesBoardState,
        pendingTestRolls: Map<String, Int>,
        extraRollOnSix: Boolean = true,
        random: Random = Random.Default
    ): SnakesTurnOutcome {
        require(players.isNotEmpty()) { "Players list cannot be empty." }
        val active = players[currentTurnIndex]
        val forcedRoll = pendingTestRolls[active.color.name]?.takeIf { it in 1..6 }
        val dice = forcedRoll ?: (random.nextInt(6) + 1)
        val consumedKey = if (forcedRoll != null) active.color.name else null

        val fromSquare = state.positionFor(active.color)
        val candidate = fromSquare + dice

        if (candidate > BOARD_SIZE) {
            val nextIdx = (currentTurnIndex + 1) % players.size
            val roundDelta = if (nextIdx == 0) 1 else 0
            return SnakesTurnOutcome(
                newState = state.copy(
                    lastFromSquare = fromSquare,
                    lastToSquare = fromSquare,
                    lastMovedColor = active.color.name
                ),
                diceValue = dice,
                fromSquare = fromSquare,
                intermediateSquare = fromSquare,
                finalSquare = fromSquare,
                nextTurnIndex = nextIdx,
                turnsDelta = 1,
                roundsDelta = roundDelta,
                consumedTestRollKey = consumedKey,
                winnerPlayer = null,
                eventType = SnakesEventType.OVERSHOOT,
                message = "${active.name} rolled $dice — needs exact ${BOARD_SIZE - fromSquare} to win."
            )
        }

        val ladderTop = LADDERS[candidate]
        val snakeTail = SNAKES[candidate]
        val finalSquare = ladderTop ?: snakeTail ?: candidate

        val updatedPositions = state.positions.toMutableMap().apply {
            put(active.color.name, finalSquare)
        }

        val won = finalSquare == BOARD_SIZE
        val extraTurn = !won && extraRollOnSix && dice == 6
        val nextIdx = if (won || extraTurn) currentTurnIndex else (currentTurnIndex + 1) % players.size
        val roundDelta = if (!won && !extraTurn && nextIdx == 0) 1 else 0

        val (eventType, msg) = when {
            won -> SnakesEventType.WIN to "${active.name} reached 100 and wins the match!"
            ladderTop != null -> SnakesEventType.LADDER to "${active.name} rolled $dice → climbed ladder $candidate → $ladderTop!" +
                if (extraTurn) " Bonus roll!" else ""
            snakeTail != null -> SnakesEventType.SNAKE to "${active.name} rolled $dice → bitten at $candidate → slid to $snakeTail!" +
                if (extraTurn) " Bonus roll!" else ""
            extraTurn -> SnakesEventType.MOVE to "${active.name} rolled 6 → moved to $finalSquare! Bonus roll!"
            else -> SnakesEventType.MOVE to "${active.name} rolled $dice → moved to $finalSquare."
        }

        return SnakesTurnOutcome(
            newState = SnakesBoardState(
                positions = updatedPositions.toMap(),
                lastFromSquare = fromSquare,
                lastToSquare = finalSquare,
                lastMovedColor = active.color.name
            ),
            diceValue = dice,
            fromSquare = fromSquare,
            intermediateSquare = candidate,
            finalSquare = finalSquare,
            nextTurnIndex = nextIdx,
            turnsDelta = if (won) 1 else if (extraTurn) 0 else 1,
            roundsDelta = roundDelta,
            consumedTestRollKey = consumedKey,
            winnerPlayer = if (won) active else null,
            eventType = eventType,
            message = msg,
            extraTurnGranted = extraTurn
        )
    }
}
