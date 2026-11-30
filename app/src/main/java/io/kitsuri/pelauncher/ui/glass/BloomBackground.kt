package io.kitsuri.pelauncher.ui.glass

import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import io.kitsuri.pelauncher.R
import kotlinx.coroutines.delay

// The source clip's own pixel size (res/raw/warp_bloom.mp4) — used to work out
// a center-crop scale so it fills the screen without distorting.
private const val VIDEO_W = 736f
private const val VIDEO_H = 414f
private const val FREEZE_AT_MS = 2000L

/**
 * The bloom clip plays once, cropped full-bleed to fill the screen, then
 * freezes on whatever frame it's at after [FREEZE_AT_MS] and stays there as
 * the app's permanent wallpaper. [onFrozen] fires exactly once, right after
 * the freeze, so the caller can reveal its UI on top of it.
 */
@Composable
fun BloomBackground(onFrozen: () -> Unit) {
    val density = LocalDensity.current
    var player by remember { mutableStateOf<VideoView?>(null) }
    val currentOnFrozen by rememberUpdatedState(onFrozen)

    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val boxWidthPx = with(density) { maxWidth.toPx() }
        val boxHeightPx = with(density) { maxHeight.toPx() }
        val scale = maxOf(boxWidthPx / VIDEO_W, boxHeightPx / VIDEO_H)
        val drawWidth = with(density) { (VIDEO_W * scale).toDp() }
        val drawHeight = with(density) { (VIDEO_H * scale).toDp() }

        AndroidView(
            modifier = Modifier.size(drawWidth, drawHeight).align(Alignment.Center),
            factory = { ctx ->
                VideoView(ctx).apply {
                    setVideoURI(Uri.parse("android.resource://${ctx.packageName}/${R.raw.warp_bloom}"))
                    setOnPreparedListener { mp ->
                        mp.isLooping = false
                        mp.setVolume(0f, 0f)
                        start()
                    }
                    player = this
                }
            }
        )

        // A quiet scrim so the glass panels and text stay legible over the footage.
        Canvas(Modifier.fillMaxSize()) {
            drawRect(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.3f),
                    0.65f to Color.Black.copy(alpha = 0.4f),
                    1f to Color.Black.copy(alpha = 0.72f)
                )
            )
        }
    }

    LaunchedEffect(Unit) {
        delay(FREEZE_AT_MS)
        player?.pause()
        currentOnFrozen()
    }
}
