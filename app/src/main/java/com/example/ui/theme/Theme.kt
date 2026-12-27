package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val BattleGroundColorScheme = darkColorScheme(
    primary = Amber,
    onPrimary = OnAmber,
    primaryContainer = AmberDark,
    onPrimaryContainer = Foreground,
    secondary = Cyan,
    onSecondary = OnAmber,
    tertiary = Emerald,
    onTertiary = OnAmber,
    background = TacticalBg,
    onBackground = Foreground,
    surface = TacticalSurface,
    onSurface = Foreground,
    surfaceVariant = TacticalSurfaceVariant,
    onSurfaceVariant = Muted,
    error = TacticalRed,
    onError = Foreground,
    outline = TacticalBorder,
)

@Composable
fun BattleGroundTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BattleGroundColorScheme,
        typography = Typography,
        content = content,
    )
}
