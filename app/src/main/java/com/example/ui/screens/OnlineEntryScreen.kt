package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.auth.GoogleSignInButton
import com.example.auth.attemptAutoSignIn
import com.example.auth.signOutGoogle
import com.example.game.GameType
import com.example.game.RoomSnapshot
import com.example.ui.components.ActiveRoomCard
import com.example.ui.components.DeleteRoomConfirmDialog
import com.google.firebase.auth.FirebaseUser

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OnlineEntryScreen(
    initialGameType: GameType,
    currentUser: FirebaseUser?,
    defaultPlayerName: String,
    myRooms: List<RoomSnapshot>,
    isBusy: Boolean,
    errorMessage: String?,
    onBack: () -> Unit,
    onCreateRoom: (GameType, Int, String, Boolean) -> Unit,
    onJoinRoom: (String, String) -> Unit,
    onDeleteRoom: (String) -> Unit = {},
    onAuthSuccess: () -> Unit,
    onSignOut: () -> Unit
) {
    BackHandler(onBack = onBack)
    var roomPendingDelete by remember { mutableStateOf<RoomSnapshot?>(null) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var authError by remember { mutableStateOf<String?>(null) }
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Generate Team, 1 = Join Team
    var selectedGame by remember(initialGameType) { mutableStateOf(initialGameType) }
    var maxPlayers by remember(initialGameType) { mutableIntStateOf(if (initialGameType == GameType.LUDO) 4 else 6) }
    var adminTestMode by remember { mutableStateOf(false) }
    var displayName by remember(currentUser, defaultPlayerName) {
        mutableStateOf(
            currentUser?.displayName?.takeIf { it.isNotBlank() }?.take(22)
                ?: defaultPlayerName.ifBlank { "Player" }
        )
    }
    var joinCode by remember { mutableStateOf("") }

    LaunchedEffect(currentUser) {
        if (currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = onAuthSuccess,
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("Online Multiplayer") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("online_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to home")
                    }
                },
                actions = {
                    if (currentUser != null) {
                        IconButton(
                            onClick = {
                                signOutGoogle(credentialManager, scope) { onSignOut() }
                            },
                            modifier = Modifier.testTag("online_sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = "Sign out")
                        }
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
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (currentUser == null) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Public,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(56.dp)
                            )
                            Text("Sign In for Online Rooms", style = MaterialTheme.typography.headlineMedium)
                            Text(
                                text = "Use Google Sign-In to generate private rooms, join friends with a 6-character Reference Code, and sync boards in real time.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            GoogleSignInButton(
                                modifier = Modifier.fillMaxWidth(),
                                onAuthSuccess = {
                                    authError = null
                                    onAuthSuccess()
                                },
                                onAuthError = { authError = it }
                            )
                            if (authError != null) {
                                Text(
                                    text = authError!!,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            Text(
                                text = "Offline play never requires signing in.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    return@Column
                }

                // Signed-in banner + Display Name
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it.take(24) },
                    label = { Text("Your Display Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("online_display_name_input")
                )

                PrimaryTabRow(selectedTabIndex = activeTab) {
                    Tab(
                        selected = activeTab == 0,
                        onClick = { activeTab = 0 },
                        text = { Text("Generate Team") },
                        icon = { Icon(Icons.Rounded.AddCircle, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.testTag("tab_generate_team")
                    )
                    Tab(
                        selected = activeTab == 1,
                        onClick = { activeTab = 1 },
                        text = { Text("Join Team") },
                        icon = { Icon(Icons.Rounded.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.testTag("tab_join_team")
                    )
                }

                if (errorMessage != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                if (activeTab == 0) {
                    // Generate Team
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("Choose Game", style = MaterialTheme.typography.titleMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                GameType.entries.forEach { gt ->
                                    FilterChip(
                                        selected = selectedGame == gt,
                                        onClick = {
                                            selectedGame = gt
                                            maxPlayers = maxPlayers.coerceIn(gt.minPlayers, gt.maxPlayers)
                                        },
                                        label = { Text(gt.displayName) },
                                        modifier = Modifier.testTag("online_game_${gt.name.lowercase()}")
                                    )
                                }
                            }

                            Text("HOW MANY PLAYERS?", style = MaterialTheme.typography.titleMedium)
                            val counts = (selectedGame.minPlayers..selectedGame.maxPlayers).toList()
                            PlayerCountCardGrid(
                                counts = counts,
                                selectedCount = maxPlayers,
                                columns = if (counts.size <= 5) counts.size else 3,
                                tagPrefix = "online_cap",
                                onSelect = { maxPlayers = it }
                            )

                            HorizontalDivider()

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Custom / Test Room", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Allow the host to use Admin Dice Testing controls. Competitive rooms stay fair random.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = adminTestMode,
                                    onCheckedChange = { adminTestMode = it },
                                    modifier = Modifier.testTag("custom_test_room_switch")
                                )
                            }

                            Button(
                                onClick = {
                                    onCreateRoom(selectedGame, maxPlayers, displayName, adminTestMode)
                                },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("generate_room_button")
                            ) {
                                if (isBusy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Text("Generate Private Room & Code")
                                }
                            }
                        }
                    }
                } else {
                    // Join Team
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("Enter Room Reference Code", style = MaterialTheme.typography.titleMedium)
                            OutlinedTextField(
                                value = joinCode,
                                onValueChange = { raw ->
                                    joinCode = raw.uppercase().filter { it.isLetterOrDigit() }.take(6)
                                },
                                label = { Text("6-Character Code (e.g. A3K9P2)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("join_code_input")
                            )
                            Button(
                                onClick = { onJoinRoom(joinCode, displayName) },
                                enabled = !isBusy && joinCode.length == 6,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("join_room_button")
                            ) {
                                if (isBusy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Join Room")
                                }
                            }
                        }
                    }
                }

                if (myRooms.isNotEmpty()) {
                    Text("Active Rooms", style = MaterialTheme.typography.titleMedium)
                    myRooms.forEach { room ->
                        ActiveRoomCard(
                            room = room,
                            currentUserId = currentUser.uid,
                            onRejoin = { onJoinRoom(room.referenceCode, displayName) },
                            onRequestDelete = { roomPendingDelete = room }
                        )
                    }
                }
            }
        }
    }

    roomPendingDelete?.let { room ->
        DeleteRoomConfirmDialog(
            room = room,
            onConfirm = {
                roomPendingDelete = null
                onDeleteRoom(room.referenceCode)
            },
            onDismiss = { roomPendingDelete = null }
        )
    }
}
