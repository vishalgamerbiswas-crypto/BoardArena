package com.example.data

import android.content.Context
import com.example.R
import com.example.game.ColorAssigner
import com.example.game.GameType
import com.example.game.LudoBoardState
import com.example.game.PlayerColor
import com.example.game.PlayerInfo
import com.example.game.RoomSnapshot
import com.example.game.RoomStatus
import com.example.game.SnakesBoardState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.random.Random

class RoomRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google before using online multiplayer.")

    private fun roomsCollection() = db.collection("rooms")

    private fun parseRoomSnapshot(doc: DocumentSnapshot): RoomSnapshot? {
        if (!doc.exists()) return null
        val data = doc.data ?: return null
        val gameType = GameType.fromRaw(data["gameType"] as? String)
        val rawPlayers = (data["players"] as? List<*>)?.mapNotNull { it as? Map<*, *> } ?: emptyList()
        val connectedUids = (data["connectedUids"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
        val memberUids = (data["memberUids"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
        val players = rawPlayers.map { raw ->
            val p = PlayerInfo.fromMap(raw)
            p.copy(online = connectedUids.contains(p.uid))
        }
        val gameStateMap = data["gameState"] as? Map<*, *>
        val rawPending = data["pendingTestRolls"] as? Map<*, *>
        val pendingTestRolls = buildMap<String, Int> {
            rawPending?.forEach { (k, v) ->
                val key = k as? String ?: return@forEach
                val value = (v as? Number)?.toInt() ?: return@forEach
                if (value in 1..6) put(key, value)
            }
        }
        return RoomSnapshot(
            referenceCode = (data["referenceCode"] as? String) ?: doc.id,
            hostUid = data["hostUid"] as? String ?: "",
            gameType = gameType,
            maxPlayers = (data["maxPlayers"] as? Number)?.toInt() ?: gameType.maxPlayers,
            status = RoomStatus.fromRaw(data["status"] as? String),
            adminTestEnabled = data["adminTestEnabled"] as? Boolean ?: false,
            extraRollOnSix = data["extraRollOnSix"] as? Boolean ?: true,
            memberUids = memberUids,
            connectedUids = connectedUids,
            players = players,
            ludoState = if (gameType == GameType.LUDO) LudoBoardState.fromFirestoreMap(gameStateMap, players.size) else null,
            snakesState = if (gameType == GameType.SNAKES_LADDERS) SnakesBoardState.fromFirestoreMap(gameStateMap) else null,
            currentTurnIndex = (data["currentTurnIndex"] as? Number)?.toInt() ?: 0,
            lastDice = (data["lastDice"] as? Number)?.toInt() ?: 0,
            lastDiceRollerUid = data["lastDiceRollerUid"] as? String ?: "",
            turnNonce = (data["turnNonce"] as? Number)?.toLong() ?: 0L,
            completedTurns = (data["completedTurns"] as? Number)?.toInt() ?: 0,
            completedRounds = (data["completedRounds"] as? Number)?.toInt() ?: 0,
            matchNumber = (data["matchNumber"] as? Number)?.toInt() ?: 1,
            pendingTestRolls = pendingTestRolls,
            winnerUid = data["winnerUid"] as? String ?: "",
            winnerName = data["winnerName"] as? String ?: "",
            lastActionLog = data["lastActionLog"] as? String ?: ""
        )
    }

    fun observeMyRooms(): Flow<List<RoomSnapshot>> = flow {
        val uid = requireUserId()
        emitAll(
            roomsCollection()
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { parseRoomSnapshot(it) }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val ex = fsErr ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, "rooms")
                    }
                    throw error
                }
        )
    }

    fun observeRoom(roomCode: String): Flow<RoomSnapshot?> = flow {
        val uid = requireUserId()
        val normalized = normalizeCode(roomCode)
        require(isValidCode(normalized)) { "Reference code must be 6 letters or numbers." }
        emitAll(
            roomsCollection().document(normalized)
                .snapshots()
                .map { snapshot -> parseRoomSnapshot(snapshot) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val ex = fsErr ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.GET, "rooms/$normalized")
                    }
                    throw error
                }
        )
    }

    suspend fun createRoom(
        gameType: GameType,
        maxPlayers: Int,
        hostDisplayName: String,
        adminTestEnabled: Boolean,
        extraRollOnSix: Boolean
    ): Result<RoomSnapshot> {
        var path = "rooms"
        return try {
            val uid = requireUserId()
            val clampedMax = maxPlayers.coerceIn(gameType.minPlayers, gameType.maxPlayers)
            val safeName = hostDisplayName.trim().ifBlank { "Host" }.take(30)

            var chosenCode = generateRoomCode()
            repeat(5) {
                val exists = roomsCollection().document(chosenCode).get().await().exists()
                if (!exists) return@repeat
                chosenCode = generateRoomCode()
            }
            path = "rooms/$chosenCode"

            val hostColor = ColorAssigner.assignNextColor(gameType, emptyList())
            val seatIdx = ColorAssigner.nextSeatIndex(gameType, clampedMax, emptyList())
            val hostPlayer = PlayerInfo(uid = uid, name = safeName, color = hostColor, seatIndex = seatIdx, online = true)
            val initialGameState = if (gameType == GameType.LUDO) {
                LudoBoardState.initialFor(listOf(hostPlayer)).toFirestoreMap()
            } else {
                SnakesBoardState.initialFor(listOf(hostPlayer)).toFirestoreMap()
            }

            val payload = mapOf(
                "referenceCode" to chosenCode,
                "hostUid" to uid,
                "gameType" to gameType.name,
                "maxPlayers" to clampedMax,
                "status" to RoomStatus.WAITING.name,
                "adminTestEnabled" to adminTestEnabled,
                "extraRollOnSix" to extraRollOnSix,
                "memberUids" to listOf(uid),
                "connectedUids" to listOf(uid),
                "players" to listOf(hostPlayer.toFirestoreMap()),
                "gameState" to initialGameState,
                "currentTurnIndex" to 0,
                "lastDice" to 0,
                "lastDiceRollerUid" to "",
                "turnNonce" to 0L,
                "completedTurns" to 0,
                "completedRounds" to 0,
                "matchNumber" to 1,
                "pendingTestRolls" to emptyMap<String, Int>(),
                "winnerUid" to "",
                "winnerName" to "",
                "lastActionLog" to "$safeName created the room (${hostColor.displayName}).",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            roomsCollection().document(chosenCode).set(payload).await()
            val created = RoomSnapshot(
                referenceCode = chosenCode,
                hostUid = uid,
                gameType = gameType,
                maxPlayers = clampedMax,
                status = RoomStatus.WAITING,
                adminTestEnabled = adminTestEnabled,
                extraRollOnSix = extraRollOnSix,
                memberUids = listOf(uid),
                connectedUids = listOf(uid),
                players = listOf(hostPlayer),
                ludoState = if (gameType == GameType.LUDO) LudoBoardState.initialFor(listOf(hostPlayer)) else null,
                snakesState = if (gameType == GameType.SNAKES_LADDERS) SnakesBoardState.initialFor(listOf(hostPlayer)) else null,
                lastActionLog = "$safeName created the room (${hostColor.displayName})."
            )
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinRoom(roomCode: String, playerDisplayName: String): Result<RoomSnapshot> {
        val code = normalizeCode(roomCode)
        val path = "rooms/$code"
        return try {
            val uid = requireUserId()
            require(isValidCode(code)) { "Please enter a valid 6-character Reference Code." }
            val safeName = playerDisplayName.trim().ifBlank { "Player" }.take(30)
            val docRef = roomsCollection().document(code)

            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (!snap.exists()) {
                    throw IllegalStateException("No room found with code $code.")
                }
                val room = parseRoomSnapshot(snap)
                    ?: throw IllegalStateException("Could not read room $code.")

                // Reconnection support: already a member of this room
                if (uid in room.memberUids) {
                    val updatedConnected = (room.connectedUids + uid).distinct()
                    tx.update(
                        docRef,
                        mapOf(
                            "connectedUids" to updatedConnected,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    return@runTransaction room.copy(connectedUids = updatedConnected)
                }

                if (room.status != RoomStatus.WAITING) {
                    throw IllegalStateException("This match has already started.")
                }
                if (room.players.size >= room.maxPlayers || room.memberUids.size >= room.maxPlayers) {
                    throw IllegalStateException("Room $code is already full (${room.maxPlayers}/${room.maxPlayers}).")
                }

                val assignedColors = room.players.map { it.color }
                val newColor = ColorAssigner.assignNextColor(room.gameType, assignedColors)
                val usedSeats = room.players.map { it.seatIndex }
                val seatIndex = ColorAssigner.nextSeatIndex(room.gameType, room.maxPlayers, usedSeats)

                val newPlayer = PlayerInfo(uid = uid, name = safeName, color = newColor, seatIndex = seatIndex, online = true)
                val updatedPlayers = room.players + newPlayer
                val updatedMembers = room.memberUids + uid
                val updatedConnected = (room.connectedUids + uid).distinct()

                tx.update(
                    docRef,
                    mapOf(
                        "memberUids" to updatedMembers,
                        "connectedUids" to updatedConnected,
                        "players" to updatedPlayers.map { it.toFirestoreMap() },
                        "lastActionLog" to "$safeName joined as ${newColor.displayName}.",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                room.copy(
                    memberUids = updatedMembers,
                    connectedUids = updatedConnected,
                    players = updatedPlayers,
                    lastActionLog = "$safeName joined as ${newColor.displayName}."
                )
            }.await().let { Result.success(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun startMatch(roomCode: String): Result<Unit> {
        val code = normalizeCode(roomCode)
        val path = "rooms/$code"
        return try {
            val uid = requireUserId()
            val docRef = roomsCollection().document(code)
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                val room = parseRoomSnapshot(snap) ?: error("Room not found.")
                check(room.hostUid == uid) { "Only the room host can start the match." }
                check(room.players.size >= 2) { "At least 2 players are needed to start." }

                val balancedPlayers = ColorAssigner.assignBalancedSeats(room.gameType, room.players)
                val initialState = if (room.gameType == GameType.LUDO) {
                    LudoBoardState.initialFor(balancedPlayers).toFirestoreMap()
                } else {
                    SnakesBoardState.initialFor(balancedPlayers).toFirestoreMap()
                }
                tx.update(
                    docRef,
                    mapOf(
                        "status" to RoomStatus.PLAYING.name,
                        "players" to balancedPlayers.map { it.toFirestoreMap() },
                        "gameState" to initialState,
                        "currentTurnIndex" to 0,
                        "lastDice" to 0,
                        "lastDiceRollerUid" to "",
                        "turnNonce" to 0L,
                        "completedTurns" to 0,
                        "completedRounds" to 0,
                        "pendingTestRolls" to emptyMap<String, Int>(),
                        "winnerUid" to "",
                        "winnerName" to "",
                        "lastActionLog" to "${balancedPlayers.first().name}'s turn",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun commitTurn(
        roomCode: String,
        expectedTurnNonce: Long,
        gameStateMap: Map<String, Any>,
        nextTurnIndex: Int,
        lastDice: Int,
        turnsDelta: Int,
        roundsDelta: Int,
        consumedTestRollKey: String?,
        winner: PlayerInfo?,
        actionLog: String
    ): Result<Unit> {
        val code = normalizeCode(roomCode)
        val path = "rooms/$code"
        return try {
            val uid = requireUserId()
            val docRef = roomsCollection().document(code)
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                val room = parseRoomSnapshot(snap) ?: error("Room not found.")
                check(room.status == RoomStatus.PLAYING) { "Match is not active." }
                // Prevent duplicate turns from double taps or stale snapshots
                check(room.turnNonce == expectedTurnNonce) { "Turn already updated — syncing latest board." }
                val active = room.activePlayer ?: error("Invalid turn state.")
                val isAuthorized = active.uid == uid || (room.hostUid == uid && !room.isPlayerConnected(active.uid))
                check(isAuthorized) { "It is currently ${active.name}'s turn." }

                val nextPending = if (consumedTestRollKey != null) {
                    room.pendingTestRolls.toMutableMap().apply { remove(consumedTestRollKey) }
                } else {
                    room.pendingTestRolls
                }
                val isWin = winner != null
                tx.update(
                    docRef,
                    mapOf(
                        "gameState" to gameStateMap,
                        "currentTurnIndex" to nextTurnIndex,
                        "lastDice" to lastDice.coerceIn(0, 6),
                        "lastDiceRollerUid" to uid,
                        "turnNonce" to (room.turnNonce + 1L),
                        "completedTurns" to (room.completedTurns + turnsDelta),
                        "completedRounds" to (room.completedRounds + roundsDelta),
                        "pendingTestRolls" to if (isWin) emptyMap() else nextPending,
                        "status" to if (isWin) RoomStatus.FINISHED.name else RoomStatus.PLAYING.name,
                        "winnerUid" to (winner?.uid ?: ""),
                        "winnerName" to (winner?.name ?: ""),
                        "lastActionLog" to actionLog.take(220),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setPendingTestRoll(
        roomCode: String,
        playerColor: PlayerColor,
        diceValue: Int
    ): Result<Unit> {
        val code = normalizeCode(roomCode)
        val path = "rooms/$code"
        return try {
            val uid = requireUserId()
            require(diceValue in 1..6) { "Dice value must be between 1 and 6." }
            val docRef = roomsCollection().document(code)
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                val room = parseRoomSnapshot(snap) ?: error("Room not found.")
                check(room.hostUid == uid) { "Only the room host can schedule test rolls." }
                check(room.adminTestEnabled) { "Test controls are disabled in competitive rooms." }
                check(room.status == RoomStatus.PLAYING) { "Match must be in progress." }

                val updated = room.pendingTestRolls.toMutableMap().apply {
                    put(playerColor.name, diceValue)
                }
                tx.update(
                    docRef,
                    mapOf(
                        "pendingTestRolls" to updated,
                        "lastActionLog" to "Host queued test roll for ${playerColor.displayName}.",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun clearPendingTestRoll(roomCode: String, playerColor: PlayerColor?): Result<Unit> {
        val code = normalizeCode(roomCode)
        val path = "rooms/$code"
        return try {
            val uid = requireUserId()
            val docRef = roomsCollection().document(code)
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                val room = parseRoomSnapshot(snap) ?: error("Room not found.")
                check(room.hostUid == uid) { "Only the room host can clear test rolls." }
                check(room.adminTestEnabled) { "Test controls are disabled in competitive rooms." }

                val updated = if (playerColor == null) {
                    emptyMap()
                } else {
                    room.pendingTestRolls.toMutableMap().apply { remove(playerColor.name) }
                }
                tx.update(
                    docRef,
                    mapOf(
                        "pendingTestRolls" to updated,
                        "lastActionLog" to if (playerColor == null) "Cleared all pending test rolls." else "Cleared test roll for ${playerColor.displayName}.",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun resetMatch(roomCode: String, toWaiting: Boolean = false): Result<Unit> {
        val code = normalizeCode(roomCode)
        val path = "rooms/$code"
        return try {
            val uid = requireUserId()
            val docRef = roomsCollection().document(code)
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                val room = parseRoomSnapshot(snap) ?: error("Room not found.")
                check(room.hostUid == uid) { "Only the room host can reset the match." }

                val balancedPlayers = ColorAssigner.assignBalancedSeats(room.gameType, room.players)
                val initialState = if (room.gameType == GameType.LUDO) {
                    LudoBoardState.initialFor(balancedPlayers).toFirestoreMap()
                } else {
                    SnakesBoardState.initialFor(balancedPlayers).toFirestoreMap()
                }
                tx.update(
                    docRef,
                    mapOf(
                        "status" to if (toWaiting) RoomStatus.WAITING.name else RoomStatus.PLAYING.name,
                        "players" to balancedPlayers.map { it.toFirestoreMap() },
                        "gameState" to initialState,
                        "currentTurnIndex" to 0,
                        "lastDice" to 0,
                        "lastDiceRollerUid" to "",
                        "turnNonce" to 0L,
                        "completedTurns" to 0,
                        "completedRounds" to 0,
                        "matchNumber" to (room.matchNumber + 1),
                        "pendingTestRolls" to emptyMap<String, Int>(),
                        "winnerUid" to "",
                        "winnerName" to "",
                        "lastActionLog" to "${balancedPlayers.first().name}'s turn",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateExtraRollSetting(roomCode: String, enabled: Boolean): Result<Unit> {
        val code = normalizeCode(roomCode)
        val path = "rooms/$code"
        return try {
            requireUserId()
            roomsCollection().document(code).update(
                mapOf(
                    "extraRollOnSix" to enabled,
                    "lastActionLog" to "Bonus roll on 6: ${if (enabled) "ON" else "OFF"}",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePresence(roomCode: String, isConnected: Boolean): Result<Unit> {
        val code = normalizeCode(roomCode)
        val path = "rooms/$code"
        return try {
            val uid = auth.currentUser?.uid ?: return Result.success(Unit)
            val docRef = roomsCollection().document(code)
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (!snap.exists()) return@runTransaction
                val room = parseRoomSnapshot(snap) ?: return@runTransaction
                if (uid !in room.memberUids) return@runTransaction
                val updated = if (isConnected) {
                    (room.connectedUids + uid).distinct()
                } else {
                    room.connectedUids.filter { it != uid }
                }
                tx.update(
                    docRef,
                    mapOf(
                        "connectedUids" to updated,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteRoom(roomCode: String): Result<Unit> {
        val code = normalizeCode(roomCode)
        val path = "rooms/$code"
        return try {
            val uid = requireUserId()
            require(isValidCode(code)) { "Invalid room reference code." }
            val docRef = roomsCollection().document(code)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                return Result.success(Unit)
            }
            val hostUid = snap.getString("hostUid") ?: ""
            check(hostUid == uid) { "Only the room host can delete this room." }
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    companion object {
        private const val CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        private val CODE_REGEX = Regex("^[A-Z0-9]{6}$")

        fun normalizeCode(raw: String): String =
            raw.uppercase().filter { it.isLetterOrDigit() }.take(6)

        fun isValidCode(code: String): Boolean = CODE_REGEX.matches(code)

        fun generateRoomCode(random: Random = Random.Default): String =
            buildString(6) {
                repeat(6) { append(CODE_CHARS[random.nextInt(CODE_CHARS.length)]) }
            }
    }
}
