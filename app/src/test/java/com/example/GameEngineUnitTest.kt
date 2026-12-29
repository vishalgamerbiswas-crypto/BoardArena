package com.example

import com.example.data.RoomRepository
import com.example.game.AdminConfig
import com.example.game.ColorAssigner
import com.example.game.GameType
import com.example.game.LudoBoardLayout
import com.example.game.LudoBoardState
import com.example.game.LudoEngine
import com.example.game.LudoEventType
import com.example.game.MatchStandings
import com.example.game.PlayerColor
import com.example.game.PlayerInfo
import com.example.game.SnakesBoardState
import com.example.game.SnakesEngine
import com.example.game.SnakesEventType
import com.example.ui.components.isDiceOnLeftForPlayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameEngineUnitTest {

    @Test
    fun `color assigner produces unique colors for all Ludo capacities 2 to 6`() {
        for (count in 2..6) {
            val colors = ColorAssigner.assignAllColors(GameType.LUDO, count)
            assertEquals(count, colors.size)
            assertEquals("Duplicate color detected for $count players", count, colors.toSet().size)
            val seats = ColorAssigner.seatsForCapacity(GameType.LUDO, count)
            assertEquals(count, seats.size)
            assertEquals(count, seats.toSet().size)
        }
    }

    @Test
    fun `color assigner produces unique colors for all Snakes capacities 2 to 10`() {
        for (count in 2..10) {
            val colors = ColorAssigner.assignAllColors(GameType.SNAKES_LADDERS, count)
            assertEquals(count, colors.size)
            assertEquals(count, colors.toSet().size)
        }
    }

    @Test
    fun `incremental color assignment removes used colors`() {
        val assigned = mutableListOf(PlayerColor.RED)
        val remaining = ColorAssigner.availableColors(GameType.LUDO, assigned)
        assertFalse(remaining.contains(PlayerColor.RED))
        assertEquals(5, remaining.size)
        val next = ColorAssigner.assignNextColor(GameType.LUDO, assigned)
        assertNotEquals(PlayerColor.RED, next)
    }

    @Test
    fun `ludo requires 6 to deploy from yard and consumes pending test roll`() {
        val players = listOf(
            PlayerInfo("u1", "Alice", PlayerColor.RED, seatIndex = 0),
            PlayerInfo("u2", "Bob", PlayerColor.BLUE, seatIndex = 3)
        )
        val state = LudoBoardState.initialFor(players)

        val skipOutcome = LudoEngine.rollDice(
            players = players,
            currentTurnIndex = 0,
            state = state,
            pendingTestRolls = mapOf(PlayerColor.RED.name to 4)
        )
        assertEquals(4, skipOutcome.diceValue)
        assertEquals(LudoEventType.SKIP, skipOutcome.eventType)
        assertEquals(1, skipOutcome.nextTurnIndex)
        assertEquals(PlayerColor.RED.name, skipOutcome.consumedTestRollKey)

        val deployOutcome = LudoEngine.rollDice(
            players = players,
            currentTurnIndex = 0,
            state = state,
            pendingTestRolls = mapOf(PlayerColor.RED.name to 6)
        )
        assertEquals(6, deployOutcome.diceValue)
        assertEquals(LudoEventType.DEPLOY, deployOutcome.eventType)
        assertEquals(1, deployOutcome.newState.tokensFor(PlayerColor.RED)[0])
        assertTrue(deployOutcome.extraTurnGranted)
        assertEquals(0, deployOutcome.nextTurnIndex)
    }

    @Test
    fun `dynamic ludo layout selects square for 2 to 4 players and circular for 5 to 6 players`() {
        for (count in 2..4) {
            val colors = ColorAssigner.assignAllColors(GameType.LUDO, count)
            val players = colors.mapIndexed { idx, c -> PlayerInfo("u$idx", "P${idx + 1}", c, idx) }
            val balanced = ColorAssigner.assignBalancedSeats(GameType.LUDO, players)
            val state = LudoBoardState.initialFor(balanced)
            assertEquals("Expected SQUARE for $count players", LudoBoardLayout.SQUARE, state.layout)
            assertEquals(4, state.layout.arms)
            assertEquals(52, state.layout.totalTrackCells)
            assertEquals(57, state.layout.homeSteps)
            assertTrue(balanced.all { it.seatIndex in 0..3 })
            assertEquals(count, balanced.map { it.seatIndex }.toSet().size)
        }
        // Verify 2-player square places players diagonally opposite
        assertEquals(listOf(0, 2), ColorAssigner.seatsForCapacity(GameType.LUDO, 2))

        for (count in 5..6) {
            val colors = ColorAssigner.assignAllColors(GameType.LUDO, count)
            val players = colors.mapIndexed { idx, c -> PlayerInfo("u$idx", "P${idx + 1}", c, idx) }
            val balanced = ColorAssigner.assignBalancedSeats(GameType.LUDO, players)
            val state = LudoBoardState.initialFor(balanced)
            assertEquals("Expected CIRCULAR for $count players", LudoBoardLayout.CIRCULAR, state.layout)
            assertEquals(6, state.layout.arms)
            assertEquals(78, state.layout.totalTrackCells)
            assertEquals(83, state.layout.homeSteps)
            assertTrue(balanced.all { it.seatIndex in 0..5 })
            assertEquals(count, balanced.map { it.seatIndex }.toSet().size)
        }
    }

    @Test
    fun `ludo capture sends opponent home on both square and circular layouts`() {
        // SQUARE layout (2 players, opposite corners 0 and 2)
        val sq1 = PlayerInfo("u1", "Alice", PlayerColor.RED, seatIndex = 0)
        val sq2 = PlayerInfo("u2", "Bob", PlayerColor.BLUE, seatIndex = 2)
        val sqPlayers = listOf(sq1, sq2)
        val sqLayout = LudoBoardLayout.SQUARE

        val sqP2Steps = 10
        val sqTargetGlobal = LudoEngine.toGlobalTrackIndex(sq2.seatIndex, sqP2Steps, sqLayout)!!
        assertFalse(LudoEngine.isSafeTrackIndex(sqTargetGlobal, sqLayout))
        val sqP1Start = LudoEngine.startTrackIndex(sq1.seatIndex, sqLayout)
        val sqP1TargetSteps = ((sqTargetGlobal - sqP1Start + sqLayout.totalTrackCells) % sqLayout.totalTrackCells) + 1
        val sqState = LudoBoardState(
            tokenSteps = mapOf(
                sq1.color.name to listOf(sqP1TargetSteps - 3, 0, 0, 0),
                sq2.color.name to listOf(sqP2Steps, 0, 0, 0)
            ),
            layoutName = sqLayout.name
        )
        val sqOutcome = LudoEngine.applyTokenMove(sqPlayers, 0, sqState, tokenIndex = 0, dice = 3)
        assertEquals(LudoEventType.CAPTURE, sqOutcome.eventType)
        assertEquals(0, sqOutcome.newState.tokensFor(sq2.color)[0])
        assertTrue(sqOutcome.extraTurnGranted)
        assertEquals(1, sqOutcome.newState.moveSequence)
        assertEquals(0, sqOutcome.newState.lastMovedTokenIndex)
        assertEquals(sqP1TargetSteps, sqOutcome.newState.lastToSteps)

        // Safe zone protects opponent token on square board
        val safeGlobal = LudoEngine.startTrackIndex(sq2.seatIndex, sqLayout)
        assertTrue(LudoEngine.isSafeTrackIndex(safeGlobal, sqLayout))
        val sqP1BeforeSafe = ((safeGlobal - sqP1Start + sqLayout.totalTrackCells) % sqLayout.totalTrackCells) + 1 - 2
        val safeState = LudoBoardState(
            tokenSteps = mapOf(
                sq1.color.name to listOf(sqP1BeforeSafe, 0, 0, 0),
                sq2.color.name to listOf(1, 0, 0, 0)
            ),
            layoutName = sqLayout.name
        )
        val safeOutcome = LudoEngine.applyTokenMove(sqPlayers, 0, safeState, tokenIndex = 0, dice = 2)
        assertEquals(LudoEventType.MOVE, safeOutcome.eventType)
        assertEquals(1, safeOutcome.newState.tokensFor(sq2.color)[0])

        // CIRCULAR layout (5 players, radial seats 0..4)
        val circColors = ColorAssigner.assignAllColors(GameType.LUDO, 5)
        val circPlayers = circColors.mapIndexed { idx, c -> PlayerInfo("c$idx", "C${idx + 1}", c, idx) }
        val circLayout = LudoBoardLayout.CIRCULAR
        val c1 = circPlayers[0]
        val c2 = circPlayers[2]
        val c2Steps = 10
        val cTarget = LudoEngine.toGlobalTrackIndex(c2.seatIndex, c2Steps, circLayout)!!
        assertFalse(LudoEngine.isSafeTrackIndex(cTarget, circLayout))
        val c1Start = LudoEngine.startTrackIndex(c1.seatIndex, circLayout)
        val c1TargetSteps = ((cTarget - c1Start + circLayout.totalTrackCells) % circLayout.totalTrackCells) + 1
        val circState = LudoBoardState.initialFor(circPlayers).copy(
            tokenSteps = circPlayers.associate { p ->
                when (p.color) {
                    c1.color -> p.color.name to listOf(c1TargetSteps - 4, 0, 0, 0)
                    c2.color -> p.color.name to listOf(c2Steps, 0, 0, 0)
                    else -> p.color.name to listOf(0, 0, 0, 0)
                }
            }
        )
        val circOutcome = LudoEngine.applyTokenMove(circPlayers, 0, circState, tokenIndex = 0, dice = 4)
        assertEquals(LudoEventType.CAPTURE, circOutcome.eventType)
        assertEquals(0, circOutcome.newState.tokensFor(c2.color)[0])
        assertTrue(circOutcome.extraTurnGranted)
        assertEquals(circLayout, circOutcome.newState.layout)
    }

    @Test
    fun `ludo win triggers when all 4 tokens reach home on both square and circular layouts`() {
        // Square 4-player win (homeSteps = 57)
        val sqPlayers = listOf(
            PlayerInfo("u1", "Alice", PlayerColor.RED, seatIndex = 0),
            PlayerInfo("u2", "Bob", PlayerColor.BLUE, seatIndex = 1),
            PlayerInfo("u3", "Cara", PlayerColor.GREEN, seatIndex = 2),
            PlayerInfo("u4", "Dan", PlayerColor.YELLOW, seatIndex = 3)
        )
        val sqState = LudoBoardState(
            tokenSteps = mapOf(
                sqPlayers[0].color.name to listOf(57, 57, 57, 54),
                sqPlayers[1].color.name to listOf(10, 0, 0, 0),
                sqPlayers[2].color.name to listOf(0, 0, 0, 0),
                sqPlayers[3].color.name to listOf(0, 0, 0, 0)
            ),
            layoutName = LudoBoardLayout.SQUARE.name
        )
        val sqWin = LudoEngine.applyTokenMove(sqPlayers, 0, sqState, tokenIndex = 3, dice = 3)
        assertEquals(LudoEventType.WIN, sqWin.eventType)
        assertEquals(sqPlayers[0], sqWin.winnerPlayer)
        assertEquals(4, sqWin.newState.finishedCount(sqPlayers[0].color))

        // Circular 6-player win (homeSteps = 83)
        val circPlayers = PlayerColor.paletteFor(GameType.LUDO).mapIndexed { idx, color ->
            PlayerInfo("p$idx", "P${idx + 1}", color, seatIndex = idx)
        }
        val circState = LudoBoardState(
            tokenSteps = circPlayers.associateIndexedCompat { idx, p ->
                p.color.name to if (idx == 0) listOf(83, 83, 83, 80) else listOf(5, 0, 0, 0)
            },
            layoutName = LudoBoardLayout.CIRCULAR.name
        )
        val circWin = LudoEngine.applyTokenMove(circPlayers, 0, circState, tokenIndex = 3, dice = 3)
        assertEquals(LudoEventType.WIN, circWin.eventType)
        assertEquals(circPlayers[0], circWin.winnerPlayer)
        assertEquals(4, circWin.newState.finishedCount(circPlayers[0].color))
    }

    private fun <T, K, V> List<T>.associateIndexedCompat(transform: (Int, T) -> Pair<K, V>): Map<K, V> =
        buildMap {
            this@associateIndexedCompat.forEachIndexed { index, item ->
                val pair = transform(index, item)
                put(pair.first, pair.second)
            }
        }

    @Test
    fun `firestore roundtrip preserves ludo layout and animation metadata`() {
        val players = listOf(
            PlayerInfo("u1", "Alice", PlayerColor.RED, seatIndex = 0),
            PlayerInfo("u2", "Bob", PlayerColor.BLUE, seatIndex = 1),
            PlayerInfo("u3", "Cara", PlayerColor.GREEN, seatIndex = 2)
        )
        val state = LudoBoardState.initialFor(players)
        val moved = LudoEngine.rollDice(players, 0, state, mapOf(PlayerColor.RED.name to 6)).newState
        val restored = LudoBoardState.fromFirestoreMap(moved.toFirestoreMap(), players.size)
        assertEquals(LudoBoardLayout.SQUARE, restored.layout)
        assertEquals(moved.moveSequence, restored.moveSequence)
        assertEquals(moved.lastMovedColor, restored.lastMovedColor)
        assertEquals(moved.lastMovedTokenIndex, restored.lastMovedTokenIndex)
        assertEquals(moved.lastFromSteps, restored.lastFromSteps)
        assertEquals(moved.lastToSteps, restored.lastToSteps)
    }

    @Test
    fun `ludo triple six forfeits extra turn`() {
        val players = listOf(
            PlayerInfo("u1", "Alice", PlayerColor.RED, seatIndex = 0),
            PlayerInfo("u2", "Bob", PlayerColor.BLUE, seatIndex = 3)
        )
        val state = LudoBoardState.initialFor(players).copy(consecutiveSixes = 2)
        val outcome = LudoEngine.rollDice(
            players = players,
            currentTurnIndex = 0,
            state = state,
            pendingTestRolls = mapOf(PlayerColor.RED.name to 6)
        )
        assertEquals(LudoEventType.TRIPLE_SIX_PENALTY, outcome.eventType)
        assertEquals(1, outcome.nextTurnIndex)
        assertEquals(0, outcome.newState.consecutiveSixes)
    }

    @Test
    fun `snakes and ladders climbs ladder, slides snake, handles overshoot, and detects win`() {
        val p1 = PlayerInfo("u1", "Alice", PlayerColor.RED, seatIndex = 0)
        val p2 = PlayerInfo("u2", "Bob", PlayerColor.BLUE, seatIndex = 1)
        val players = listOf(p1, p2)

        // Ladder: 0 + 3 -> 3 climbs to 22
        val ladderOut = SnakesEngine.rollAndMove(
            players = players,
            currentTurnIndex = 0,
            state = SnakesBoardState.initialFor(players),
            pendingTestRolls = mapOf(p1.color.name to 3)
        )
        assertEquals(SnakesEventType.LADDER, ladderOut.eventType)
        assertEquals(22, ladderOut.finalSquare)
        assertEquals(1, ladderOut.nextTurnIndex)
        assertEquals(p1.color.name, ladderOut.consumedTestRollKey)

        // Snake: 22 + 3 -> 25 slides down to 5
        val snakeOut = SnakesEngine.rollAndMove(
            players = players,
            currentTurnIndex = 0,
            state = SnakesBoardState(positions = mapOf(p1.color.name to 22, p2.color.name to 10)),
            pendingTestRolls = mapOf(p1.color.name to 3)
        )
        assertEquals(SnakesEventType.SNAKE, snakeOut.eventType)
        assertEquals(5, snakeOut.finalSquare)

        // Overshoot: 98 + 4 > 100 stays at 98
        val overOut = SnakesEngine.rollAndMove(
            players = players,
            currentTurnIndex = 0,
            state = SnakesBoardState(positions = mapOf(p1.color.name to 98, p2.color.name to 50)),
            pendingTestRolls = mapOf(p1.color.name to 4)
        )
        assertEquals(SnakesEventType.OVERSHOOT, overOut.eventType)
        assertEquals(98, overOut.finalSquare)
        assertNull(overOut.winnerPlayer)

        // Exact 100 wins
        val winOut = SnakesEngine.rollAndMove(
            players = players,
            currentTurnIndex = 0,
            state = SnakesBoardState(positions = mapOf(p1.color.name to 96, p2.color.name to 50)),
            pendingTestRolls = mapOf(p1.color.name to 4)
        )
        assertEquals(SnakesEventType.WIN, winOut.eventType)
        assertEquals(100, winOut.finalSquare)
        assertEquals(p1, winOut.winnerPlayer)
    }

    @Test
    fun `snakes serpentine grid maps 1 to bottom left and 100 to top left`() {
        assertEquals(0 to 0, SnakesEngine.squareToGrid(1))
        assertEquals(9 to 0, SnakesEngine.squareToGrid(10))
        assertEquals(9 to 1, SnakesEngine.squareToGrid(11))
        assertEquals(0 to 1, SnakesEngine.squareToGrid(20))
        assertEquals(0 to 9, SnakesEngine.squareToGrid(100))
    }

    @Test
    fun `snakes supports 10 players round completion tracking`() {
        val colors = ColorAssigner.assignAllColors(GameType.SNAKES_LADDERS, 10)
        val players = colors.mapIndexed { idx, c -> PlayerInfo("u$idx", "P${idx + 1}", c, idx) }
        var state = SnakesBoardState.initialFor(players)
        var turn = 0
        var rounds = 0
        repeat(10) {
            val out = SnakesEngine.rollAndMove(
                players = players,
                currentTurnIndex = turn,
                state = state,
                pendingTestRolls = mapOf(players[turn].color.name to 2)
            )
            state = out.newState
            turn = out.nextTurnIndex
            rounds += out.roundsDelta
        }
        assertEquals(0, turn)
        assertEquals(1, rounds)
    }

    @Test
    fun `admin password verification enforces exact password`() {
        assertTrue(AdminConfig.verifyPassword("vis90922"))
        assertFalse(AdminConfig.verifyPassword("VIS90922"))
        assertFalse(AdminConfig.verifyPassword("vis9092"))
        assertFalse(AdminConfig.verifyPassword("admin"))
        assertFalse(AdminConfig.verifyPassword(""))
    }

    @Test
    fun `room reference code generation and validation`() {
        val code = RoomRepository.generateRoomCode()
        assertEquals(6, code.length)
        assertTrue(RoomRepository.isValidCode(code))
        assertEquals("A3K9P2", RoomRepository.normalizeCode("a3k-9p2"))
        assertFalse(RoomRepository.isValidCode("AB12"))
    }

    @Test
    fun `match standings adapt dynamically to player count and rank by real gameplay progress`() {
        // 2-player Ludo: only 2 entries, Blue wins (actual winner color preserved)
        val pRed = PlayerInfo("u1", "Maya", PlayerColor.RED, seatIndex = 0)
        val pBlue = PlayerInfo("u2", "Liam", PlayerColor.BLUE, seatIndex = 2)
        val twoState = LudoBoardState(
            tokenSteps = mapOf(
                PlayerColor.RED.name to listOf(57, 20, 0, 0),
                PlayerColor.BLUE.name to listOf(57, 57, 57, 57)
            ),
            layoutName = com.example.game.LudoBoardLayout.SQUARE.name
        )
        val twoStandings = MatchStandings.compute(
            gameType = GameType.LUDO,
            players = listOf(pRed, pBlue),
            winnerUid = pBlue.uid,
            winnerName = pBlue.name,
            ludoState = twoState,
            snakesState = null
        )
        assertEquals(2, twoStandings.size)
        assertEquals(1, twoStandings[0].rank)
        assertEquals(pBlue, twoStandings[0].player)
        assertEquals(PlayerColor.BLUE, twoStandings[0].player.color)
        assertTrue(twoStandings[0].isWinner)
        assertEquals(2, twoStandings[1].rank)
        assertEquals(pRed, twoStandings[1].player)
        assertFalse(twoStandings[1].isWinner)

        // 10-player Snakes & Ladders: exact square ordering, no fake entries
        val snakesColors = ColorAssigner.assignAllColors(GameType.SNAKES_LADDERS, 10)
        val snakesPlayers = snakesColors.mapIndexed { idx, c -> PlayerInfo("s$idx", "P${idx + 1}", c, idx) }
        val positions = snakesPlayers.mapIndexed { idx, p ->
            p.color.name to when (idx) {
                7 -> 100 // Winner
                3 -> 91  // 2nd
                1 -> 74  // 3rd
                else -> idx * 5
            }
        }.toMap()
        val snakesStandings = MatchStandings.compute(
            gameType = GameType.SNAKES_LADDERS,
            players = snakesPlayers,
            winnerUid = snakesPlayers[7].uid,
            winnerName = snakesPlayers[7].name,
            ludoState = null,
            snakesState = SnakesBoardState(positions = positions)
        )
        assertEquals(10, snakesStandings.size)
        assertEquals(snakesPlayers[7], snakesStandings[0].player)
        assertEquals(1, snakesStandings[0].rank)
        assertEquals(snakesPlayers[3], snakesStandings[1].player)
        assertEquals(2, snakesStandings[1].rank)
        assertEquals(snakesPlayers[1], snakesStandings[2].player)
        assertEquals(3, snakesStandings[2].rank)
        assertEquals("Reached 100", snakesStandings[0].progressLabel)
        assertEquals("Square 91", snakesStandings[1].progressLabel)
        assertEquals("Square 74", snakesStandings[2].progressLabel)
    }

    @Test
    fun `dynamic dice placement matches active player side on square circular and snakes boards`() {
        val seat0 = PlayerInfo("u0", "A", PlayerColor.RED, seatIndex = 0)
        val seat1 = PlayerInfo("u1", "B", PlayerColor.BLUE, seatIndex = 1)
        val seat2 = PlayerInfo("u2", "C", PlayerColor.GREEN, seatIndex = 2)
        val seat3 = PlayerInfo("u3", "D", PlayerColor.YELLOW, seatIndex = 3)

        // Square Ludo: left corners -> left, right corners -> right
        assertTrue(isDiceOnLeftForPlayer(GameType.LUDO, 4, 0, seat0))
        assertFalse(isDiceOnLeftForPlayer(GameType.LUDO, 4, 1, seat1))
        assertFalse(isDiceOnLeftForPlayer(GameType.LUDO, 4, 2, seat2))
        assertTrue(isDiceOnLeftForPlayer(GameType.LUDO, 4, 3, seat3))

        // Circular Ludo 6p: seats 2,3,4 on left half, 0,1,5 on right half
        assertFalse(isDiceOnLeftForPlayer(GameType.LUDO, 6, 0, seat0))
        assertTrue(isDiceOnLeftForPlayer(GameType.LUDO, 6, 3, seat3))

        // Snakes & Ladders alternates cleanly between sides
        assertTrue(isDiceOnLeftForPlayer(GameType.SNAKES_LADDERS, 4, 0, seat0))
        assertFalse(isDiceOnLeftForPlayer(GameType.SNAKES_LADDERS, 4, 1, seat1))
    }
}
