package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.LeaderboardEntry
import com.example.game.PlayerColor
import com.example.game.PlayerInfo
import com.example.ui.theme.ArenaGold
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private data class ConfettiParticle(
    val originX: Float, // 0f..1f (left or right party popper)
    val originY: Float,
    val vx: Float,      // normalized velocity X
    val vy: Float,      // normalized velocity Y (negative = upward burst)
    val spinSpeed: Float,
    val initialAngle: Float,
    val widthPx: Float,
    val heightPx: Float,
    val color: Color,
    val isCircle: Boolean
)

private val CONFETTI_COLORS = listOf(
    Color(0xFFF43F5E), // Coral Red
    Color(0xFF3B82F6), // Bright Blue
    Color(0xFF10B981), // Emerald
    Color(0xFFF0B429), // Arena Gold
    Color(0xFFA855F7), // Violet
    Color(0xFF14B8A6), // Teal
    Color(0xFFF97316), // Amber Orange
    Color(0xFFEC4899)  // Rose Pink
)

private val SilverMedalColor = Color(0xFFC0CBD9)
private val BronzeMedalColor = Color(0xFFD68D54)

@Composable
fun WinnerCelebrationOverlay(
    visible: Boolean,
    matchKey: String,
    winnerPlayer: PlayerInfo?,
    fallbackWinnerName: String,
    standings: List<LeaderboardEntry>,
    completedRounds: Int,
    completedTurns: Int,
    isHostOrOffline: Boolean,
    onRematch: () -> Unit,
    onMainMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    val winnerColor: Color = winnerPlayer?.color?.color ?: ArenaGold
    val winnerOnColor: Color = if (winnerColor.luminance() > 0.55f) Color(0xFF14181F) else Color.White
    val displayWinnerName = winnerPlayer?.name?.ifBlank { fallbackWinnerName } ?: fallbackWinnerName.ifBlank { "Champion" }
    val displayColorName = winnerPlayer?.color?.displayName

    // Deterministic one-shot confetti burst per match finish
    val particles = remember(matchKey) {
        val rng = Random(matchKey.hashCode().takeIf { it != 0 } ?: 42)
        List(76) { idx ->
            val fromLeft = idx % 2 == 0
            val baseAngle = if (fromLeft) {
                (-78.0 + rng.nextDouble() * 52.0) * PI / 180.0
            } else {
                (-102.0 - rng.nextDouble() * 52.0) * PI / 180.0
            }
            val speed = 0.55f + rng.nextFloat() * 0.95f
            ConfettiParticle(
                originX = if (fromLeft) 0.08f else 0.92f,
                originY = 0.44f + rng.nextFloat() * 0.08f,
                vx = (cos(baseAngle) * speed).toFloat(),
                vy = (sin(baseAngle) * speed * 1.18f).toFloat(),
                spinSpeed = (rng.nextFloat() - 0.5f) * 720f,
                initialAngle = rng.nextFloat() * 360f,
                widthPx = 9f + rng.nextFloat() * 11f,
                heightPx = 5f + rng.nextFloat() * 8f,
                color = if (idx % 5 == 0) winnerColor else CONFETTI_COLORS[idx % CONFETTI_COLORS.size],
                isCircle = idx % 4 == 0
            )
        }
    }

    val confettiProgress = remember(matchKey) { Animatable(0f) }
    val trophyScale = remember(matchKey) { Animatable(0.35f) }
    val popperBounce = remember(matchKey) { Animatable(0f) }

    // Trigger celebration strictly ONCE per finished match key
    LaunchedEffect(visible, matchKey) {
        if (visible) {
            confettiProgress.snapTo(0f)
            trophyScale.snapTo(0.35f)
            popperBounce.snapTo(0f)
            trophyScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow)
            )
            popperBounce.animateTo(
                targetValue = 1f,
                animationSpec = tween(420, easing = FastOutSlowInEasing)
            )
            confettiProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 2800, easing = LinearEasing)
            )
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(260)) + scaleIn(initialScale = 0.90f, animationSpec = spring(dampingRatio = 0.72f)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xD9070D18))
                .padding(horizontal = 16.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            // One-shot Party-Popper Confetti Canvas behind/around the card
            if (confettiProgress.value in 0.001f..0.999f) {
                val t = confettiProgress.value
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val gravity = 1.65f
                    particles.forEach { p ->
                        val px = (p.originX + p.vx * t * 0.75f) * size.width
                        val py = (p.originY + p.vy * t * 0.65f + 0.5f * gravity * t * t * 0.78f) * size.height
                        val fade = ((1f - t) / 0.28f).coerceIn(0f, 1f)
                        if (py <= size.height + 40f && fade > 0f) {
                            val angle = p.initialAngle + p.spinSpeed * t
                            rotate(degrees = angle, pivot = Offset(px, py)) {
                                if (p.isCircle) {
                                    drawCircle(
                                        color = p.color.copy(alpha = fade),
                                        radius = p.heightPx * 0.6f,
                                        center = Offset(px, py)
                                    )
                                } else {
                                    drawRect(
                                        color = p.color.copy(alpha = fade),
                                        topLeft = Offset(px - p.widthPx / 2f, py - p.heightPx / 2f),
                                        size = Size(p.widthPx, p.heightPx)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Victory Card tinted with the ACTUAL WINNER's color
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(2.dp, winnerColor.copy(alpha = 0.85f)),
                tonalElevation = 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 400.dp)
                    .heightIn(max = 680.dp)
                    .testTag("winner_celebration_card")
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Header Trophy with actual winner color halo & subtle party-popper accents
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(86.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(92.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        colors = listOf(
                                            winnerColor.copy(alpha = 0.42f),
                                            winnerColor.copy(alpha = 0.08f),
                                            Color.Transparent
                                        )
                                    )
                                )
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Celebration,
                                contentDescription = null,
                                tint = winnerColor.copy(alpha = 0.85f),
                                modifier = Modifier
                                    .size(26.dp)
                                    .graphicsLayer {
                                        scaleX = -1f * (0.7f + 0.3f * popperBounce.value)
                                        scaleY = 0.7f + 0.3f * popperBounce.value
                                    }
                            )
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(66.dp)
                                    .graphicsLayer {
                                        scaleX = trophyScale.value
                                        scaleY = trophyScale.value
                                    }
                                    .clip(CircleShape)
                                    .background(winnerColor.copy(alpha = 0.18f))
                                    .border(2.5.dp, winnerColor, CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.EmojiEvents,
                                    contentDescription = "Winner trophy",
                                    tint = winnerColor,
                                    modifier = Modifier.size(38.dp)
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.Celebration,
                                contentDescription = null,
                                tint = winnerColor.copy(alpha = 0.85f),
                                modifier = Modifier
                                    .size(26.dp)
                                    .graphicsLayer {
                                        scaleX = 0.7f + 0.3f * popperBounce.value
                                        scaleY = 0.7f + 0.3f * popperBounce.value
                                    }
                            )
                        }
                    }

                    // Winner Label + Actual Name + Actual Color Badge
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = "WINNER!",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 2.sp,
                            color = winnerColor
                        )
                        Text(
                            text = displayWinnerName,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("winner_name_text")
                        )
                        if (displayColorName != null) {
                            Surface(
                                shape = RoundedCornerShape(50.dp),
                                color = winnerColor,
                                modifier = Modifier.testTag("winner_color_badge")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(winnerOnColor.copy(alpha = 0.9f))
                                    )
                                    Text(
                                        text = "$displayColorName Player",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = winnerOnColor
                                    )
                                }
                            }
                        }
                        Text(
                            text = "Finished in ${completedRounds + 1} ${if (completedRounds + 1 == 1) "round" else "rounds"} • $completedTurns turns",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }

                    // Dynamic Podium (2 players -> 2 positions; 3+ players -> top 3)
                    val podiumEntries = standings.take(3)
                    if (podiumEntries.isNotEmpty()) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("winner_leaderboard")
                        ) {
                            Text(
                                text = "PODIUM",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.2.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp, start = 2.dp)
                            )
                            podiumEntries.forEach { entry ->
                                LeaderboardRowCard(entry = entry)
                            }
                        }
                    }

                    Text(
                        text = "Admin access has been reset for security.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center
                    )

                    // Compact Rematch & Back to Main Menu buttons
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp)
                    ) {
                        if (isHostOrOffline) {
                            Button(
                                onClick = onRematch,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = winnerColor,
                                    contentColor = winnerOnColor
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(0.9f)
                                    .height(48.dp)
                                    .testTag("play_again_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "Rematch",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onMainMenu,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1.1f)
                                .height(48.dp)
                                .testTag("winner_home_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "Back to Main Menu",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LeaderboardRowCard(entry: LeaderboardEntry) {
    val rankAccent = when (entry.rank) {
        1 -> entry.player.color.color
        2 -> SilverMedalColor
        3 -> BronzeMedalColor
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val medalEmoji = when (entry.rank) {
        1 -> "🥇"
        2 -> "🥈"
        3 -> "🥉"
        else -> "${entry.rank}."
    }
    val rankTitle = when (entry.rank) {
        1 -> "FIRST PLACE"
        2 -> "SECOND PLACE"
        3 -> "THIRD PLACE"
        else -> "${entry.rank}TH PLACE"
    }
    val isTopThree = entry.rank <= 3
    val containerColor = when (entry.rank) {
        1 -> entry.player.color.color.copy(alpha = 0.16f)
        2 -> SilverMedalColor.copy(alpha = 0.10f)
        3 -> BronzeMedalColor.copy(alpha = 0.10f)
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(
            width = if (entry.rank == 1) 1.5.dp else 1.dp,
            color = if (isTopThree) rankAccent.copy(alpha = if (entry.rank == 1) 0.78f else 0.45f)
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("leaderboard_rank_${entry.rank}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = if (entry.rank == 1) 10.dp else 8.dp)
        ) {
            Text(
                text = medalEmoji,
                fontSize = if (isTopThree) 18.sp else 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.width(26.dp),
                textAlign = TextAlign.Center
            )

            Box(
                modifier = Modifier
                    .size(if (entry.rank == 1) 26.dp else 22.dp)
                    .clip(CircleShape)
                    .background(entry.player.color.color)
                    .border(2.dp, Color.White, CircleShape)
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.player.name,
                    style = if (entry.rank == 1) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
                    fontWeight = if (entry.rank == 1) FontWeight.Bold else FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$rankTitle • ${entry.player.color.displayName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isTopThree) rankAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = entry.progressLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (entry.isWinner) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1
            )
        }
    }
}
