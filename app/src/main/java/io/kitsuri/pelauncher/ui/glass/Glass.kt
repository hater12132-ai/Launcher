package io.kitsuri.pelauncher.ui.glass

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow

/** Black/grey liquid-glass surface: see [GlassStyle] for the tuned parameters. */
@Composable
fun Modifier.glass(
    backdrop: Backdrop,
    shape: Shape,
    tint: (() -> Color)? = null,
    blurRadius: Dp = GlassStyle.BlurRadius,
    refraction: Dp = GlassStyle.Refraction,
    exported: LayerBackdrop? = null
): Modifier {
    val surfaceTint = tint ?: { GlassColors.Surface }
    return drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            vibrancy()
            blur(blurRadius.toPx())
            lens(refraction.toPx(), refraction.toPx() * 2f, depthEffect = true)
        },
        highlight = { Highlight.Default.copy(alpha = GlassStyle.RimAlpha) },
        shadow = { Shadow(radius = GlassStyle.ShadowRadius, color = Color.Black.copy(alpha = GlassStyle.ShadowAlpha)) },
        exportedBackdrop = exported,
        onDrawSurface = { drawRect(surfaceTint()) }
    )
}
