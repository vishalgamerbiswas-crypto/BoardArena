package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.RoomRepository
import com.example.data.SettingsStore
import com.example.data.SoundManager
import com.example.game.AppScreen
import com.example.game.GameMode
import com.example.game.RoomStatus
import com.example.ui.components.InGameSettingsSheet
import com.example.ui.screens.GameScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.OfflineSetupScreen
import com.example.ui.screens.OnlineEntryScreen
import com.example.ui.screens.OnlineLobbyScreen
import com.example.ui.theme.BoardArenaTheme
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.BoardArenaViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BoardArenaRoot()
        }
    }
}

@Composable
private fun BoardArenaRoot() {
    val context = LocalContext.current
    val viewModel: BoardArenaViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                BoardArenaViewModel(
                    settingsStore = SettingsStore(app),
                    soundManager = SoundManager()
                )
            }
        }
    )

    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // Reactive Firebase Auth state observer (online rooms gated behind Google Sign-In)
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(currentUser?.uid) {
        val user = currentUser
        if (user != null) {
            val dbId = context.applicationContext.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(dbId)
            viewModel.attachOnlineRepository(user.uid, RoomRepository(db, Firebase.auth))
        } else {
            viewModel.detachOnlineRepository()
        }
    }

    BoardArenaTheme(themeMode = prefs.themeMode) {
        Crossfade(targetState = uiState.currentScreen, label = "screen_transition") { screen ->
            when (screen) {
                AppScreen.HOME -> {
                    HomeScreen(
                        themeMode = prefs.themeMode,
                        currentUserId = currentUser?.uid,
                        myRooms = uiState.myRooms,
                        snackMessage = uiState.snackMessage,
                        onClearSnack = { viewModel.clearSnack() },
                        onToggleTheme = {
                            val next = when (prefs.themeMode) {
                                ThemeMode.DARK -> ThemeMode.LIGHT
                                ThemeMode.LIGHT -> ThemeMode.DARK
                                ThemeMode.SYSTEM -> ThemeMode.LIGHT
                            }
                            viewModel.setThemeMode(next)
                        },
                        onOpenSettings = { viewModel.openSettingsSheet(0) },
                        onPlayOffline = { viewModel.openOfflineSetup(it) },
                        onPlayOnline = { viewModel.openOnlineEntry(it) },
                        onReconnectRoom = { viewModel.reconnectToRoom(it) },
                        onDeleteRoom = { code -> viewModel.deleteOnlineRoom(code) }
                    )
                }

                AppScreen.OFFLINE_SETUP -> {
                    OfflineSetupScreen(
                        setup = uiState.offlineSetup,
                        onBack = { viewModel.navigateBack() },
                        onCountChange = { viewModel.updateOfflinePlayerCount(it) },
                        onNameChange = { idx, name -> viewModel.updateOfflinePlayerName(idx, name) },
                        onShuffleColors = { viewModel.reshuffleOfflineColors() },
                        onExtraRollChange = { viewModel.setExtraRollOnSix(it) },
                        onStartMatch = { viewModel.startOfflineMatch() }
                    )
                }

                AppScreen.ONLINE_ENTRY -> {
                    OnlineEntryScreen(
                        initialGameType = uiState.selectedGameType,
                        currentUser = currentUser,
                        defaultPlayerName = prefs.playerName,
                        myRooms = uiState.myRooms,
                        isBusy = uiState.isOnlineBusy,
                        errorMessage = uiState.onlineError,
                        onBack = { viewModel.navigateBack() },
                        onCreateRoom = { gt, max, name, isTest ->
                            viewModel.setPlayerName(name)
                            viewModel.createOnlineRoom(gt, max, name, isTest)
                        },
                        onJoinRoom = { code, name ->
                            viewModel.setPlayerName(name)
                            viewModel.joinOnlineRoom(code, name)
                        },
                        onDeleteRoom = { code -> viewModel.deleteOnlineRoom(code) },
                        onAuthSuccess = {
                            currentUser = Firebase.auth.currentUser
                        },
                        onSignOut = {
                            viewModel.detachOnlineRepository()
                            currentUser = null
                        }
                    )
                }

                AppScreen.ONLINE_LOBBY -> {
                    val room = uiState.activeOnlineRoom
                    if (room != null && currentUser != null) {
                        OnlineLobbyScreen(
                            room = room,
                            currentUserId = currentUser!!.uid,
                            isBusy = uiState.isOnlineBusy,
                            onBack = { viewModel.navigateBack() },
                            onStartMatch = { viewModel.startOnlineMatch() }
                        )
                    } else {
                        LaunchedEffect(Unit) { viewModel.navigateBack() }
                    }
                }

                AppScreen.GAMEPLAY -> {
                    if (uiState.activeMode == GameMode.OFFLINE) {
                        val match = uiState.offlineMatch
                        if (match != null) {
                            GameScreen(
                                gameType = match.gameType,
                                gameMode = GameMode.OFFLINE,
                                roomCode = null,
                                matchNumber = match.matchNumber,
                                players = match.players,
                                connectedUids = emptyList(),
                                activePlayerIndex = match.currentTurnIndex,
                                ludoState = match.ludoState,
                                snakesState = match.snakesState,
                                lastDice = match.lastDice,
                                isRolling = uiState.isDiceRolling,
                                isTransitioning = uiState.isTurnTransitioning,
                                rollingFaceValue = uiState.rollingFaceValue,
                                completedTurns = match.completedTurns,
                                completedRounds = match.completedRounds,
                                status = match.status,
                                winnerUid = match.winner?.uid ?: "",
                                winnerName = match.winner?.name ?: "",
                                actionLog = match.lastActionLog,
                                canAct = true,
                                isHostOrOffline = true,
                                hapticsEnabled = prefs.hapticsEnabled,
                                snackMessage = uiState.snackMessage,
                                onClearSnack = { viewModel.clearSnack() },
                                onRollDice = { viewModel.rollDice() },
                                onLudoTokenTap = { viewModel.selectLudoToken(it) },
                                onOpenSettings = { viewModel.openSettingsSheet(0) },
                                onResetMatch = { viewModel.resetOfflineMatch() },
                                onBack = { viewModel.navigateBack() }
                            )
                        }
                    } else {
                        val room = uiState.activeOnlineRoom
                        val uid = currentUser?.uid ?: ""
                        if (room != null) {
                            val active = room.activePlayer
                            val canAct = active != null && (
                                active.uid == uid || (room.hostUid == uid && !room.isPlayerConnected(active.uid))
                            )
                            GameScreen(
                                gameType = room.gameType,
                                gameMode = GameMode.ONLINE,
                                roomCode = room.referenceCode,
                                matchNumber = room.matchNumber,
                                players = room.players,
                                connectedUids = room.connectedUids,
                                activePlayerIndex = room.currentTurnIndex,
                                ludoState = room.ludoState,
                                snakesState = room.snakesState,
                                lastDice = room.lastDice,
                                isRolling = uiState.isDiceRolling,
                                isTransitioning = uiState.isTurnTransitioning,
                                rollingFaceValue = uiState.rollingFaceValue,
                                completedTurns = room.completedTurns,
                                completedRounds = room.completedRounds,
                                status = room.status,
                                winnerUid = room.winnerUid,
                                winnerName = room.winnerName,
                                actionLog = room.lastActionLog,
                                canAct = canAct,
                                isHostOrOffline = room.hostUid == uid,
                                hapticsEnabled = prefs.hapticsEnabled,
                                snackMessage = uiState.snackMessage,
                                onClearSnack = { viewModel.clearSnack() },
                                onRollDice = { viewModel.rollDice() },
                                onLudoTokenTap = { viewModel.selectLudoToken(it) },
                                onOpenSettings = { viewModel.openSettingsSheet(0) },
                                onResetMatch = { viewModel.resetOnlineMatch() },
                                onBack = { viewModel.navigateBack() }
                            )
                        }
                    }
                }
            }
        }

        if (uiState.showSettingsSheet) {
            val isOffline = uiState.activeMode == GameMode.OFFLINE
            val onlineRoom = uiState.activeOnlineRoom
            val offlineMatch = uiState.offlineMatch
            val uid = currentUser?.uid ?: ""
            val activeGameType = when {
                uiState.currentScreen == AppScreen.GAMEPLAY && isOffline -> offlineMatch?.gameType ?: uiState.selectedGameType
                uiState.currentScreen == AppScreen.GAMEPLAY && !isOffline -> onlineRoom?.gameType ?: uiState.selectedGameType
                else -> uiState.selectedGameType
            }
            val sheetPlayers = when {
                uiState.currentScreen == AppScreen.GAMEPLAY && isOffline -> offlineMatch?.players ?: emptyList()
                uiState.currentScreen == AppScreen.GAMEPLAY && !isOffline -> onlineRoom?.players ?: emptyList()
                else -> emptyList()
            }
            val activeIdx = if (isOffline) offlineMatch?.currentTurnIndex ?: 0 else onlineRoom?.currentTurnIndex ?: 0
            val turns = if (isOffline) offlineMatch?.completedTurns ?: 0 else onlineRoom?.completedTurns ?: 0
            val rounds = if (isOffline) offlineMatch?.completedRounds ?: 0 else onlineRoom?.completedRounds ?: 0
            val pendingTests = if (isOffline) offlineMatch?.pendingTestRolls ?: emptyMap() else onlineRoom?.pendingTestRolls ?: emptyMap()
            val extraSix = if (isOffline) offlineMatch?.extraRollOnSix ?: prefs.extraRollOnSixSnakes else onlineRoom?.extraRollOnSix ?: prefs.extraRollOnSixSnakes
            val isHost = !isOffline && onlineRoom?.hostUid == uid
            val onlineTestAuthorized = isHost && (onlineRoom?.adminTestEnabled == true)

            InGameSettingsSheet(
                gameType = activeGameType,
                gameMode = if (uiState.currentScreen == AppScreen.GAMEPLAY) uiState.activeMode else GameMode.OFFLINE,
                players = sheetPlayers,
                activePlayerIndex = activeIdx,
                completedTurns = turns,
                completedRounds = rounds,
                pendingTestRolls = pendingTests,
                extraRollOnSix = extraSix,
                themeMode = prefs.themeMode,
                soundEnabled = prefs.soundEnabled,
                hapticsEnabled = prefs.hapticsEnabled,
                isAdminUnlocked = uiState.adminSession.unlocked,
                adminPasswordError = uiState.adminSession.passwordError,
                onlineTestAuthorized = onlineTestAuthorized,
                isOnlineHost = isHost,
                onlineRoomIsTestMode = onlineRoom?.adminTestEnabled == true,
                selectedTab = uiState.activeSettingsTab,
                onSelectTab = { viewModel.selectSettingsTab(it) },
                onThemeChange = { viewModel.setThemeMode(it) },
                onSoundChange = { viewModel.setSoundEnabled(it) },
                onHapticsChange = { viewModel.setHapticsEnabled(it) },
                onExtraRollChange = { viewModel.setExtraRollOnSix(it) },
                isInActiveMatch = uiState.currentScreen == AppScreen.GAMEPLAY,
                onLeaveGame = { viewModel.navigateBack() },
                onVerifyAdminPassword = { viewModel.submitAdminPassword(it) },
                onApplyTestRoll = { color, dice -> viewModel.applyAdminTestRoll(color, dice) },
                onCancelTestRoll = { color -> viewModel.cancelAdminTestRoll(color) },
                onLockAdmin = { viewModel.resetAdminAccess() },
                onDismiss = { viewModel.closeSettingsSheet() }
            )
        }
    }
}
