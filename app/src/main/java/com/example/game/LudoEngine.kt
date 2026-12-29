package com.example.game

import kotlin.random.Random

/**
 * Pure deterministic engine for Ludo supporting BOTH dynamic board layouts:
 *
 * 1. SQUARE layout (2, 3, or 4 players — classic 15x15 four-zone board):
 *    - 4 arms x 13 cells = 52 shared outer track squares.
 *    - Start squares: seat * 13 (safe zones).
 *    - Secondary safe stars: seat * 13 + 8 (safe zones).
 *    - Progress `steps`: 0 = Yard, 1..51 = Main track, 52..56 = Home Stretch, 57 = HOME.
 *
 * 2. CIRCULAR layout (5 or 6 players — expansive 6-zone circular ring board):
 *    - 6 arms x 13 cells = 78 shared outer track squares.
 *    - Start squares: (seat * 13 + 8) % 78 (safe zones).
 *    - Secondary safe stars: (seat * 13 + 3) % 78 (safe zones).
 *    - Progress `steps`: 0 = Yard, 1..77 = Main track, 78..82 = Home Stretch, 83 = HOME.
 */
data class LudoBoardState(
    /** Map of PlayerColor.name -> 4 token progress values (0..homeSteps). */
    val tokenSteps: Map<String, List<Int>> = emptyMap(),
    val layoutName: String = LudoBoardLayout.SQUARE.name,
    val consecutiveSixes: Int = 0,
    val awaitingMoveSelection: Boolean = false,
    val pendingDiceValue: Int = 0,
    val movableTokenIndices: List<Int> = emptyList(),
    // Smooth animation metadata synced across offline & online clients
    val lastMovedColor: String = "",
    val lastMovedTokenIndex: Int = -1,
    val lastFromSteps: Int = 0,
    val lastToSteps: Int = 0,
    val moveSequence: Int = 0
) {
    val layout: LudoBoardLayout
        get() = LudoBoardLayout.entries.firstOrNull { it.name == layoutName }
            ?: LudoBoardLayout.forPlayerCount(tokenSteps.size.coerceAtLeast(2))

    fun tokensFor(color: PlayerColor): List<Int> =
        tokenSteps[color.name] ?: listOf(0, 0, 0, 0)

    fun finishedCount(color: PlayerColor): Int =
        tokensFor(color).count { it == layout.homeSteps }

    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "tokenSteps" to tokenSteps,
        "layoutName" to layoutName,
        "consecutiveSixes" to consecutiveSixes,
        "awaitingMoveSelection" to awaitingMoveSelection,
        "pendingDiceValue" to pendingDiceValue,
        "movableTokenIndices" to movableTokenIndices,
        "lastMovedColor" to lastMovedColor,
        "lastMovedTokenIndex" to lastMovedTokenIndex,
        "lastFromSteps" to lastFromSteps,
        "lastToSteps" to lastToSteps,
        "moveSequence" to moveSequence
    )

    companion object {
        fun initialFor(players: List<PlayerInfo>): LudoBoardState {
            val layout = LudoBoardLayout.forPlayerCount(players.size)
            return LudoBoardState(
                tokenSteps = players.associate { it.color.name to listOf(0, 0, 0, 0) },
                layoutName = layout.name,
                consecutiveSixes = 0,
                awaitingMoveSelection = false,
                pendingDiceValue = 0,
                movableTokenIndices = emptyList(),
                lastMovedColor = "",
                lastMovedTokenIndex = -1,
                lastFromSteps = 0,
                lastToSteps = 0,
                moveSequence = 0
            )
        }

        fun fromFirestoreMap(map: Map<*, *>?, fallbackPlayerCount: Int = 4): LudoBoardState {
            if (map == null) {
                return LudoBoardState(layoutName = LudoBoardLayout.forPlayerCount(fallbackPlayerCount).name)
            }
            val rawSteps = map["tokenSteps"] as? Map<*, *>
            val parsedSteps = buildMap<String, List<Int>> {
                rawSteps?.forEach { (k, v) ->
                    val key = k as? String ?: return@forEach
                    val list = (v as? List<*>)?.map { (it as? Number)?.toInt() ?: 0 } ?: listOf(0, 0, 0, 0)
                    put(key, if (list.size == 4) list else (list + listOf(0, 0, 0, 0)).take(4))
                }
            }
            val movable = (map["movableTokenIndices"] as? List<*>)
                ?.mapNotNull { (it as? Number)?.toInt() } ?: emptyList()
            val resolvedLayout = (map["layoutName"] as? String)
                ?.takeIf { raw -> LudoBoardLayout.entries.any { it.name == raw } }
                ?: LudoBoardLayout.forPlayerCount(if (parsedSteps.isNotEmpty()) parsedSteps.size else fallbackPlayerCount).name
            return LudoBoardState(
                tokenSteps = parsedSteps,
                layoutName = resolvedLayout,
                consecutiveSixes = (map["consecutiveSixes"] as? Number)?.toInt() ?: 0,
                awaitingMoveSelection = map["awaitingMoveSelection"] as? Boolean ?: false,
                pendingDiceValue = (map["pendingDiceValue"] as? Number)?.toInt() ?: 0,
                movableTokenIndices = movable,
                lastMovedColor = map["lastMovedColor"] as? String ?: "",
                lastMovedTokenIndex = (map["lastMovedTokenIndex"] as? Number)?.toInt() ?: -1,
                lastFromSteps = (map["lastFromSteps"] as? Number)?.toInt() ?: 0,
                lastToSteps = (map["lastToSteps"] as? Number)?.toInt() ?: 0,
                moveSequence = (map["moveSequence"] as? Number)?.toInt() ?: 0
            )
        }
    }
}

enum class LudoEventType {
    DEPLOY,
    MOVE,
    CAPTURE,
    HOME,
    WIN,
    SKIP,
    TRIPLE_SIX_PENALTY,
    AWAIT_SELECTION
}

data class LudoTurnOutcome(
    val newState: LudoBoardState,
    val diceValue: Int,
    val nextTurnIndex: Int,
    val turnsDelta: Int,
    val roundsDelta: Int,
    val consumedTestRollKey: String?,
    val winnerPlayer: PlayerInfo?,
    val eventType: LudoEventType,
    val message: String,
    val extraTurnGranted: Boolean = false,
    val movedTokenIndex: Int = -1,
    val movedFromSteps: Int = 0,
    val movedToSteps: Int = 0
)

object LudoEngine {
    const val TOKENS_PER_PLAYER = 4
    const val HOME_STRETCH_LENGTH = 5

    // Backwards-compatible constants for circular layout checks
    const val ARMS = 6
    const val CELLS_PER_ARM = 13
    const val TOTAL_TRACK_CELLS = 78
    const val HOME_ENTRY_STEPS = 77
    const val HOME_STEPS = 83

    fun layoutFor(playerCount: Int): LudoBoardLayout =
        LudoBoardLayout.forPlayerCount(playerCount)

    fun startTrackIndex(seatIndex: Int, layout: LudoBoardLayout = LudoBoardLayout.CIRCULAR): Int {
        val safeSeat = seatIndex.coerceIn(0, layout.arms - 1)
        return when (layout) {
            LudoBoardLayout.SQUARE -> (safeSeat * layout.cellsPerArm) % layout.totalTrackCells
            LudoBoardLayout.CIRCULAR -> (safeSeat * layout.cellsPerArm + 8) % layout.totalTrackCells
        }
    }

    fun homeTipTrackIndex(seatIndex: Int, layout: LudoBoardLayout = LudoBoardLayout.CIRCULAR): Int {
        val safeSeat = seatIndex.coerceIn(0, layout.arms - 1)
        return when (layout) {
            LudoBoardLayout.SQUARE -> (startTrackIndex(safeSeat, layout) + layout.homeEntrySteps - 1) % layout.totalTrackCells
            LudoBoardLayout.CIRCULAR -> (safeSeat * layout.cellsPerArm + 6) % layout.totalTrackCells
        }
    }

    fun safeTrackIndices(layout: LudoBoardLayout = LudoBoardLayout.CIRCULAR): Set<Int> = buildSet {
        for (seat in 0 until layout.arms) {
            add(startTrackIndex(seat, layout))
            val secondary = when (layout) {
                LudoBoardLayout.SQUARE -> (seat * layout.cellsPerArm + 8) % layout.totalTrackCells
                LudoBoardLayout.CIRCULAR -> (seat * layout.cellsPerArm + 3) % layout.totalTrackCells
            }
            add(secondary)
        }
    }

    fun isSafeTrackIndex(trackIndex: Int, layout: LudoBoardLayout = LudoBoardLayout.CIRCULAR): Boolean =
        trackIndex in safeTrackIndices(layout)

    fun toGlobalTrackIndex(
        seatIndex: Int,
        steps: Int,
        layout: LudoBoardLayout = LudoBoardLayout.CIRCULAR
    ): Int? {
        if (steps !in 1..layout.homeEntrySteps) return null
        return (startTrackIndex(seatIndex, layout) + (steps - 1)) % layout.totalTrackCells
    }

    fun movableTokens(
        tokens: List<Int>,
        dice: Int,
        layout: LudoBoardLayout = LudoBoardLayout.CIRCULAR
    ): List<Int> {
        if (dice !in 1..6) return emptyList()
        return tokens.indices.filter { idx ->
            val current = tokens[idx]
            when {
                current == layout.homeSteps -> false
                current == 0 -> dice == 6
                else -> current + dice <= layout.homeSteps
            }
        }
    }

    fun rollDice(
        players: List<PlayerInfo>,
        currentTurnIndex: Int,
        state: LudoBoardState,
        pendingTestRolls: Map<String, Int>,
        random: Random = Random.Default
    ): LudoTurnOutcome {
        require(players.isNotEmpty()) { "Players list cannot be empty." }
        val layout = LudoBoardLayout.forPlayerCount(players.size)
        val active = players[currentTurnIndex]
        val forcedRoll = pendingTestRolls[active.color.name]?.takeIf { it in 1..6 }
        val dice = forcedRoll ?: (random.nextInt(6) + 1)
        val consumedKey = if (forcedRoll != null) active.color.name else null

        val newSixCount = if (dice == 6) state.consecutiveSixes + 1 else 0
        if (newSixCount >= 3) {
            val (nextIdx, roundDelta) = advanceTurn(players.size, currentTurnIndex)
            return LudoTurnOutcome(
                newState = state.copy(
                    layoutName = layout.name,
                    consecutiveSixes = 0,
                    awaitingMoveSelection = false,
                    pendingDiceValue = 0,
                    movableTokenIndices = emptyList(),
                    lastMovedTokenIndex = -1
                ),
                diceValue = dice,
                nextTurnIndex = nextIdx,
                turnsDelta = 1,
                roundsDelta = roundDelta,
                consumedTestRollKey = consumedKey,
                winnerPlayer = null,
                eventType = LudoEventType.TRIPLE_SIX_PENALTY,
                message = "${active.name} rolled three 6s in a row — turn skipped!"
            )
        }

        val tokens = state.tokensFor(active.color)
        val movable = movableTokens(tokens, dice, layout)

        if (movable.isEmpty()) {
            val (nextIdx, roundDelta) = advanceTurn(players.size, currentTurnIndex)
            return LudoTurnOutcome(
                newState = state.copy(
                    layoutName = layout.name,
                    consecutiveSixes = 0,
                    awaitingMoveSelection = false,
                    pendingDiceValue = 0,
                    movableTokenIndices = emptyList(),
                    lastMovedTokenIndex = -1
                ),
                diceValue = dice,
                nextTurnIndex = nextIdx,
                turnsDelta = 1,
                roundsDelta = roundDelta,
                consumedTestRollKey = consumedKey,
                winnerPlayer = null,
                eventType = LudoEventType.SKIP,
                message = "${active.name} rolled $dice — no valid move."
            )
        }

        val distinctPositions = movable.map { tokens[it] }.distinct()
        if (movable.size == 1 || distinctPositions.size == 1) {
            val outcome = applyTokenMove(
                players = players,
                currentTurnIndex = currentTurnIndex,
                state = state.copy(
                    layoutName = layout.name,
                    consecutiveSixes = newSixCount,
                    pendingDiceValue = dice,
                    movableTokenIndices = movable,
                    awaitingMoveSelection = false
                ),
                tokenIndex = movable.first(),
                dice = dice
            )
            return outcome.copy(consumedTestRollKey = consumedKey)
        }

        return LudoTurnOutcome(
            newState = state.copy(
                layoutName = layout.name,
                consecutiveSixes = newSixCount,
                awaitingMoveSelection = true,
                pendingDiceValue = dice,
                movableTokenIndices = movable,
                lastMovedTokenIndex = -1
            ),
            diceValue = dice,
            nextTurnIndex = currentTurnIndex,
            turnsDelta = 0,
            roundsDelta = 0,
            consumedTestRollKey = consumedKey,
            winnerPlayer = null,
            eventType = LudoEventType.AWAIT_SELECTION,
            message = "${active.name} rolled $dice — tap a glowing token."
        )
    }

    fun applyTokenMove(
        players: List<PlayerInfo>,
        currentTurnIndex: Int,
        state: LudoBoardState,
        tokenIndex: Int,
        dice: Int
    ): LudoTurnOutcome {
        val layout = LudoBoardLayout.forPlayerCount(players.size)
        val active = players[currentTurnIndex]
        val mutableMap = state.tokenSteps.toMutableMap()
        val ownTokens = state.tokensFor(active.color).toMutableList()

        val movable = movableTokens(ownTokens, dice, layout)
        require(tokenIndex in movable) { "Token $tokenIndex cannot move with roll $dice." }

        val prevSteps = ownTokens[tokenIndex]
        val nextSteps = if (prevSteps == 0) 1 else prevSteps + dice
        ownTokens[tokenIndex] = nextSteps
        mutableMap[active.color.name] = ownTokens.toList()

        var capturedSomeone = false
        val capturedNames = mutableListOf<String>()
        val targetGlobalIdx = toGlobalTrackIndex(active.seatIndex, nextSteps, layout)

        if (targetGlobalIdx != null && !isSafeTrackIndex(targetGlobalIdx, layout)) {
            for (opponent in players) {
                if (opponent.color == active.color) continue
                val oppTokens = (mutableMap[opponent.color.name] ?: listOf(0, 0, 0, 0)).toMutableList()
                val oppOnSquare = oppTokens.indices.filter {
                    toGlobalTrackIndex(opponent.seatIndex, oppTokens[it], layout) == targetGlobalIdx
                }
                if (oppOnSquare.size == 1) {
                    oppTokens[oppOnSquare.first()] = 0
                    mutableMap[opponent.color.name] = oppTokens.toList()
                    capturedSomeone = true
                    capturedNames.add(opponent.name)
                }
            }
        }

        val reachedHome = nextSteps == layout.homeSteps
        val allHome = ownTokens.all { it == layout.homeSteps }

        val extraTurn = !allHome && (dice == 6 || capturedSomeone || reachedHome)
        val (nextIdx, roundDelta) = if (extraTurn || allHome) {
            currentTurnIndex to 0
        } else {
            advanceTurn(players.size, currentTurnIndex)
        }

        val updatedState = state.copy(
            tokenSteps = mutableMap.toMap(),
            layoutName = layout.name,
            consecutiveSixes = if (extraTurn && dice == 6) state.consecutiveSixes else 0,
            awaitingMoveSelection = false,
            pendingDiceValue = 0,
            movableTokenIndices = emptyList(),
            lastMovedColor = active.color.name,
            lastMovedTokenIndex = tokenIndex,
            lastFromSteps = prevSteps,
            lastToSteps = nextSteps,
            moveSequence = state.moveSequence + 1
        )

        val (eventType, msg) = when {
            allHome -> LudoEventType.WIN to "${active.name} brought all 4 tokens Home and wins!"
            capturedSomeone -> LudoEventType.CAPTURE to "${active.name} captured ${capturedNames.joinToString()}! Bonus roll!"
            reachedHome -> LudoEventType.HOME to "${active.name} reached HOME! Bonus roll!"
            prevSteps == 0 -> LudoEventType.DEPLOY to "${active.name} entered the board on a 6! Bonus roll!"
            extraTurn -> LudoEventType.MOVE to "${active.name} moved $dice — bonus roll on 6!"
            else -> LudoEventType.MOVE to "${active.name} rolled $dice and moved forward."
        }

        return LudoTurnOutcome(
            newState = updatedState,
            diceValue = dice,
            nextTurnIndex = nextIdx,
            turnsDelta = if (allHome) 1 else if (extraTurn) 0 else 1,
            roundsDelta = roundDelta,
            consumedTestRollKey = null,
            winnerPlayer = if (allHome) active else null,
            eventType = eventType,
            message = msg,
            extraTurnGranted = extraTurn,
            movedTokenIndex = tokenIndex,
            movedFromSteps = prevSteps,
            movedToSteps = nextSteps
        )
    }

    private fun advanceTurn(playerCount: Int, currentTurnIndex: Int): Pair<Int, Int> {
        val next = (currentTurnIndex + 1) % playerCount
        val roundCompleted = if (next == 0) 1 else 0
        return next to roundCompleted
    }
}
