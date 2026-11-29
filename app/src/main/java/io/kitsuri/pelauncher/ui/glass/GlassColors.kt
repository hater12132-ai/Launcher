package io.kitsuri.pelauncher.ui.glass

import androidx.compose.ui.graphics.Color

/** Black and grey only — accents are reserved for content drawn on top of the glass. */
object GlassColors {
    val Background = Color(0xFF060607)
    val BackgroundRaised = Color(0xFF0C0C0E)
    val Surface = Color(0xFF17171A).copy(alpha = 0.55f)
    val SurfaceRaised = Color(0xFF222226).copy(alpha = 0.6f)
    val Ember = Color(0xFFF2A541)
    val TextPrimary = Color(0xFFF3F1EC)
    val TextMuted = Color(0xFF9B9A9E)
}
