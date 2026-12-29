package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.game.GameMode
import com.example.game.GameType
import com.example.game.LudoBoardLayout
import com.example.game.LudoBoardState
import com.example.game.MatchStandings
import com.example.game.PlayerInfo
import com.example.game.RoomStatus
import com.example.game.SnakesBoardState
import com.example.ui.components.ActivePlayerDock
import com.example.ui.components.DiceView
import com.example.ui.components.LudoBoardCanvas
import com.example.ui.components.PlayerTurnStrip
import com.example.ui.components.SnakesBoardCanvas
import com.example.ui.components.WinnerCelebrationOverlay
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun GameScreen(
    gameType: GameType,
    gameMode: GameMode,
    roomCode: String?,
    matchNumber: Int = 1,
    players: List<PlayerInfo>,
    connectedUids: List<String>,
    activePlayerIndex: Int,
    ludoState: LudoBoardState?,
    snakesState: SnakesBoardState?,
    lastDice: Int,
    isRolling: Boolean,
    isTransitioning: Boolean = false,
    rollingFaceValue: Int,
    completedTurns: Int,
    completedRounds: Int,
    status: RoomStatus,
    winnerUid: String = "",
    winnerName: String,
    actionLog: String,
    canAct: Boolean,
    isHostOrOffline: Boolean,
    hapticsEnabled: Boolean,
    snackMessage: String?,
    onClearSnack: () -> Unit,
    onRollDice: () -> Unit,
    onLudoTokenTap: (Int) -> Unit,
    onOpenSettings: () -> Unit,
    onResetMatch: () -> Unit,
    onBack: () -> Unit
) {
    // Prevent accidental back navigation during an ongoing match (opens Settings -> Leave Game with YES/NO)
    BackHandler {
        if (status == RoomStatus.FINISHED) {
            onBack()
        } else {
            onOpenSettings()
        }
    }

    val haptics = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }
    val activePlayer = players.getOrNull(activePlayerIndex)
    val awaitingTokenTap = gameType == GameType.LUDO && (ludoState?.awaitingMoveSelection == true)

    val resolvedWinner = remember(players, winnerUid, winnerName, activePlayer, status) {
        if (status == RoomStatus.FINISHED) {
            MatchStandings.resolveWinner(players, winnerUid, winnerName) ?: activePlayer
        } else {
            null
        }
    }
    val standings = remember(gameType, players, winnerUid, winnerName, ludoState, snakesState, status) {
        if (status == RoomStatus.FINISHED) {
            MatchStandings.compute(
                gameType = gameType,
                players = players,
                winnerUid = winnerUid.ifBlank { resolvedWinner?.uid ?: "" },
                winnerName = winnerName.ifBlank { resolvedWinner?.name ?: "" },
                ludoState = ludoState,
                snakesState = snakesState
            )
        } else {
            emptyList()
        }
    }
    val celebrationMatchKey = "${roomCode ?: "offline"}_${gameType.name}_m${matchNumber}_t$completedTurns"

    LaunchedEffect(snackMessage) {
        if (!snackMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(snackMessage)
            onClearSnack()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .align(Alignment.TopCenter),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Ultra-slim top bar: compact title/status + Settings icon ONLY (no Back button, maximizes board space!)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 0.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = gameType.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (roomCode != null) {
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Text(
                                    text = roomCode,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        val layoutTag = if (gameType == GameType.LUDO) {
                            "${LudoBoardLayout.forPlayerCount(players.size).displayName.removeSuffix(" Board")} • "
                        } else {
                            ""
                        }
                        Text(
                            text = "${layoutTag}R${completedRounds + 1} • T$completedTurns",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("in_game_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Open in-game settings"
                        )
                    }
                }

                // Almost Full-Screen Board Area (minimal margins, keeps exact proportions)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    if (gameType == GameType.LUDO && ludoState != null) {
                        LudoBoardCanvas(
                            players = players,
                            boardState = ludoState,
                            activePlayerIndex = activePlayerIndex,
                            canInteract = canAct && status == RoomStatus.PLAYING && !isRolling && !isTransitioning,
                            connectedUids = connectedUids,
                            showConnectionDots = gameMode == GameMode.ONLINE,
                            onTokenTapped = { idx ->
                                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onLudoTokenTap(idx)
                            }
                        )
                    } else if (gameType == GameType.SNAKES_LADDERS && snakesState != null) {
                        SnakesBoardCanvas(
                            players = players,
                            boardState = snakesState,
                            activePlayerIndex = activePlayerIndex
                        )
                    }
                }

                // Compact auto-scrolling player roster above dock for Snakes & Ladders
                if (gameType == GameType.SNAKES_LADDERS) {
                    PlayerTurnStrip(
                        players = players,
                        activePlayerIndex = activePlayerIndex,
                        gameType = gameType,
                        ludoState = ludoState,
                        snakesState = snakesState,
                        showConnectionDots = gameMode == GameMode.ONLINE,
                        connectedUids = connectedUids,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                }

                // Compact Dark-Navy Active Player Card + untouched existing DiceView
                ActivePlayerDock(
                    gameType = gameType,
                    players = players,
                    activePlayerIndex = activePlayerIndex,
                    actionLog = actionLog,
                    status = status,
                    canAct = canAct,
                    isRolling = isRolling,
                    isTransitioning = isTransitioning,
                    awaitingTokenTap = awaitingTokenTap,
                    diceContent = {
                        // Existing DiceView preserved UNTOUCHED
                        DiceView(
                            value = if (isRolling) rollingFaceValue else lastDice,
                            accentColor = activePlayer?.color?.color ?: MaterialTheme.colorScheme.primary,
                            isRolling = isRolling,
                            enabled = canAct && status == RoomStatus.PLAYING && !awaitingTokenTap && !isTransitioning,
                            size = 76.dp,
                            onClick = {
                                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onRollDice()
                            }
                        )
                    }
                )
            }

            // Winner Celebration Overlay with one-shot party-popper confetti, actual winner color, top-3 podium & compact buttons
            WinnerCelebrationOverlay(
                visible = status == RoomStatus.FINISHED,
                matchKey = celebrationMatchKey,
                winnerPlayer = resolvedWinner,
                fallbackWinnerName = winnerName.ifBlank { activePlayer?.name ?: "Champion" },
                standings = standings,
                completedRounds = completedRounds,
                completedTurns = completedTurns,
                isHostOrOffline = isHostOrOffline,
                onRematch = onResetMatch,
                onMainMenu = onBack,
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}
