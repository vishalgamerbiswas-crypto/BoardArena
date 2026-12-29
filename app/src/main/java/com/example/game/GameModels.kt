package com.example.game

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.TokenBlue
import com.example.ui.theme.TokenGreen
import com.example.ui.theme.TokenIndigo
import com.example.ui.theme.TokenLime
import com.example.ui.theme.TokenOrange
import com.example.ui.theme.TokenPink
import com.example.ui.theme.TokenPurple
import com.example.ui.theme.TokenRed
import com.example.ui.theme.TokenTeal
import com.example.ui.theme.TokenYellow
import java.security.MessageDigest

enum class GameType(val displayName: String, val minPlayers: Int, val maxPlayers: Int) {
    LUDO("Ludo", 2, 6),
    SNAKES_LADDERS("Snakes & Ladders", 2, 10);

    companion object {
        fun fromRaw(raw: String?): GameType =
            entries.firstOrNull { it.name == raw } ?: LUDO
    }
}

enum class GameMode {
    OFFLINE,
    ONLINE
}

enum class RoomStatus {
    WAITING,
    PLAYING,
    FINISHED;

    companion object {
        fun fromRaw(raw: String?): RoomStatus =
            entries.firstOrNull { it.name == raw } ?: WAITING
    }
}

enum class PlayerColor(
    val displayName: String,
    val color: Color,
    val containerColor: Color,
    val onColor: Color
) {
    RED("Red", TokenRed, Color(0xFFFFE4E6), Color.White),
    BLUE("Blue", TokenBlue, Color(0xFFDBEAFE), Color.White),
    GREEN("Green", TokenGreen, Color(0xFFDCFCE7), Color.White),
    YELLOW("Yellow", TokenYellow, Color(0xFFFEF9C3), Color(0xFF2B2000)),
    PURPLE("Purple", TokenPurple, Color(0xFFF3E8FF), Color.White),
    TEAL("Teal", TokenTeal, Color(0xFFCCFBF1), Color.White),
    ORANGE("Orange", TokenOrange, Color(0xFFFFEDD5), Color.White),
    PINK("Pink", TokenPink, Color(0xFFFCE7F3), Color.White),
    INDIGO("Indigo", TokenIndigo, Color(0xFFE0E7FF), Color.White),
    LIME("Lime", TokenLime, Color(0xFFECFCCB), Color(0xFF1D2D00));

    companion object {
        val LUDO_PALETTE: List<PlayerColor> = listOf(RED, BLUE, GREEN, YELLOW, PURPLE, TEAL)
        val SNAKES_PALETTE: List<PlayerColor> = entries.toList()

        fun paletteFor(gameType: GameType): List<PlayerColor> =
            if (gameType == GameType.LUDO) LUDO_PALETTE else SNAKES_PALETTE

        fun fromRaw(raw: String?): PlayerColor =
            entries.firstOrNull { it.name == raw } ?: RED
    }
}

data class PlayerInfo(
    val uid: String = "",
    val name: String = "",
    val color: PlayerColor = PlayerColor.RED,
    val seatIndex: Int = 0,
    val online: Boolean = true
) {
    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "uid" to uid,
        "name" to name.take(40),
        "color" to color.name,
        "seatIndex" to seatIndex,
        "isBot" to false
    )

    companion object {
        fun fromMap(map: Map<*, *>): PlayerInfo = PlayerInfo(
            uid = map["uid"] as? String ?: "",
            name = map["name"] as? String ?: "Player",
            color = PlayerColor.fromRaw(map["color"] as? String),
            seatIndex = (map["seatIndex"] as? Number)?.toInt() ?: 0,
            online = true
        )
    }
}

/**
 * Local Admin Panel password configuration.
 * Matches the permanent required password without exposing it in any UI text.
 * Note: For online rooms, Firestore rules independently restrict testing controls
 * to the authenticated room host inside Custom/Test rooms.
 */
object AdminConfig {
    private val EXPECTED_PASS_BYTES: ByteArray = "vis90922".encodeToByteArray()

    fun verifyPassword(input: String): Boolean {
        val candidate = input.trim().encodeToByteArray()
        return MessageDigest.isEqual(candidate, EXPECTED_PASS_BYTES)
    }
}

data class RoomSnapshot(
    val referenceCode: String = "",
    val hostUid: String = "",
    val gameType: GameType = GameType.LUDO,
    val maxPlayers: Int = 4,
    val status: RoomStatus = RoomStatus.WAITING,
    val adminTestEnabled: Boolean = false,
    val extraRollOnSix: Boolean = true,
    val memberUids: List<String> = emptyList(),
    val connectedUids: List<String> = emptyList(),
    val players: List<PlayerInfo> = emptyList(),
    val ludoState: LudoBoardState? = null,
    val snakesState: SnakesBoardState? = null,
    val currentTurnIndex: Int = 0,
    val lastDice: Int = 0,
    val lastDiceRollerUid: String = "",
    val turnNonce: Long = 0L,
    val completedTurns: Int = 0,
    val completedRounds: Int = 0,
    val matchNumber: Int = 1,
    val pendingTestRolls: Map<String, Int> = emptyMap(),
    val winnerUid: String = "",
    val winnerName: String = "",
    val lastActionLog: String = ""
) {
    val activePlayer: PlayerInfo?
        get() = players.getOrNull(currentTurnIndex)

    fun isPlayerConnected(uid: String): Boolean = connectedUids.contains(uid)
}

enum class AppScreen {
    HOME,
    OFFLINE_SETUP,
    ONLINE_ENTRY,
    ONLINE_LOBBY,
    GAMEPLAY
}

data class LeaderboardEntry(
    val rank: Int,
    val player: PlayerInfo,
    val progressLabel: String,
    val isWinner: Boolean,
    val sortScore: Int
)

object MatchStandings {
    /**
     * Computes real match standings from actual gameplay progress with zero fake/hardcoded entries.
     * - 1st place is always the actual match winner (if established).
     * - Remaining players are ordered strictly by real in-game progress:
     *   - Ludo: finished tokens count (desc), then total token steps (desc).
     *   - Snakes & Ladders: current board square (desc).
     * Supports any player count (2–6 Ludo, 2–10 Snakes & Ladders).
     */
    fun compute(
        gameType: GameType,
        players: List<PlayerInfo>,
        winnerUid: String,
        winnerName: String,
        ludoState: LudoBoardState?,
        snakesState: SnakesBoardState?
    ): List<LeaderboardEntry> {
        if (players.isEmpty()) return emptyList()
        val winner = resolveWinner(players, winnerUid, winnerName)

        data class Scored(val player: PlayerInfo, val primary: Int, val secondary: Int, val label: String, val isWin: Boolean)

        val scored = players.map { p ->
            val isWin = winner != null && p.uid == winner.uid && p.color == winner.color
            if (gameType == GameType.LUDO) {
                val tokens = ludoState?.tokensFor(p.color) ?: listOf(0, 0, 0, 0)
                val homeCount = ludoState?.finishedCount(p.color) ?: 0
                val totalSteps = tokens.sum()
                val label = if (isWin || homeCount >= 4) {
                    "All 4 Home"
                } else {
                    "$homeCount/4 Home • $totalSteps steps"
                }
                Scored(p, primary = homeCount, secondary = totalSteps, label = label, isWin = isWin)
            } else {
                val sq = snakesState?.positionFor(p.color) ?: 0
                val label = if (isWin || sq >= SnakesEngine.BOARD_SIZE) {
                    "Reached 100"
                } else if (sq == 0) {
                    "Start"
                } else {
                    "Square $sq"
                }
                Scored(p, primary = sq, secondary = 0, label = label, isWin = isWin)
            }
        }

        val sorted = scored.sortedWith(
            compareByDescending<Scored> { if (it.isWin) 1 else 0 }
                .thenByDescending { it.primary }
                .thenByDescending { it.secondary }
                .thenBy { it.player.seatIndex }
        )

        return sorted.mapIndexed { index, item ->
            LeaderboardEntry(
                rank = index + 1,
                player = item.player,
                progressLabel = item.label,
                isWinner = item.isWin,
                sortScore = item.primary * 1000 + item.secondary
            )
        }
    }

    fun resolveWinner(
        players: List<PlayerInfo>,
        winnerUid: String,
        winnerName: String
    ): PlayerInfo? {
        if (winnerUid.isNotBlank()) {
            players.firstOrNull { it.uid == winnerUid }?.let { return it }
        }
        if (winnerName.isNotBlank()) {
            players.firstOrNull { it.name.equals(winnerName, ignoreCase = true) }?.let { return it }
        }
        return null
    }
}

