package io.kitsuri.pelauncher.ui.glass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/**
 * Root of the black/grey glass scene. Everything glass-styled inside [content]
 * reads this layer to know what's behind it, the same way a window reads
 * what's behind a pane of glass.
 */
@Composable
fun GlassRoot(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val background = rememberLayerBackdrop()
    Box(modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize().layerBackdrop(background)) {
            drawRect(
                Brush.linearGradient(
                    0f to GlassColors.Background,
                    0.55f to GlassColors.BackgroundRaised,
                    1f to GlassColors.Background,
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height)
                )
            )
        }
        CompositionLocalProvider(LocalBackdrop provides background) {
            content()
        }
    }
}
