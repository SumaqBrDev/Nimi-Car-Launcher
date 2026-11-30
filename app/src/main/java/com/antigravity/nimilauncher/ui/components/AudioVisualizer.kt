package com.antigravity.nimilauncher.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import com.antigravity.nimilauncher.ui.theme.Auto
import kotlin.math.PI
import kotlin.math.sin

private const val CYCLE_MS = 2400
private const val MIN_LEVEL = 0.06f
private const val LEVEL_FADE_MS = 450
private const val TWO_PI = (2.0 * PI).toFloat()

/** Fixed motion of one bar: two sine components with integer frequencies, so the loop restarts seamlessly. */
private class BarProfile(val freqA: Int, val phaseA: Float, val freqB: Int, val phaseB: Float, val envelope: Float)

/**
 * Simulated equalizer drawn with the theme accent. Bars dance while [active] and settle to a flat line
 * otherwise. It is purely decorative (no audio capture), so it needs no extra permission.
 */
@Composable
fun AudioVisualizer(active: Boolean, modifier: Modifier = Modifier, barCount: Int = 28) {
    val colors = Auto.colors
    val phase = remember { Animatable(0f) }
    LaunchedEffect(active) {
        if (active) {
            while (true) {
                phase.snapTo(0f)
                phase.animateTo(1f, tween(CYCLE_MS, easing = LinearEasing))
            }
        }
    }
    val level by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(LEVEL_FADE_MS),
        label = "visualizer-level",
    )
    val profiles = remember(barCount) {
        List(barCount) { i ->
            BarProfile(
                freqA = 1 + i % 3,
                phaseA = (i * 0.173f) % 1f,
                freqB = 2 + (i * 7) % 4,
                phaseB = (i * 0.371f) % 1f,
                envelope = 0.55f + 0.45f * sin(PI.toFloat() * (i + 0.5f) / barCount),
            )
        }
    }
    val top = colors.accent
    val bottom = colors.accent.copy(alpha = 0.35f)
    Canvas(modifier = modifier) {
        val gap = 3.dp.toPx()
        val barWidth = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(1f)
        val brush = Brush.verticalGradient(listOf(top, bottom), startY = 0f, endY = size.height)
        val t = phase.value
        profiles.forEachIndexed { i, bar ->
            val wave = (sin(TWO_PI * (bar.freqA * t + bar.phaseA)) + sin(TWO_PI * (bar.freqB * t + bar.phaseB))) / 4f + 0.5f
            val fraction = MIN_LEVEL + (1f - MIN_LEVEL) * level * wave * bar.envelope
            val barHeight = size.height * fraction
            drawRoundRect(
                brush = brush,
                topLeft = Offset(i * (barWidth + gap), size.height - barHeight),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f),
            )
        }
    }
}
