package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.game.GameMode
import com.example.game.GameType
import com.example.game.PlayerColor
import com.example.game.PlayerInfo
import com.example.ui.theme.ThemeMode

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun InGameSettingsSheet(
    gameType: GameType,
    gameMode: GameMode,
    players: List<PlayerInfo>,
    activePlayerIndex: Int,
    completedTurns: Int,
    completedRounds: Int,
    pendingTestRolls: Map<String, Int>,
    extraRollOnSix: Boolean,
    themeMode: ThemeMode,
    soundEnabled: Boolean,
    hapticsEnabled: Boolean,
    isAdminUnlocked: Boolean,
    adminPasswordError: String?,
    onlineTestAuthorized: Boolean,
    isOnlineHost: Boolean,
    onlineRoomIsTestMode: Boolean,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onSoundChange: (Boolean) -> Unit,
    onHapticsChange: (Boolean) -> Unit,
    onExtraRollChange: (Boolean) -> Unit,
    onLeaveGame: () -> Unit,
    isInActiveMatch: Boolean = false,
    onVerifyAdminPassword: (String) -> Unit,
    onApplyTestRoll: (PlayerColor, Int) -> Unit,
    onCancelTestRoll: (PlayerColor?) -> Unit,
    onLockAdmin: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val tabs = listOf("Game", "Sound", "Rules", "Admin")
    var showLeaveConfirm by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Settings & Controls",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_settings_button")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close settings")
                }
            }

            Spacer(Modifier.height(8.dp))

            PrimaryTabRow(selectedTabIndex = selectedTab) {
                tabs.forEachIndexed { idx, title ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { onSelectTab(idx) },
                        text = { Text(title, maxLines = 1) },
                        icon = {
                            val icon = when (idx) {
                                0 -> Icons.Rounded.Tune
                                1 -> Icons.AutoMirrored.Rounded.VolumeUp
                                2 -> Icons.AutoMirrored.Rounded.MenuBook
                                else -> Icons.Rounded.AdminPanelSettings
                            }
                            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        modifier = Modifier.testTag("settings_tab_${title.lowercase()}")
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (selectedTab) {
                    0 -> {
                        // Game Settings
                        Text("Theme", style = MaterialTheme.typography.titleMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = themeMode == mode,
                                    onClick = { onThemeChange(mode) },
                                    label = { Text(mode.label) },
                                    modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}")
                                )
                            }
                        }

                        if (gameType == GameType.SNAKES_LADDERS) {
                            HorizontalDivider()
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Bonus roll on 6", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Players earn an extra roll when rolling a 6.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = extraRollOnSix,
                                    onCheckedChange = onExtraRollChange,
                                    enabled = gameMode == GameMode.OFFLINE || isOnlineHost
                                )
                            }
                        }

                        if (players.isNotEmpty()) {
                            HorizontalDivider()
                            Text("Match Progress", style = MaterialTheme.typography.titleMedium)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                StatPill("Round", "${completedRounds + 1}", Modifier.weight(1f))
                                StatPill("Turns", "$completedTurns", Modifier.weight(1f))
                                StatPill("Players", "${players.size}", Modifier.weight(1f))
                            }
                            if (isInActiveMatch) {
                                Spacer(Modifier.height(4.dp))
                                OutlinedButton(
                                    onClick = { showLeaveConfirm = true },
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.error.copy(alpha = 0.65f)
                                    ),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("leave_game_button")
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.ExitToApp,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("LEAVE GAME", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    1 -> {
                        // Sound Settings
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Sound Effects", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Dice rattles, token steps, captures, ladders, snakes & win chimes.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = soundEnabled,
                                onCheckedChange = onSoundChange,
                                modifier = Modifier.testTag("sound_toggle")
                            )
                        }
                        HorizontalDivider()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Haptic Feedback", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Subtle vibrations on dice rolls and key events.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = hapticsEnabled,
                                onCheckedChange = onHapticsChange,
                                modifier = Modifier.testTag("haptics_toggle")
                            )
                        }
                    }

                    2 -> {
                        // Rules
                        RulesContent(gameType)
                    }

                    3 -> {
                        // Admin Panel (password-gated)
                        AdminPanelContent(
                            gameMode = gameMode,
                            players = players,
                            activePlayerIndex = activePlayerIndex,
                            completedTurns = completedTurns,
                            completedRounds = completedRounds,
                            pendingTestRolls = pendingTestRolls,
                            isAdminUnlocked = isAdminUnlocked,
                            adminPasswordError = adminPasswordError,
                            onlineTestAuthorized = onlineTestAuthorized,
                            isOnlineHost = isOnlineHost,
                            onlineRoomIsTestMode = onlineRoomIsTestMode,
                            onVerifyPassword = onVerifyAdminPassword,
                            onApplyTestRoll = onApplyTestRoll,
                            onCancelTestRoll = onCancelTestRoll,
                            onLockAdmin = onLockAdmin
                        )
                    }
                }
            }
        }
    }

    if (showLeaveConfirm) {
        AlertDialog(
            onDismissRequest = { showLeaveConfirm = false },
            shape = RoundedCornerShape(20.dp),
            icon = {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ExitToApp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(28.dp)
                )
            },
            title = {
                Text(
                    text = "Leave Game?",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = if (gameMode == GameMode.ONLINE) {
                        "Are you sure you want to leave the current game? Your room stays active and will not be reset."
                    } else {
                        "Are you sure you want to leave the current game?"
                    },
                    style = MaterialTheme.typography.bodyLarge
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLeaveConfirm = false
                        onLeaveGame()
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("confirm_leave_game_yes")
                ) {
                    Text("YES", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showLeaveConfirm = false },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("cancel_leave_game_no")
                ) {
                    Text("NO", fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun StatPill(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 10.dp)
        ) {
            Text(value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun RulesContent(gameType: GameType) {
    if (gameType == GameType.LUDO) {
        RuleBullet("Capacity & Boards", "2–4 players play on a classic square 4-zone board (52 track cells). 5–6 players switch to the circular 6-zone board (78 track cells).")
        RuleBullet("Starting", "Roll a 6 to release a token from your Yard onto your colored safe Start square.")
        RuleBullet("Movement", "Tokens travel clockwise around the shared outer track, then climb your 5-cell colored Home Stretch.")
        RuleBullet("Safe Zones", "All colored Start squares and gold Star squares protect tokens from capture.")
        RuleBullet("Captures", "Landing on a lone opponent token on a non-safe square sends it back to Yard and grants a bonus roll.")
        RuleBullet("Bonus Rolls", "Rolling a 6, capturing, or reaching HOME grants another roll (three 6s in a row skips the turn).")
        RuleBullet("Winning", "First player to land all 4 tokens on the center HOME medallion by exact roll wins!")
    } else {
        RuleBullet("Capacity", "Supports 2 to 10 players on one shared 10×10 serpentine board (squares 1–100).")
        RuleBullet("Colors", "Every player is automatically assigned a unique color that cannot be duplicated.")
        RuleBullet("Ladders", "Landing on a ladder base climbs automatically upward: 3→22, 8→30, 17→43, 28→55, 40→63, 51→67, 62→81, 74→92.")
        RuleBullet("Snakes", "Landing on a snake head slides automatically downward: 25→5, 36→14, 48→26, 56→38, 69→46, 79→58, 94→71, 98→77.")
        RuleBullet("Winning", "Roll the exact number needed to land on square 100. Overshoots leave your token in place.")
    }
}

@Composable
private fun RuleBullet(title: String, body: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(2.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminPanelContent(
    gameMode: GameMode,
    players: List<PlayerInfo>,
    activePlayerIndex: Int,
    completedTurns: Int,
    completedRounds: Int,
    pendingTestRolls: Map<String, Int>,
    isAdminUnlocked: Boolean,
    adminPasswordError: String?,
    onlineTestAuthorized: Boolean,
    isOnlineHost: Boolean,
    onlineRoomIsTestMode: Boolean,
    onVerifyPassword: (String) -> Unit,
    onApplyTestRoll: (PlayerColor, Int) -> Unit,
    onCancelTestRoll: (PlayerColor?) -> Unit,
    onLockAdmin: () -> Unit
) {
    if (!isAdminUnlocked) {
        var password by remember { mutableStateOf("") }
        var showPass by remember { mutableStateOf(false) }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Admin Authentication Required", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    "Enter the Admin Panel password to unlock dice testing controls for this match. Access resets automatically when the match ends.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Admin Password") },
                    singleLine = true,
                    isError = adminPasswordError != null,
                    supportingText = adminPasswordError?.let { msg -> { Text(msg) } },
                    visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showPass = !showPass }) {
                            Icon(
                                if (showPass) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showPass) "Hide password" else "Show password"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_password_input")
                )
                Button(
                    onClick = { onVerifyPassword(password) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("admin_unlock_button")
                ) {
                    Text("Unlock Admin Panel")
                }
            }
        }
        return
    }

    // Unlocked state
    val activePlayer = players.getOrNull(activePlayerIndex)
    var selectedColor by remember(players) {
        mutableStateOf(activePlayer?.color ?: players.firstOrNull()?.color ?: PlayerColor.RED)
    }
    var selectedDice by remember { mutableIntStateOf(6) }

    // Check online authorization
    if (gameMode == GameMode.ONLINE && !onlineTestAuthorized) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Competitive Match Protected", style = MaterialTheme.typography.titleMedium)
                Text(
                    when {
                        !onlineRoomIsTestMode -> "This online room uses fair random dice only. Enable Custom/Test mode when generating a new room to allow host testing."
                        !isOnlineHost -> "Only the authorized room host can schedule test dice values in this Custom/Test room."
                        else -> "Test controls are currently unavailable."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(onClick = onLockAdmin) { Text("Lock Panel") }
            }
        }
        return
    }

    // Current turn status banner
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Current Turn: ${activePlayer?.name ?: "-"} (${activePlayer?.color?.displayName ?: "-"})",
                    style = MaterialTheme.typography.labelLarge
                )
                Text(
                    text = "Round ${completedRounds + 1} • $completedTurns turns completed",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onLockAdmin) { Text("Lock") }
        }
    }

    // Player selection with unique color badge
    Text("Select Target Player", style = MaterialTheme.typography.titleMedium)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        players.forEach { player ->
            val isSelected = selectedColor == player.color
            val queued = pendingTestRolls[player.color.name]
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isSelected) player.color.color.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .border(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) player.color.color else MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(12.dp)
                    )
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { selectedColor = player.color }
                    .testTag("admin_player_${player.color.name.lowercase()}")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(player.color.color)
                            .border(1.5.dp, Color.White, CircleShape)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = buildString {
                            append(player.name.take(10))
                            if (queued != null) append(" [$queued]")
                        },
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }

    // Dice value selector (1..6)
    Text("Select Next Dice Result", style = MaterialTheme.typography.titleMedium)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        (1..6).forEach { value ->
            val isSelected = selectedDice == value
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { selectedDice = value }
                    .testTag("admin_dice_$value")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "$value",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }

    // Apply & Cancel buttons
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Button(
            onClick = { onApplyTestRoll(selectedColor, selectedDice) },
            enabled = players.isNotEmpty(),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("admin_apply_button")
        ) {
            Text("Apply Test Roll")
        }
        OutlinedButton(
            onClick = { onCancelTestRoll(selectedColor) },
            enabled = pendingTestRolls.containsKey(selectedColor.name),
            colors = ButtonDefaults.outlinedButtonColors(),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("admin_cancel_button")
        ) {
            Text("Cancel")
        }
    }

    // Pending test queue display
    if (pendingTestRolls.isNotEmpty()) {
        HorizontalDivider()
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Pending Test Queue", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(
                onClick = { onCancelTestRoll(null) },
                modifier = Modifier.testTag("admin_clear_all_button")
            ) {
                Text("Clear All")
            }
        }
        pendingTestRolls.forEach { (colorName, value) ->
            val pColor = PlayerColor.fromRaw(colorName)
            val pName = players.firstOrNull { it.color == pColor }?.name ?: pColor.displayName
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = pColor.color.copy(alpha = 0.14f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(pColor.color)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "$pName (${pColor.displayName}) → Next roll: $value",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
