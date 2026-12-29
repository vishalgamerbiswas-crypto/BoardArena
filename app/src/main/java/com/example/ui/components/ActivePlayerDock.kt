package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.game.GameType
import com.example.game.LudoBoardLayout
import com.example.game.PlayerInfo
import com.example.game.RoomStatus

/**
 * Determines whether the untouched DiceView sits on the LEFT or RIGHT
 * beside the compact active player indicator, matching the active player's board side.
 */
fun isDiceOnLeftForPlayer(
    gameType: GameType,
    totalPlayers: Int,
    activePlayerIndex: Int,
    activePlayer: PlayerInfo?
): Boolean {
    if (activePlayer == null) return false
    return if (gameType == GameType.LUDO) {
        val layout = LudoBoardLayout.forPlayerCount(totalPlayers)
        if (layout == LudoBoardLayout.SQUARE) {
            activePlayer.seatIndex == 0 || activePlayer.seatIndex == 3
        } else {
            activePlayer.seatIndex in listOf(2, 3, 4)
        }
    } else {
        activePlayerIndex % 2 == 0
    }
}

@Composable
fun ActivePlayerDock(
    gameType: GameType,
    players: List<PlayerInfo>,
    activePlayerIndex: Int,
    actionLog: String,
    status: RoomStatus,
    canAct: Boolean,
    isRolling: Boolean,
    isTransitioning: Boolean,
    awaitingTokenTap: Boolean,
    diceContent: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val activePlayer = players.getOrNull(activePlayerIndex)
    val accentColor = activePlayer?.color?.color ?: MaterialTheme.colorScheme.primary
    val accentOnColor = if (accentColor.luminance() > 0.55f) Color(0xFF14181F) else Color.White
    val diceOnLeft = isDiceOnLeftForPlayer(gameType, players.size, activePlayerIndex, activePlayer)

    val animatedAccent by animateColorAsState(
        targetValue = accentColor,
        animationSpec = tween(260),
        label = "dock_accent"
    )

    val pulseTransition = rememberInfiniteTransition(label = "turn_badge_pulse")
    val glowAlpha by pulseTransition.animateFloat(
        initialValue = 0.28f,
        targetValue = if (canAct && status == RoomStatus.PLAYING && !isTransitioning) 0.85f else 0.24f,
        animationSpec = infiniteRepeatable(
            animation = tween(780, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "badge_glow"
    )

    val turnTagText = when {
        status == RoomStatus.FINISHED -> "DONE"
        isRolling -> "ROLLING"
        isTransitioning -> "MOVING"
        awaitingTokenTap && canAct -> "TAP TOKEN"
        canAct -> "YOUR TURN"
        else -> "WAIT"
    }

    val compactStatus = when {
        status == RoomStatus.FINISHED -> "Match complete"
        isRolling -> "Rolling dice…"
        isTransitioning -> "Moving…"
        awaitingTokenTap && canAct -> "Pick a glowing token"
        awaitingTokenTap -> "Choosing token…"
        canAct -> "Tap dice"
        else -> actionLog.take(36)
    }

    // Ultra-compact dark-blue floating bar (replaces oversized grey surface panel)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        AnimatedContent(
            targetState = Triple(activePlayerIndex, diceOnLeft, activePlayer?.color?.name ?: ""),
            transitionSpec = {
                val dir = if (targetState.second) -1 else 1
                (fadeIn(tween(220)) + slideInHorizontally(tween(240)) { full -> dir * full / 10 })
                    .togetherWith(
                        fadeOut(tween(160)) + slideOutHorizontally(tween(180)) { full -> -dir * full / 10 }
                    )
            },
            label = "active_player_dock_shift"
        ) { _ ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (diceOnLeft) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.testTag("dice_dock_left")
                    ) {
                        diceContent()
                    }
                }

                // Compact Dark-Navy Active Player Card matching BoardArena blue theme
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.Transparent,
                    border = BorderStroke(
                        width = 1.5.dp,
                        color = animatedAccent.copy(alpha = glowAlpha)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    animatedAccent.copy(alpha = 0.24f),
                                    Color(0xFF101B30)
                                )
                            )
                        )
                        .testTag("active_player_card")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(animatedAccent.copy(alpha = glowAlpha * 0.36f))
                            )
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(animatedAccent)
                                    .border(2.dp, Color.White, CircleShape)
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = activePlayer?.name ?: "—",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Surface(
                                    shape = RoundedCornerShape(5.dp),
                                    color = animatedAccent.copy(alpha = if (canAct && status == RoomStatus.PLAYING) 0.92f else 0.35f)
                                ) {
                                    Text(
                                        text = turnTagText,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (canAct && status == RoomStatus.PLAYING) accentOnColor else Color.White,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${activePlayer?.color?.displayName ?: ""} • $compactStatus",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFB8C7E0),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (!diceOnLeft) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.testTag("dice_dock_right")
                    ) {
                        diceContent()
                    }
                }
            }
        }
    }
}
