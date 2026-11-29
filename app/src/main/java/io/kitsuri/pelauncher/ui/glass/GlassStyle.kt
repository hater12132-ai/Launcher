package io.kitsuri.pelauncher.ui.glass

import androidx.compose.ui.unit.dp

/**
 * One tuned look for every glass surface in the app: clear (no frost), heavy
 * lens distortion, no specular rim, and a strong black drop shadow underneath.
 * Matches the Blur 0% / Refraction 200% / Reflection 0% / Rim 0% / Shadow 200%
 * settings the look was dialled in at.
 */
object GlassStyle {
    val BlurRadius = 0.dp
    val Refraction = 28.dp
    const val RimAlpha = 0f
    val ShadowRadius = 16.dp
    const val ShadowAlpha = 0.55f
}
