package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.GameType
import com.example.game.LudoBoardLayout
import com.example.ui.theme.ArenaGold
import com.example.ui.theme.TokenBlue
import com.example.ui.viewmodel.OfflineSetupState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflineSetupScreen(
    setup: OfflineSetupState,
    onBack: () -> Unit,
    onCountChange: (Int) -> Unit,
    onNameChange: (Int, String) -> Unit,
    onShuffleColors: () -> Unit,
    onExtraRollChange: (Boolean) -> Unit,
    onStartMatch: () -> Unit
) {
    BackHandler(onBack = onBack)
    val counts = (setup.gameType.minPlayers..setup.gameType.maxPlayers).toList()

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("${setup.gameType.displayName} • Offline") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("offline_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to home")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 620.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Simplified Player Count Card Picker
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "HOW MANY PLAYERS?",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.6.sp
                                )
                                Text(
                                    text = "Play together on this device — no internet needed.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (setup.gameType == GameType.LUDO) {
                                val layout = LudoBoardLayout.forPlayerCount(setup.playerCount)
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = TokenBlue.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, TokenBlue.copy(alpha = 0.45f))
                                ) {
                                    Text(
                                        text = layout.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = TokenBlue,
                                        modifier = Modifier
                                            .padding(horizontal = 9.dp, vertical = 5.dp)
                                            .testTag("ludo_layout_badge")
                                    )
                                }
                            }
                        }

                        PlayerCountCardGrid(
                            counts = counts,
                            selectedCount = setup.playerCount,
                            columns = if (counts.size <= 5) counts.size else 3,
                            tagPrefix = "capacity_chip",
                            onSelect = onCountChange
                        )
                    }
                }

                if (setup.gameType == GameType.SNAKES_LADDERS) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Bonus roll on 6", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Grant an extra turn when a player rolls a 6.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = setup.extraRollOnSixSnakes,
                                onCheckedChange = onExtraRollChange
                            )
                        }
                    }
                }

                // Clear Player Setup List (auto-assigned unique colors)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Player Setup",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Unique colors are automatically assigned to each player.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = onShuffleColors,
                            modifier = Modifier.testTag("shuffle_colors_button")
                        ) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Shuffle")
                        }
                    }

                    setup.players.forEachIndexed { idx, player ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                width = 1.dp,
                                color = player.color.color.copy(alpha = 0.50f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Player number pill
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = player.color.color.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "P${idx + 1}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = player.color.color,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                    )
                                }

                                OutlinedTextField(
                                    value = player.name,
                                    onValueChange = { onNameChange(idx, it) },
                                    label = { Text("Player ${idx + 1} Name") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("offline_player_name_$idx")
                                )

                                // Auto-assigned color indicator (read-only)
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.widthIn(min = 48.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(player.color.color)
                                            .border(2.dp, Color.White, CircleShape)
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = player.color.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = onStartMatch,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TokenBlue,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("start_offline_match_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Start Game (${setup.playerCount} Players)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
fun PlayerCountCardGrid(
    counts: List<Int>,
    selectedCount: Int,
    columns: Int,
    tagPrefix: String,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val rows = counts.chunked(columns.coerceAtLeast(1))
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        rows.forEach { rowCounts ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                rowCounts.forEach { count ->
                    val isSelected = selectedCount == count
                    val bgColor by animateColorAsState(
                        targetValue = if (isSelected) TokenBlue.copy(alpha = 0.20f) else MaterialTheme.colorScheme.surfaceContainer,
                        animationSpec = tween(200),
                        label = "count_bg_$count"
                    )
                    val borderColor by animateColorAsState(
                        targetValue = if (isSelected) ArenaGold else MaterialTheme.colorScheme.outlineVariant,
                        animationSpec = tween(200),
                        label = "count_border_$count"
                    )
                    val borderWidth by animateDpAsState(
                        targetValue = if (isSelected) 2.dp else 1.dp,
                        animationSpec = tween(200),
                        label = "count_bw_$count"
                    )

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = bgColor,
                        border = BorderStroke(borderWidth, borderColor),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(role = Role.RadioButton) { onSelect(count) }
                            .testTag("${tagPrefix}_$count")
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp, horizontal = 4.dp)
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = ArenaGold,
                                    modifier = Modifier
                                        .size(14.dp)
                                        .align(Alignment.TopEnd)
                                        .padding(end = 2.dp)
                                )
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.align(Alignment.Center)
                            ) {
                                Text(
                                    text = "$count",
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                                )
                                Text(
                                    text = "Players",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) ArenaGold else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                // Balance trailing row spacing without showing empty fake options
                repeat((columns - rowCounts.size).coerceAtLeast(0)) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}
