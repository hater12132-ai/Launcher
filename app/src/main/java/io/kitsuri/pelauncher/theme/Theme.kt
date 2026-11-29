package io.kitsuri.pelauncher.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

// Small, consistent corners everywhere: blocky rather than pill-shaped,
// closer to the game's own voxel language than a generic rounded-card kit.
val LauncherShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp),
)

private val LauncherColorScheme = darkColorScheme(
    primary = Ember,
    onPrimary = Void,
    secondary = Arcane,
    onSecondary = Void,
    tertiary = Arcane,
    error = Danger,
    background = Void,
    onBackground = TextPrimary,
    surface = Panel,
    onSurface = TextPrimary,
    surfaceVariant = PanelRaised,
    onSurfaceVariant = TextMuted,
    outline = Hairline,
)

@Composable
fun ShinTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LauncherColorScheme,
        typography = LauncherTypography,
        shapes = LauncherShapes,
        content = content,
    )
}
