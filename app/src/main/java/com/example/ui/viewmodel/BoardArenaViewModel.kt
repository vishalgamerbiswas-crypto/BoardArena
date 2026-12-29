package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.RoomRepository
import com.example.data.SettingsStore
import com.example.data.SoundManager
import com.example.data.UserPreferences
import com.example.game.AdminConfig
import com.example.game.AppScreen
import com.example.game.ColorAssigner
import com.example.game.GameMode
import com.example.game.GameType
import com.example.game.LudoBoardState
import com.example.game.LudoEngine
import com.example.game.LudoEventType
import com.example.game.PlayerColor
import com.example.game.PlayerInfo
import com.example.game.RoomSnapshot
import com.example.game.RoomStatus
import com.example.game.SnakesBoardState
import com.example.game.SnakesEngine
import com.example.game.SnakesEventType
import com.example.ui.theme.ThemeMode
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class OfflineSetupState(
    val gameType: GameType = GameType.LUDO,
    val playerCount: Int = 4,
    val players: List<PlayerInfo> = emptyList(),
    val extraRollOnSixSnakes: Boolean = true
)

data class OfflineMatchState(
    val gameType: GameType = GameType.LUDO,
    val players: List<PlayerInfo> = emptyList(),
    val ludoState: LudoBoardState? = null,
    val snakesState: SnakesBoardState? = null,
    val currentTurnIndex: Int = 0,
    val lastDice: Int = 0,
    val completedTurns: Int = 0,
    val completedRounds: Int = 0,
    val matchNumber: Int = 1,
    val status: RoomStatus = RoomStatus.PLAYING,
    val winner: PlayerInfo? = null,
    val extraRollOnSix: Boolean = true,
    val pendingTestRolls: Map<String, Int> = emptyMap(),
    val lastActionLog: String = "Roll the dice to begin!"
) {
    val activePlayer: PlayerInfo? get() = players.getOrNull(currentTurnIndex)
}

data class AdminSessionState(
    val unlocked: Boolean = false,
    val passwordError: String? = null
)

data class AppUiState(
    val currentScreen: AppScreen = AppScreen.HOME,
    val selectedGameType: GameType = GameType.LUDO,
    val activeMode: GameMode = GameMode.OFFLINE,
    val offlineSetup: OfflineSetupState = OfflineSetupState(),
    val offlineMatch: OfflineMatchState? = null,
    val isDiceRolling: Boolean = false,
    val isTurnTransitioning: Boolean = false,
    val rollingFaceValue: Int = 1,
    val adminSession: AdminSessionState = AdminSessionState(),
    val showSettingsSheet: Boolean = false,
    val activeSettingsTab: Int = 0,
    val snackMessage: String? = null,
    val isOnlineBusy: Boolean = false,
    val onlineError: String? = null,
    val activeRoomCode: String? = null,
    val activeOnlineRoom: RoomSnapshot? = null,
    val myRooms: List<RoomSnapshot> = emptyList()
)

class BoardArenaViewModel(
    private val settingsStore: SettingsStore,
    val soundManager: SoundManager
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = settingsStore.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences())

    private val _uiState = MutableStateFlow(AppUiState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    private var roomRepository: RoomRepository? = null
    private var attachedUserId: String? = null
    private var roomObserverJob: Job? = null
    private var myRoomsJob: Job? = null
    private var turnTransitionJob: Job? = null

    private fun ludoHopDurationMs(fromSteps: Int, toSteps: Int): Long {
        val delta = kotlin.math.abs(toSteps - fromSteps).coerceIn(1, 6)
        return (180 + delta * 115).coerceIn(280, 820).toLong()
    }

    private fun cancelTurnTransition() {
        turnTransitionJob?.cancel()
        turnTransitionJob = null
    }

    init {
        viewModelScope.launch {
            preferences.collect { prefs ->
                soundManager.enabled = prefs.soundEnabled
            }
        }
    }

    fun attachOnlineRepository(userId: String, repository: RoomRepository) {
        if (attachedUserId == userId && roomRepository != null) return
        detachOnlineRepository()
        attachedUserId = userId
        roomRepository = repository
        myRoomsJob = viewModelScope.launch {
            repository.observeMyRooms()
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    _uiState.update { it.copy(onlineError = (fsErr ?: error).message) }
                }
                .collect { rooms ->
                    _uiState.update { it.copy(myRooms = rooms) }
                }
        }
    }

    fun detachOnlineRepository() {
        val code = _uiState.value.activeRoomCode
        val repo = roomRepository
        if (code != null && repo != null) {
            viewModelScope.launch { repo.updatePresence(code, false) }
        }
        roomObserverJob?.cancel()
        roomObserverJob = null
        myRoomsJob?.cancel()
        myRoomsJob = null
        roomRepository = null
        attachedUserId = null
        _uiState.update {
            it.copy(
                activeRoomCode = null,
                activeOnlineRoom = null,
                myRooms = emptyList(),
                onlineError = null
            )
        }
        resetAdminAccess()
    }

    // ---- Preferences ----

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsStore.setThemeMode(mode) }
    }

    fun setSoundEnabled(enabled: Boolean) {
        soundManager.enabled = enabled
        viewModelScope.launch { settingsStore.setSoundEnabled(enabled) }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setHapticsEnabled(enabled) }
    }

    fun setPlayerName(name: String) {
        viewModelScope.launch { settingsStore.setPlayerName(name) }
    }

    fun setExtraRollOnSix(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setExtraRollOnSixSnakes(enabled) }
        val state = _uiState.value
        if (state.activeMode == GameMode.OFFLINE) {
            _uiState.update {
                it.copy(
                    offlineSetup = it.offlineSetup.copy(extraRollOnSixSnakes = enabled),
                    offlineMatch = it.offlineMatch?.copy(extraRollOnSix = enabled)
                )
            }
        } else {
            val code = state.activeRoomCode ?: return
            val repo = roomRepository ?: return
            val room = state.activeOnlineRoom ?: return
            if (room.hostUid == attachedUserId) {
                viewModelScope.launch { repo.updateExtraRollSetting(code, enabled) }
            }
        }
    }

    // ---- Navigation ----

    fun openOfflineSetup(gameType: GameType) {
        soundManager.playClick()
        val defaultCount = if (gameType == GameType.LUDO) 4 else 4
        val colors = ColorAssigner.assignAllColors(gameType, defaultCount)
        val seats = ColorAssigner.seatsForCapacity(gameType, defaultCount)
        val players = colors.mapIndexed { idx, color ->
            val defaultName = if (idx == 0) preferences.value.playerName.ifBlank { "Player 1" } else "Player ${idx + 1}"
            PlayerInfo(uid = "local_$idx", name = defaultName, color = color, seatIndex = seats[idx])
        }
        _uiState.update {
            it.copy(
                selectedGameType = gameType,
                activeMode = GameMode.OFFLINE,
                currentScreen = AppScreen.OFFLINE_SETUP,
                offlineSetup = OfflineSetupState(
                    gameType = gameType,
                    playerCount = defaultCount,
                    players = players,
                    extraRollOnSixSnakes = preferences.value.extraRollOnSixSnakes
                ),
                adminSession = AdminSessionState(unlocked = false)
            )
        }
    }

    fun openOnlineEntry(gameType: GameType) {
        soundManager.playClick()
        _uiState.update {
            it.copy(
                selectedGameType = gameType,
                activeMode = GameMode.ONLINE,
                currentScreen = AppScreen.ONLINE_ENTRY,
                onlineError = null,
                adminSession = AdminSessionState(unlocked = false)
            )
        }
    }

    fun navigateBack() {
        soundManager.playClick()
        val screen = _uiState.value.currentScreen
        when (screen) {
            AppScreen.HOME -> Unit
            AppScreen.OFFLINE_SETUP, AppScreen.ONLINE_ENTRY -> {
                _uiState.update { it.copy(currentScreen = AppScreen.HOME, showSettingsSheet = false) }
            }
            AppScreen.ONLINE_LOBBY -> {
                leaveCurrentOnlineRoom()
                _uiState.update { it.copy(currentScreen = AppScreen.ONLINE_ENTRY, showSettingsSheet = false) }
            }
            AppScreen.GAMEPLAY -> {
                cancelTurnTransition()
                resetAdminAccess()
                if (_uiState.value.activeMode == GameMode.ONLINE) {
                    leaveCurrentOnlineRoom()
                    _uiState.update {
                        it.copy(
                            currentScreen = AppScreen.HOME,
                            isTurnTransitioning = false,
                            isDiceRolling = false,
                            showSettingsSheet = false
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            currentScreen = AppScreen.HOME,
                            offlineMatch = null,
                            isTurnTransitioning = false,
                            isDiceRolling = false,
                            showSettingsSheet = false
                        )
                    }
                }
            }
        }
    }

    fun clearSnack() {
        _uiState.update { it.copy(snackMessage = null, onlineError = null) }
    }

    fun openSettingsSheet(tabIndex: Int = 0) {
        soundManager.playClick()
        _uiState.update {
            it.copy(
                showSettingsSheet = true,
                activeSettingsTab = tabIndex,
                adminSession = it.adminSession.copy(passwordError = null)
            )
        }
    }

    fun closeSettingsSheet() {
        _uiState.update {
            it.copy(
                showSettingsSheet = false,
                adminSession = it.adminSession.copy(passwordError = null)
            )
        }
    }

    fun selectSettingsTab(index: Int) {
        _uiState.update {
            it.copy(
                activeSettingsTab = index,
                adminSession = it.adminSession.copy(passwordError = null)
            )
        }
    }

    // ---- Offline Setup ----

    fun updateOfflinePlayerCount(newCount: Int) {
        soundManager.playClick()
        _uiState.update { state ->
            val setup = state.offlineSetup
            val clamped = newCount.coerceIn(setup.gameType.minPlayers, setup.gameType.maxPlayers)
            val seats = ColorAssigner.seatsForCapacity(setup.gameType, clamped)
            val currentList = setup.players.toMutableList()
            val updatedPlayers = if (clamped < currentList.size) {
                currentList.take(clamped).mapIndexed { i, p -> p.copy(seatIndex = seats[i]) }
            } else {
                val result = currentList.mapIndexed { i, p -> p.copy(seatIndex = seats[i]) }.toMutableList()
                while (result.size < clamped) {
                    val idx = result.size
                    val nextColor = ColorAssigner.assignNextColor(setup.gameType, result.map { it.color })
                    result.add(
                        PlayerInfo(
                            uid = "local_$idx",
                            name = "Player ${idx + 1}",
                            color = nextColor,
                            seatIndex = seats[idx]
                        )
                    )
                }
                result
            }
            state.copy(
                offlineSetup = setup.copy(playerCount = clamped, players = updatedPlayers)
            )
        }
    }

    fun updateOfflinePlayerName(index: Int, name: String) {
        _uiState.update { state ->
            val updated = state.offlineSetup.players.mapIndexed { i, p ->
                if (i == index) p.copy(name = name.take(22)) else p
            }
            state.copy(offlineSetup = state.offlineSetup.copy(players = updated))
        }
    }

    fun reshuffleOfflineColors() {
        soundManager.playClick()
        _uiState.update { state ->
            val setup = state.offlineSetup
            val newColors = ColorAssigner.assignAllColors(setup.gameType, setup.players.size)
            val updated = setup.players.mapIndexed { i, p -> p.copy(color = newColors[i]) }
            state.copy(offlineSetup = setup.copy(players = updated))
        }
    }

    fun startOfflineMatch() {
        cancelTurnTransition()
        soundManager.playHome()
        val setup = _uiState.value.offlineSetup
        val cleanPlayers = ColorAssigner.assignBalancedSeats(
            setup.gameType,
            setup.players.mapIndexed { idx, p ->
                p.copy(name = p.name.trim().ifBlank { "Player ${idx + 1}" })
            }
        )
        val match = OfflineMatchState(
            gameType = setup.gameType,
            players = cleanPlayers,
            ludoState = if (setup.gameType == GameType.LUDO) LudoBoardState.initialFor(cleanPlayers) else null,
            snakesState = if (setup.gameType == GameType.SNAKES_LADDERS) SnakesBoardState.initialFor(cleanPlayers) else null,
            currentTurnIndex = 0,
            lastDice = 0,
            completedTurns = 0,
            completedRounds = 0,
            matchNumber = 1,
            status = RoomStatus.PLAYING,
            winner = null,
            extraRollOnSix = setup.extraRollOnSixSnakes,
            pendingTestRolls = emptyMap(),
            lastActionLog = "${cleanPlayers.first().name}'s turn"
        )
        _uiState.update {
            it.copy(
                activeMode = GameMode.OFFLINE,
                currentScreen = AppScreen.GAMEPLAY,
                offlineMatch = match,
                isDiceRolling = false,
                isTurnTransitioning = false,
                adminSession = AdminSessionState(unlocked = false),
                showSettingsSheet = false
            )
        }
    }

    fun resetOfflineMatch() {
        val current = _uiState.value.offlineMatch ?: return
        cancelTurnTransition()
        soundManager.playClick()
        val nextNum = current.matchNumber + 1
        val balancedPlayers = ColorAssigner.assignBalancedSeats(current.gameType, current.players)
        _uiState.update {
            it.copy(
                offlineMatch = OfflineMatchState(
                    gameType = current.gameType,
                    players = balancedPlayers,
                    ludoState = if (current.gameType == GameType.LUDO) LudoBoardState.initialFor(balancedPlayers) else null,
                    snakesState = if (current.gameType == GameType.SNAKES_LADDERS) SnakesBoardState.initialFor(balancedPlayers) else null,
                    currentTurnIndex = 0,
                    lastDice = 0,
                    completedTurns = 0,
                    completedRounds = 0,
                    matchNumber = nextNum,
                    status = RoomStatus.PLAYING,
                    winner = null,
                    extraRollOnSix = current.extraRollOnSix,
                    pendingTestRolls = emptyMap(),
                    lastActionLog = "${balancedPlayers.first().name}'s turn"
                ),
                isDiceRolling = false,
                isTurnTransitioning = false,
                adminSession = AdminSessionState(unlocked = false),
                showSettingsSheet = false
            )
        }
    }

    // ---- Admin Password & Dice Testing ----

    fun submitAdminPassword(input: String) {
        if (AdminConfig.verifyPassword(input)) {
            soundManager.playHome()
            _uiState.update {
                it.copy(adminSession = AdminSessionState(unlocked = true, passwordError = null))
            }
        } else {
            _uiState.update {
                it.copy(adminSession = AdminSessionState(unlocked = false, passwordError = "Incorrect admin password."))
            }
        }
    }

    fun resetAdminAccess() {
        _uiState.update {
            it.copy(adminSession = AdminSessionState(unlocked = false, passwordError = null))
        }
    }

    fun applyAdminTestRoll(color: PlayerColor, diceValue: Int) {
        if (!_uiState.value.adminSession.unlocked || diceValue !in 1..6) return
        soundManager.playClick()
        if (_uiState.value.activeMode == GameMode.OFFLINE) {
            _uiState.update { state ->
                val match = state.offlineMatch ?: return@update state
                if (match.status != RoomStatus.PLAYING) return@update state
                val updatedPending = match.pendingTestRolls.toMutableMap().apply {
                    put(color.name, diceValue)
                }
                state.copy(
                    offlineMatch = match.copy(
                        pendingTestRolls = updatedPending,
                        lastActionLog = "Test dice queued for ${color.displayName}."
                    ),
                    snackMessage = "Scheduled roll $diceValue for ${color.displayName}'s next turn."
                )
            }
        } else {
            val code = _uiState.value.activeRoomCode ?: return
            val repo = roomRepository ?: return
            viewModelScope.launch {
                val res = repo.setPendingTestRoll(code, color, diceValue)
                res.onSuccess {
                    _uiState.update { it.copy(snackMessage = "Scheduled roll $diceValue for ${color.displayName}.") }
                }.onFailure { err ->
                    _uiState.update { it.copy(snackMessage = err.message ?: "Unable to apply test roll.") }
                }
            }
        }
    }

    fun cancelAdminTestRoll(color: PlayerColor?) {
        if (!_uiState.value.adminSession.unlocked) return
        soundManager.playClick()
        if (_uiState.value.activeMode == GameMode.OFFLINE) {
            _uiState.update { state ->
                val match = state.offlineMatch ?: return@update state
                val updated = if (color == null) emptyMap()
                else match.pendingTestRolls.toMutableMap().apply { remove(color.name) }
                state.copy(
                    offlineMatch = match.copy(pendingTestRolls = updated),
                    snackMessage = if (color == null) "Cleared all pending test rolls." else "Cancelled test roll for ${color.displayName}."
                )
            }
        } else {
            val code = _uiState.value.activeRoomCode ?: return
            val repo = roomRepository ?: return
            viewModelScope.launch {
                repo.clearPendingTestRoll(code, color)
                    .onSuccess {
                        _uiState.update {
                            it.copy(
                                snackMessage = if (color == null) "Cleared all pending test rolls."
                                else "Cancelled test roll for ${color.displayName}."
                            )
                        }
                    }
                    .onFailure { err ->
                        _uiState.update { it.copy(snackMessage = err.message ?: "Failed to clear test roll.") }
                    }
            }
        }
    }

    // ---- Dice Roll & Token Move ----

    fun rollDice() {
        val state = _uiState.value
        if (state.isDiceRolling || state.isTurnTransitioning) return
        if (state.activeMode == GameMode.OFFLINE) {
            rollOfflineDice()
        } else {
            rollOnlineDice()
        }
    }

    private fun rollOfflineDice() {
        val match = _uiState.value.offlineMatch ?: return
        if (match.status != RoomStatus.PLAYING) return
        if (match.gameType == GameType.LUDO && match.ludoState?.awaitingMoveSelection == true) return

        cancelTurnTransition()
        turnTransitionJob = viewModelScope.launch {
            soundManager.playDiceRoll()
            _uiState.update { it.copy(isDiceRolling = true, isTurnTransitioning = true) }
            val frames = 7
            for (i in 0 until frames) {
                _uiState.update { it.copy(rollingFaceValue = (1..6).random()) }
                delay(65L)
            }

            if (match.gameType == GameType.LUDO) {
                val ludoState = match.ludoState ?: run {
                    _uiState.update { it.copy(isDiceRolling = false, isTurnTransitioning = false) }
                    return@launch
                }
                val outcome = LudoEngine.rollDice(
                    players = match.players,
                    currentTurnIndex = match.currentTurnIndex,
                    state = ludoState,
                    pendingTestRolls = match.pendingTestRolls
                )
                val updatedPending = outcome.consumedTestRollKey?.let { key ->
                    match.pendingTestRolls.toMutableMap().apply { remove(key) }
                } ?: match.pendingTestRolls

                // Land the 3D dice face first before moving the token
                _uiState.update {
                    it.copy(
                        isDiceRolling = false,
                        rollingFaceValue = outcome.diceValue,
                        offlineMatch = it.offlineMatch?.copy(lastDice = outcome.diceValue)
                    )
                }
                delay(240L)

                playLudoSound(outcome.eventType)
                val finished = outcome.winnerPlayer != null
                val shouldDelayTurnSwitch =
                    !finished && !outcome.newState.awaitingMoveSelection && outcome.nextTurnIndex != match.currentTurnIndex

                // Apply board movement while keeping active turn highlight on moving player until hop finishes
                _uiState.update {
                    it.copy(
                        offlineMatch = match.copy(
                            ludoState = outcome.newState,
                            currentTurnIndex = if (shouldDelayTurnSwitch) match.currentTurnIndex else outcome.nextTurnIndex,
                            lastDice = outcome.diceValue,
                            completedTurns = match.completedTurns + outcome.turnsDelta,
                            completedRounds = match.completedRounds + outcome.roundsDelta,
                            pendingTestRolls = if (finished) emptyMap() else updatedPending,
                            status = if (finished) RoomStatus.FINISHED else RoomStatus.PLAYING,
                            winner = outcome.winnerPlayer,
                            lastActionLog = outcome.message
                        ),
                        adminSession = if (finished) AdminSessionState(unlocked = false) else it.adminSession
                    )
                }

                val waitMs = when {
                    finished -> 0L
                    outcome.newState.awaitingMoveSelection -> 140L
                    outcome.movedTokenIndex >= 0 -> ludoHopDurationMs(outcome.movedFromSteps, outcome.movedToSteps) + 420L
                    else -> 580L
                }
                if (waitMs > 0L) delay(waitMs)

                _uiState.update { state ->
                    val current = state.offlineMatch
                    state.copy(
                        isTurnTransitioning = false,
                        offlineMatch = if (shouldDelayTurnSwitch && current != null) {
                            current.copy(currentTurnIndex = outcome.nextTurnIndex)
                        } else {
                            current
                        }
                    )
                }
            } else {
                val snakesState = match.snakesState ?: run {
                    _uiState.update { it.copy(isDiceRolling = false, isTurnTransitioning = false) }
                    return@launch
                }
                val outcome = SnakesEngine.rollAndMove(
                    players = match.players,
                    currentTurnIndex = match.currentTurnIndex,
                    state = snakesState,
                    pendingTestRolls = match.pendingTestRolls,
                    extraRollOnSix = match.extraRollOnSix
                )
                val updatedPending = outcome.consumedTestRollKey?.let { key ->
                    match.pendingTestRolls.toMutableMap().apply { remove(key) }
                } ?: match.pendingTestRolls

                _uiState.update {
                    it.copy(
                        isDiceRolling = false,
                        rollingFaceValue = outcome.diceValue,
                        offlineMatch = it.offlineMatch?.copy(lastDice = outcome.diceValue)
                    )
                }
                delay(240L)

                playSnakesSound(outcome.eventType)
                val finished = outcome.winnerPlayer != null
                val shouldDelayTurnSwitch = !finished && outcome.nextTurnIndex != match.currentTurnIndex

                _uiState.update {
                    it.copy(
                        offlineMatch = match.copy(
                            snakesState = outcome.newState,
                            currentTurnIndex = if (shouldDelayTurnSwitch) match.currentTurnIndex else outcome.nextTurnIndex,
                            lastDice = outcome.diceValue,
                            completedTurns = match.completedTurns + outcome.turnsDelta,
                            completedRounds = match.completedRounds + outcome.roundsDelta,
                            pendingTestRolls = if (finished) emptyMap() else updatedPending,
                            status = if (finished) RoomStatus.FINISHED else RoomStatus.PLAYING,
                            winner = outcome.winnerPlayer,
                            lastActionLog = outcome.message
                        ),
                        adminSession = if (finished) AdminSessionState(unlocked = false) else it.adminSession
                    )
                }

                if (!finished) {
                    val waitMs = if (outcome.newState.lastFromSquare != outcome.newState.lastToSquare) 520L + 420L else 480L
                    delay(waitMs)
                }
                _uiState.update { state ->
                    val current = state.offlineMatch
                    state.copy(
                        isTurnTransitioning = false,
                        offlineMatch = if (shouldDelayTurnSwitch && current != null) {
                            current.copy(currentTurnIndex = outcome.nextTurnIndex)
                        } else {
                            current
                        }
                    )
                }
            }
        }
    }

    fun selectLudoToken(tokenIndex: Int) {
        val state = _uiState.value
        if (state.isDiceRolling || state.isTurnTransitioning) return
        if (state.activeMode == GameMode.OFFLINE) {
            val match = state.offlineMatch ?: return
            val ludo = match.ludoState ?: return
            if (!ludo.awaitingMoveSelection || tokenIndex !in ludo.movableTokenIndices) return

            cancelTurnTransition()
            turnTransitionJob = viewModelScope.launch {
                val outcome = LudoEngine.applyTokenMove(
                    players = match.players,
                    currentTurnIndex = match.currentTurnIndex,
                    state = ludo,
                    tokenIndex = tokenIndex,
                    dice = ludo.pendingDiceValue
                )
                playLudoSound(outcome.eventType)
                val finished = outcome.winnerPlayer != null
                val shouldDelayTurnSwitch = !finished && outcome.nextTurnIndex != match.currentTurnIndex

                _uiState.update {
                    it.copy(
                        isTurnTransitioning = true,
                        offlineMatch = match.copy(
                            ludoState = outcome.newState,
                            currentTurnIndex = if (shouldDelayTurnSwitch) match.currentTurnIndex else outcome.nextTurnIndex,
                            completedTurns = match.completedTurns + outcome.turnsDelta,
                            completedRounds = match.completedRounds + outcome.roundsDelta,
                            pendingTestRolls = if (finished) emptyMap() else match.pendingTestRolls,
                            status = if (finished) RoomStatus.FINISHED else RoomStatus.PLAYING,
                            winner = outcome.winnerPlayer,
                            lastActionLog = outcome.message
                        ),
                        adminSession = if (finished) AdminSessionState(unlocked = false) else it.adminSession
                    )
                }

                if (!finished) {
                    delay(ludoHopDurationMs(outcome.movedFromSteps, outcome.movedToSteps) + 420L)
                }
                _uiState.update { current ->
                    val currentMatch = current.offlineMatch
                    current.copy(
                        isTurnTransitioning = false,
                        offlineMatch = if (shouldDelayTurnSwitch && currentMatch != null) {
                            currentMatch.copy(currentTurnIndex = outcome.nextTurnIndex)
                        } else {
                            currentMatch
                        }
                    )
                }
            }
        } else {
            val room = state.activeOnlineRoom ?: return
            val repo = roomRepository ?: return
            val uid = attachedUserId ?: return
            val active = room.activePlayer ?: return
            val isAuthorized = active.uid == uid || (room.hostUid == uid && !room.isPlayerConnected(active.uid))
            if (!isAuthorized) return
            val ludo = room.ludoState ?: return
            if (!ludo.awaitingMoveSelection || tokenIndex !in ludo.movableTokenIndices) return

            cancelTurnTransition()
            turnTransitionJob = viewModelScope.launch {
                _uiState.update { it.copy(isTurnTransitioning = true) }
                val outcome = LudoEngine.applyTokenMove(
                    players = room.players,
                    currentTurnIndex = room.currentTurnIndex,
                    state = ludo,
                    tokenIndex = tokenIndex,
                    dice = ludo.pendingDiceValue
                )
                playLudoSound(outcome.eventType)
                val res = repo.commitTurn(
                    roomCode = room.referenceCode,
                    expectedTurnNonce = room.turnNonce,
                    gameStateMap = outcome.newState.toFirestoreMap(),
                    nextTurnIndex = outcome.nextTurnIndex,
                    lastDice = outcome.diceValue,
                    turnsDelta = outcome.turnsDelta,
                    roundsDelta = outcome.roundsDelta,
                    consumedTestRollKey = null,
                    winner = outcome.winnerPlayer,
                    actionLog = outcome.message
                )
                if (res.isFailure) {
                    _uiState.update {
                        it.copy(
                            isTurnTransitioning = false,
                            snackMessage = res.exceptionOrNull()?.message ?: "Move could not sync."
                        )
                    }
                } else {
                    delay(ludoHopDurationMs(outcome.movedFromSteps, outcome.movedToSteps) + 400L)
                    _uiState.update { it.copy(isTurnTransitioning = false) }
                }
            }
        }
    }

    // ---- Online Room Actions ----

    fun createOnlineRoom(
        gameType: GameType,
        maxPlayers: Int,
        displayName: String,
        adminTestEnabled: Boolean
    ) {
        val repo = roomRepository ?: run {
            _uiState.update { it.copy(onlineError = "Please sign in with Google first.") }
            return
        }
        viewModelScope.launch {
            soundManager.playClick()
            _uiState.update { it.copy(isOnlineBusy = true, onlineError = null) }
            val res = repo.createRoom(
                gameType = gameType,
                maxPlayers = maxPlayers,
                hostDisplayName = displayName.ifBlank { preferences.value.playerName },
                adminTestEnabled = adminTestEnabled,
                extraRollOnSix = preferences.value.extraRollOnSixSnakes
            )
            res.onSuccess { room ->
                _uiState.update {
                    it.copy(
                        isOnlineBusy = false,
                        activeRoomCode = room.referenceCode,
                        activeOnlineRoom = room,
                        currentScreen = AppScreen.ONLINE_LOBBY,
                        adminSession = AdminSessionState(unlocked = false)
                    )
                }
                subscribeToRoom(room.referenceCode)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isOnlineBusy = false, onlineError = err.message ?: "Could not create room.")
                }
            }
        }
    }

    fun joinOnlineRoom(codeInput: String, displayName: String) {
        val repo = roomRepository ?: run {
            _uiState.update { it.copy(onlineError = "Please sign in with Google first.") }
            return
        }
        val clean = RoomRepository.normalizeCode(codeInput)
        if (!RoomRepository.isValidCode(clean)) {
            _uiState.update { it.copy(onlineError = "Enter a valid 6-character Reference Code.") }
            return
        }
        viewModelScope.launch {
            soundManager.playClick()
            _uiState.update { it.copy(isOnlineBusy = true, onlineError = null) }
            val res = repo.joinRoom(clean, displayName.ifBlank { preferences.value.playerName })
            res.onSuccess { room ->
                val targetScreen = if (room.status == RoomStatus.WAITING) AppScreen.ONLINE_LOBBY else AppScreen.GAMEPLAY
                _uiState.update {
                    it.copy(
                        isOnlineBusy = false,
                        activeRoomCode = room.referenceCode,
                        activeOnlineRoom = room,
                        currentScreen = targetScreen,
                        selectedGameType = room.gameType,
                        activeMode = GameMode.ONLINE,
                        adminSession = AdminSessionState(unlocked = false)
                    )
                }
                subscribeToRoom(room.referenceCode)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isOnlineBusy = false, onlineError = err.message ?: "Unable to join room.")
                }
            }
        }
    }

    fun reconnectToRoom(room: RoomSnapshot) {
        joinOnlineRoom(room.referenceCode, preferences.value.playerName)
    }

    private fun subscribeToRoom(roomCode: String) {
        val repo = roomRepository ?: return
        roomObserverJob?.cancel()
        roomObserverJob = viewModelScope.launch {
            repo.observeRoom(roomCode)
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    _uiState.update { it.copy(onlineError = (fsErr ?: error).message ?: "Lost room connection.") }
                }
                .collect { room ->
                    if (room == null) {
                        cancelTurnTransition()
                        _uiState.update {
                            it.copy(
                                activeRoomCode = null,
                                activeOnlineRoom = null,
                                isDiceRolling = false,
                                isTurnTransitioning = false,
                                currentScreen = AppScreen.HOME,
                                snackMessage = "The host closed this room.",
                                adminSession = AdminSessionState(unlocked = false)
                            )
                        }
                        return@collect
                    }
                    val prevRoom = _uiState.value.activeOnlineRoom
                    val prevStatus = prevRoom?.status
                    val prevMatchNum = prevRoom?.matchNumber
                    val prevNonce = prevRoom?.turnNonce
                    val prevMoveSeq = prevRoom?.ludoState?.moveSequence
                    val newScreen = when {
                        room.status == RoomStatus.WAITING && _uiState.value.currentScreen == AppScreen.ONLINE_LOBBY -> AppScreen.ONLINE_LOBBY
                        room.status == RoomStatus.PLAYING && _uiState.value.currentScreen == AppScreen.ONLINE_LOBBY -> AppScreen.GAMEPLAY
                        else -> _uiState.value.currentScreen
                    }
                    val shouldResetAdmin =
                        (room.status == RoomStatus.FINISHED && prevStatus != RoomStatus.FINISHED) ||
                        (prevMatchNum != null && room.matchNumber > prevMatchNum)
                    if (room.status == RoomStatus.FINISHED && prevStatus == RoomStatus.PLAYING) {
                        soundManager.playWin()
                    }
                    val remoteMoveArrived = prevRoom != null &&
                        room.status == RoomStatus.PLAYING &&
                        room.turnNonce != prevNonce &&
                        room.lastDiceRollerUid != attachedUserId

                    _uiState.update {
                        it.copy(
                            activeOnlineRoom = room,
                            selectedGameType = room.gameType,
                            currentScreen = newScreen,
                            isTurnTransitioning = if (remoteMoveArrived) true else it.isTurnTransitioning,
                            adminSession = if (shouldResetAdmin) AdminSessionState(unlocked = false) else it.adminSession
                        )
                    }

                    if (remoteMoveArrived) {
                        val waitMs = if (room.gameType == GameType.LUDO && room.ludoState != null && room.ludoState.moveSequence != prevMoveSeq) {
                            ludoHopDurationMs(room.ludoState.lastFromSteps, room.ludoState.lastToSteps) + 380L
                        } else {
                            750L
                        }
                        cancelTurnTransition()
                        turnTransitionJob = viewModelScope.launch {
                            delay(waitMs)
                            _uiState.update { it.copy(isTurnTransitioning = false) }
                        }
                    }
                }
        }
    }

    fun startOnlineMatch() {
        val code = _uiState.value.activeRoomCode ?: return
        val repo = roomRepository ?: return
        viewModelScope.launch {
            soundManager.playHome()
            _uiState.update { it.copy(isOnlineBusy = true) }
            repo.startMatch(code)
                .onSuccess {
                    _uiState.update { it.copy(isOnlineBusy = false, adminSession = AdminSessionState(unlocked = false)) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isOnlineBusy = false, snackMessage = err.message ?: "Could not start match.") }
                }
        }
    }

    fun resetOnlineMatch() {
        val code = _uiState.value.activeRoomCode ?: return
        val repo = roomRepository ?: return
        cancelTurnTransition()
        viewModelScope.launch {
            soundManager.playClick()
            repo.resetMatch(code)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isDiceRolling = false,
                            isTurnTransitioning = false,
                            adminSession = AdminSessionState(unlocked = false),
                            showSettingsSheet = false
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(snackMessage = err.message ?: "Only the host can reset.") }
                }
        }
    }

    fun deleteOnlineRoom(roomCode: String) {
        val repo = roomRepository ?: run {
            _uiState.update { it.copy(snackMessage = "Please sign in to delete a room.") }
            return
        }
        val uid = attachedUserId ?: return
        val targetRoom = _uiState.value.myRooms.firstOrNull { it.referenceCode == roomCode }
            ?: _uiState.value.activeOnlineRoom?.takeIf { it.referenceCode == roomCode }
        if (targetRoom != null && targetRoom.hostUid != uid) {
            _uiState.update { it.copy(snackMessage = "Only the room host can delete this room.") }
            return
        }
        viewModelScope.launch {
            soundManager.playClick()
            _uiState.update { it.copy(isOnlineBusy = true) }
            repo.deleteRoom(roomCode)
                .onSuccess {
                    val wasActive = _uiState.value.activeRoomCode == roomCode
                    if (wasActive) {
                        roomObserverJob?.cancel()
                        roomObserverJob = null
                        cancelTurnTransition()
                    }
                    _uiState.update { state ->
                        state.copy(
                            isOnlineBusy = false,
                            myRooms = state.myRooms.filterNot { it.referenceCode == roomCode },
                            activeRoomCode = if (wasActive) null else state.activeRoomCode,
                            activeOnlineRoom = if (wasActive) null else state.activeOnlineRoom,
                            isDiceRolling = if (wasActive) false else state.isDiceRolling,
                            isTurnTransitioning = if (wasActive) false else state.isTurnTransitioning,
                            currentScreen = if (wasActive) AppScreen.HOME else state.currentScreen,
                            snackMessage = "Room $roomCode deleted."
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isOnlineBusy = false,
                            snackMessage = err.message ?: "Could not delete room."
                        )
                    }
                }
        }
    }

    private fun rollOnlineDice() {
        val room = _uiState.value.activeOnlineRoom ?: return
        val repo = roomRepository ?: return
        val uid = attachedUserId ?: return
        if (room.status != RoomStatus.PLAYING) return
        val active = room.activePlayer ?: return
        val isAuthorized = active.uid == uid || (room.hostUid == uid && !room.isPlayerConnected(active.uid))
        if (!isAuthorized) {
            _uiState.update { it.copy(snackMessage = "Waiting for ${active.name}'s turn.") }
            return
        }
        if (room.gameType == GameType.LUDO && room.ludoState?.awaitingMoveSelection == true) return

        cancelTurnTransition()
        turnTransitionJob = viewModelScope.launch {
            soundManager.playDiceRoll()
            _uiState.update { it.copy(isDiceRolling = true, isTurnTransitioning = true) }
            repeat(6) {
                _uiState.update { it.copy(rollingFaceValue = (1..6).random()) }
                delay(65L)
            }

            if (room.gameType == GameType.LUDO) {
                val ludo = room.ludoState ?: run {
                    _uiState.update { it.copy(isDiceRolling = false, isTurnTransitioning = false) }
                    return@launch
                }
                val outcome = LudoEngine.rollDice(
                    players = room.players,
                    currentTurnIndex = room.currentTurnIndex,
                    state = ludo,
                    pendingTestRolls = if (room.adminTestEnabled) room.pendingTestRolls else emptyMap()
                )
                _uiState.update { it.copy(isDiceRolling = false, rollingFaceValue = outcome.diceValue) }
                delay(200L)
                playLudoSound(outcome.eventType)
                val res = repo.commitTurn(
                    roomCode = room.referenceCode,
                    expectedTurnNonce = room.turnNonce,
                    gameStateMap = outcome.newState.toFirestoreMap(),
                    nextTurnIndex = outcome.nextTurnIndex,
                    lastDice = outcome.diceValue,
                    turnsDelta = outcome.turnsDelta,
                    roundsDelta = outcome.roundsDelta,
                    consumedTestRollKey = outcome.consumedTestRollKey,
                    winner = outcome.winnerPlayer,
                    actionLog = outcome.message
                )
                if (res.isFailure) {
                    _uiState.update {
                        it.copy(
                            isTurnTransitioning = false,
                            snackMessage = res.exceptionOrNull()?.message ?: "Turn could not sync."
                        )
                    }
                } else {
                    val waitMs = when {
                        outcome.winnerPlayer != null -> 0L
                        outcome.newState.awaitingMoveSelection -> 140L
                        outcome.movedTokenIndex >= 0 -> ludoHopDurationMs(outcome.movedFromSteps, outcome.movedToSteps) + 380L
                        else -> 500L
                    }
                    if (waitMs > 0L) delay(waitMs)
                    _uiState.update { it.copy(isTurnTransitioning = false) }
                }
            } else {
                val snakes = room.snakesState ?: run {
                    _uiState.update { it.copy(isDiceRolling = false, isTurnTransitioning = false) }
                    return@launch
                }
                val outcome = SnakesEngine.rollAndMove(
                    players = room.players,
                    currentTurnIndex = room.currentTurnIndex,
                    state = snakes,
                    pendingTestRolls = if (room.adminTestEnabled) room.pendingTestRolls else emptyMap(),
                    extraRollOnSix = room.extraRollOnSix
                )
                _uiState.update { it.copy(isDiceRolling = false, rollingFaceValue = outcome.diceValue) }
                delay(200L)
                playSnakesSound(outcome.eventType)
                val res = repo.commitTurn(
                    roomCode = room.referenceCode,
                    expectedTurnNonce = room.turnNonce,
                    gameStateMap = outcome.newState.toFirestoreMap(),
                    nextTurnIndex = outcome.nextTurnIndex,
                    lastDice = outcome.diceValue,
                    turnsDelta = outcome.turnsDelta,
                    roundsDelta = outcome.roundsDelta,
                    consumedTestRollKey = outcome.consumedTestRollKey,
                    winner = outcome.winnerPlayer,
                    actionLog = outcome.message
                )
                if (res.isFailure) {
                    _uiState.update {
                        it.copy(
                            isTurnTransitioning = false,
                            snackMessage = res.exceptionOrNull()?.message ?: "Turn could not sync."
                        )
                    }
                } else {
                    if (outcome.winnerPlayer == null) delay(820L)
                    _uiState.update { it.copy(isTurnTransitioning = false) }
                }
            }
        }
    }

    private fun leaveCurrentOnlineRoom() {
        val code = _uiState.value.activeRoomCode
        val repo = roomRepository
        roomObserverJob?.cancel()
        roomObserverJob = null
        if (code != null && repo != null) {
            viewModelScope.launch { repo.updatePresence(code, false) }
        }
        _uiState.update {
            it.copy(
                activeRoomCode = null,
                activeOnlineRoom = null,
                adminSession = AdminSessionState(unlocked = false)
            )
        }
    }

    private fun playLudoSound(event: LudoEventType) {
        when (event) {
            LudoEventType.WIN -> soundManager.playWin()
            LudoEventType.CAPTURE -> soundManager.playCapture()
            LudoEventType.HOME -> soundManager.playHome()
            LudoEventType.DEPLOY, LudoEventType.MOVE -> soundManager.playMove()
            LudoEventType.TRIPLE_SIX_PENALTY, LudoEventType.SKIP -> soundManager.playSnake()
            LudoEventType.AWAIT_SELECTION -> soundManager.playClick()
        }
    }

    private fun playSnakesSound(event: SnakesEventType) {
        when (event) {
            SnakesEventType.WIN -> soundManager.playWin()
            SnakesEventType.LADDER -> soundManager.playLadder()
            SnakesEventType.SNAKE -> soundManager.playSnake()
            SnakesEventType.MOVE -> soundManager.playMove()
            SnakesEventType.OVERSHOOT -> soundManager.playClick()
        }
    }

    fun getCurrentUserId(): String? = attachedUserId
}
