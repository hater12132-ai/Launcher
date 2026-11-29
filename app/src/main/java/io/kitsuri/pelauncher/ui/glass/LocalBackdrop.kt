package io.kitsuri.pelauncher.ui.glass

import androidx.compose.runtime.staticCompositionLocalOf
import com.kyant.backdrop.Backdrop

/** The surface behind the current glass layer, used to blur/refract what's underneath. */
val LocalBackdrop = staticCompositionLocalOf<Backdrop> { error("No backdrop: wrap content in GlassRoot") }
