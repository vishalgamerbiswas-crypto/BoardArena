package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.game.GameType
import com.example.game.LudoBoardState
import com.example.game.PlayerInfo
import com.example.game.SnakesBoardState
import com.example.ui.theme.ArenaEmerald

@Composable
fun PlayerTurnStrip(
    players: List<PlayerInfo>,
    activePlayerIndex: Int,
    gameType: GameType,
    ludoState: LudoBoardState?,
    snakesState: SnakesBoardState?,
    showConnectionDots: Boolean,
    connectedUids: List<String> = emptyList(),
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    LaunchedEffect(activePlayerIndex, players.size) {
        if (activePlayerIndex in players.indices) {
            listState.animateScrollToItem(activePlayerIndex)
        }
    }

    LazyRow(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(players, key = { _, p -> "${p.uid}_${p.color.name}" }) { index, player ->
            val isActive = index == activePlayerIndex
            val isOnline = !showConnectionDots || connectedUids.contains(player.uid)
            val borderColor by animateColorAsState(
                targetValue = if (isActive) player.color.color else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                label = "player_border"
            )
            val progressText = if (gameType == GameType.LUDO) {
                val home = ludoState?.finishedCount(player.color) ?: 0
                "$home/4 Home"
            } else {
                val sq = snakesState?.positionFor(player.color) ?: 0
                if (sq == 0) "Start" else "Sq $sq"
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isActive) {
                    player.color.color.copy(alpha = 0.18f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.72f)
                },
                modifier = Modifier
                    .alpha(if (isActive) 1f else 0.72f)
                    .border(
                        width = if (isActive) 2.dp else 1.dp,
                        color = borderColor,
                        shape = RoundedCornerShape(12.dp)
                    )
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Box(contentAlignment = Alignment.BottomEnd) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(player.color.color)
                                .border(1.5.dp, Color.White, CircleShape)
                        )
                        if (showConnectionDots) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (isOnline) ArenaEmerald else Color(0xFF94A3B8))
                                    .border(1.dp, MaterialTheme.colorScheme.surface, CircleShape)
                            )
                        }
                    }
                    Spacer(Modifier.width(7.dp))
                    Column {
                        Text(
                            text = player.name,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${player.color.displayName} • $progressText",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
