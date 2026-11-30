package io.kitsuri.pelauncher.ui.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private data class Streak(val angle: Float, val length: Float, val width: Float, val delay: Float, val color: Color)

private const val DURATION_MS = 720
private val Snap = CubicBezierEasing(0.1f, 0.9f, 0.15f, 1f)

/**
 * A one-shot "entering hyperspace" flash: streaks shoot outward from the
 * center and bloom white, then the real content fades/zooms in underneath.
 * Plays once per process start, in front of [content].
 */
@Composable
fun WarpIntro(content: @Composable () -> Unit) {
    val streaks = remember {
        val palette = listOf(GlassColors.Ember, Color(0xFF8C7AE6), Color.White)
        List(36) { i ->
            Streak(
                angle = Random.nextFloat() * 360f,
                length = 0.55f + Random.nextFloat() * 0.5f,
                width = 1.2f + Random.nextFloat() * 2.4f,
                delay = (i % 12) / 40f + Random.nextFloat() * 0.1f,
                color = palette[i % palette.size]
            )
        }
    }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(DURATION_MS, easing = Snap))
    }
    val t = progress.value

    Box(Modifier.fillMaxSize()) {
        // Content fades and settles in during the back half of the animation.
        val contentT = ((t - 0.4f) / 0.6f).coerceIn(0f, 1f)
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = contentT
                    val scale = 0.94f + 0.06f * contentT
                    scaleX = scale
                    scaleY = scale
                }
        ) { content() }

        if (t < 1f) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            ) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxReach = size.maxDimension * 0.8f

                // Black curtain that lifts as the content resolves.
                drawRect(Color.Black.copy(alpha = (1f - contentT)))

                // Central bloom: bright at the start, snuffs out by the end.
                val bloomT = (t / 0.55f).coerceIn(0f, 1f)
                val bloomFade = 1f - ((t - 0.55f) / 0.45f).coerceIn(0f, 1f)
                drawCircle(
                    color = Color.White.copy(alpha = 0.9f * bloomFade),
                    radius = size.minDimension * (0.02f + 0.1f * bloomT),
                    center = center,
                    blendMode = BlendMode.Plus
                )

                streaks.forEach { s ->
                    val local = ((t - s.delay) / (1f - s.delay)).coerceIn(0f, 1f)
                    if (local <= 0f) return@forEach
                    val eased = LinearEasing.transform(local)
                    val reach = maxReach * s.length * eased
                    val fade = 1f - ((local - 0.6f) / 0.4f).coerceIn(0f, 1f)
                    if (fade <= 0f) return@forEach
                    val rad = Math.toRadians(s.angle.toDouble())
                    val dir = Offset(cos(rad).toFloat(), sin(rad).toFloat())
                    val start = center + dir * (reach * 0.15f)
                    val end = center + dir * reach
                    drawLine(
                        color = s.color.copy(alpha = fade),
                        start = start,
                        end = end,
                        strokeWidth = s.width.dp.toPx() * (0.4f + 0.6f * eased),
                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                        blendMode = BlendMode.Plus
                    )
                }
            }
        }
    }
}
