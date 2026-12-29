package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkArenaScheme = darkColorScheme(
    primary = ArenaGold,
    onPrimary = Color(0xFF1F1600),
    primaryContainer = Color(0xFF473300),
    onPrimaryContainer = ArenaGoldLight,
    secondary = ArenaEmerald,
    onSecondary = Color(0xFF002418),
    secondaryContainer = Color(0xFF0A3A2B),
    onSecondaryContainer = Color(0xFF8FF5CC),
    tertiary = TokenBlue,
    onTertiary = Color.White,
    background = ArenaNavy,
    onBackground = ArenaInkOnDark,
    surface = ArenaNavySurface,
    onSurface = ArenaInkOnDark,
    surfaceVariant = ArenaNavyElevated,
    onSurfaceVariant = ArenaInkMutedDark,
    surfaceContainerLowest = Color(0xFF0A101C),
    surfaceContainerLow = ArenaNavySurface,
    surfaceContainer = ArenaNavyElevated,
    surfaceContainerHigh = ArenaNavyHighest,
    surfaceContainerHighest = Color(0xFF324770),
    outline = ArenaOutlineDark,
    outlineVariant = Color(0xFF23324D),
    error = ArenaCoral,
    onError = Color.White
)

private val LightArenaScheme = lightColorScheme(
    primary = RoyalGoldLight,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFEAB0),
    onPrimaryContainer = Color(0xFF332100),
    secondary = Color(0xFF0B7A56),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD2F5E7),
    onSecondaryContainer = Color(0xFF043827),
    tertiary = TokenBlue,
    onTertiary = Color.White,
    background = IvoryCanvas,
    onBackground = RoyalWalnut,
    surface = IvorySurface,
    onSurface = RoyalWalnut,
    surfaceVariant = IvorySurfaceAlt,
    onSurfaceVariant = RoyalWalnutMuted,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = IvorySurface,
    surfaceContainer = IvorySurfaceAlt,
    surfaceContainerHigh = IvorySurfaceHighest,
    surfaceContainerHighest = Color(0xFFDCCEB5),
    outline = IvoryOutline,
    outlineVariant = Color(0xFFE6DAC5),
    error = Color(0xFFBE123C),
    onError = Color.White
)

val BoardArenaShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Dark"),
    LIGHT("Light")
}

@Composable
fun BoardArenaTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (useDark) DarkArenaScheme else LightArenaScheme,
        typography = BoardArenaTypography,
        shapes = BoardArenaShapes,
        content = content
    )
}
