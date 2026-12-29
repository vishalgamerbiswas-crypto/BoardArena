package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ElevatedCard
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.game.GameMode
import com.example.game.GameType
import com.example.game.RoomSnapshot
import com.example.ui.components.ActiveRoomCard
import com.example.ui.components.DeleteRoomConfirmDialog
import com.example.ui.theme.ArenaGold
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.TokenBlue

@Composable
fun HomeScreen(
    themeMode: ThemeMode,
    currentUserId: String?,
    myRooms: List<RoomSnapshot>,
    snackMessage: String?,
    onClearSnack: () -> Unit,
    onToggleTheme: () -> Unit,
    onOpenSettings: () -> Unit,
    onPlayOffline: (GameType) -> Unit,
    onPlayOnline: (GameType) -> Unit,
    onReconnectRoom: (RoomSnapshot) -> Unit,
    onDeleteRoom: (String) -> Unit
) {
    val isPreview = LocalInspectionMode.current
    val snackbarHostState = remember { SnackbarHostState() }
    var roomPendingDelete by remember { mutableStateOf<RoomSnapshot?>(null) }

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
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Hero Stage Header
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(172.dp)
                        .clip(RoundedCornerShape(22.dp))
                ) {
                    val heroPreview = if (isPreview) painterResource(R.drawable.img_arena_hero_1798562149250) else null
                    AsyncImage(
                        model = R.drawable.img_arena_hero_1798562149250,
                        contentDescription = "BoardArena tabletop stage backdrop",
                        placeholder = heroPreview,
                        error = heroPreview,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0x660A101C),
                                        Color(0xCC0A101C)
                                    )
                                )
                            )
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = ArenaGold.copy(alpha = 0.20f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, ArenaGold.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = "CLASSIC ARENA",
                                style = MaterialTheme.typography.labelSmall,
                                color = ArenaGold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Row {
                            IconButton(
                                onClick = onToggleTheme,
                                modifier = Modifier.testTag("home_theme_toggle")
                            ) {
                                Icon(
                                    imageVector = if (themeMode == ThemeMode.LIGHT) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                                    contentDescription = "Toggle dark or light theme",
                                    tint = Color.White
                                )
                            }
                            IconButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.testTag("home_settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = "Open settings",
                                    tint = Color.White
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(18.dp)
                    ) {
                        Text(
                            text = "BoardArena",
                            style = MaterialTheme.typography.displayLarge,
                            color = Color.White
                        )
                        Text(
                            text = "Multiplayer Ludo & Snakes & Ladders • Offline & Online",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFE2E8F0)
                        )
                    }
                }

                // Active / Recent Online Rooms
                if (myRooms.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Active Rooms",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "${myRooms.size} ${if (myRooms.size == 1) "room" else "rooms"}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        myRooms.forEach { room ->
                            ActiveRoomCard(
                                room = room,
                                currentUserId = currentUserId,
                                onRejoin = { onReconnectRoom(room) },
                                onRequestDelete = { roomPendingDelete = room }
                            )
                        }
                    }
                }

                // Main Game Cards (Modern Segmented Mode Selection — Navy/Blue/Subtle Gold)
                GameFeatureCard(
                    title = "Ludo",
                    subtitle = "2–6 Players • Square & Circular Boards • Safe Zones & Captures",
                    badgeText = "UP TO 6 PLAYERS",
                    imageRes = R.drawable.img_ludo_banner_1798562149184,
                    imageDescription = "Luxury Ludo tabletop board with jewel pawns",
                    accentColors = listOf(
                        Color(0xFFE11D48), Color(0xFF2563EB), Color(0xFF16A34A),
                        Color(0xFFEAB308), Color(0xFF9333EA), Color(0xFF0D9488)
                    ),
                    offlineTag = "ludo_offline_button",
                    onlineTag = "ludo_online_button",
                    onOffline = { onPlayOffline(GameType.LUDO) },
                    onOnline = { onPlayOnline(GameType.LUDO) }
                )

                GameFeatureCard(
                    title = "Snakes & Ladders",
                    subtitle = "2–10 Players • Classic 1–100 Board • Ladders & Serpents",
                    badgeText = "UP TO 10 PLAYERS",
                    imageRes = R.drawable.img_snakes_banner_1798562151573,
                    imageDescription = "Artisanal Snakes and Ladders board with golden ladder and emerald serpent",
                    accentColors = listOf(
                        Color(0xFF16A34A), Color(0xFFEA580C), Color(0xFF2563EB),
                        Color(0xFFDB2777), Color(0xFF4F46E5), Color(0xFF65A30D)
                    ),
                    offlineTag = "snakes_offline_button",
                    onlineTag = "snakes_online_button",
                    onOffline = { onPlayOffline(GameType.SNAKES_LADDERS) },
                    onOnline = { onPlayOnline(GameType.SNAKES_LADDERS) }
                )

                // Subtle footer note
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                ) {
                    Icon(
                        Icons.Rounded.Groups,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Automatic unique colors in every offline & online match",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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

@Composable
private fun GameFeatureCard(
    title: String,
    subtitle: String,
    badgeText: String,
    imageRes: Int,
    imageDescription: String,
    accentColors: List<Color>,
    offlineTag: String,
    onlineTag: String,
    onOffline: () -> Unit,
    onOnline: () -> Unit
) {
    val isPreview = LocalInspectionMode.current
    var selectedMode by remember { mutableStateOf(GameMode.OFFLINE) }

    ElevatedCard(
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(22.dp)
            )
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            ) {
                val previewPainter = if (isPreview) painterResource(imageRes) else null
                AsyncImage(
                    model = imageRes,
                    contentDescription = imageDescription,
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color(0xCC0E1626))
                            )
                        )
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xCC0E1626),
                    border = BorderStroke(1.dp, ArenaGold.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = ArenaGold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                    Spacer(Modifier.height(5.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        accentColors.forEach { c ->
                            Box(
                                modifier = Modifier
                                    .size(11.dp)
                                    .clip(CircleShape)
                                    .background(c)
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Two distinct modern gradient action buttons: PLAY (local) & CREATE TEAM (online)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ModeActionButton(
                        title = "PLAY",
                        subtitle = "Same device",
                        icon = Icons.Rounded.PlayArrow,
                        gradientColors = listOf(Color(0xFF1D4ED8), Color(0xFF2563EB)),
                        borderColor = Color(0xFF60A5FA).copy(alpha = 0.55f),
                        testTag = offlineTag,
                        onClick = onOffline,
                        modifier = Modifier.weight(1f)
                    )
                    ModeActionButton(
                        title = "CREATE TEAM",
                        subtitle = "Invite friends",
                        icon = Icons.Rounded.GroupAdd,
                        gradientColors = listOf(Color(0xFF0F3D4C), Color(0xFF0F766E)),
                        borderColor = Color(0xFF2DD4BF).copy(alpha = 0.50f),
                        testTag = onlineTag,
                        onClick = onOnline,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeActionButton(
    title: String,
    subtitle: String,
    icon: ImageVector,
    gradientColors: List<Color>,
    borderColor: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Brush.linearGradient(colors = gradientColors))
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(Color.White.copy(alpha = 0.16f))
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.80f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
