package com.antigravity.nimilauncher.ui.components

import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antigravity.nimilauncher.data.SpeedUnit
import com.antigravity.nimilauncher.ui.theme.Auto
import kotlin.math.cos
import kotlin.math.sin

private const val GAUGE_START_DEG = 150f
private const val GAUGE_SWEEP_DEG = 240f

/**
 * Arc speedometer with a blue gradient sweep and a glowing head. [speed] is already expressed in
 * [unit]; null means no speed source yet. Text scales with the available square.
 */
@Composable
fun Speedometer(
    speed: Int?,
    unit: SpeedUnit,
    unitLabel: String,
    modifier: Modifier = Modifier,
) {
    val colors = Auto.colors
    val max = if (unit == SpeedUnit.KMH) 220f else 140f
    val tickStep = if (unit == SpeedUnit.KMH) 20 else 10
    val target = ((speed ?: 0) / max).coerceIn(0f, 1f)
    val progress by animateFloatAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 700, easing = LinearOutSlowInEasing),
        label = "speed-progress",
    )
    BoxWithConstraints(modifier = modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth, maxHeight)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = size.minDimension * 0.075f
            val inset = stroke / 2f + size.minDimension * 0.02f
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)
            val center = Offset(size.width / 2f, size.height / 2f)
            drawArc(
                color = colors.surfaceHigh,
                startAngle = GAUGE_START_DEG,
                sweepAngle = GAUGE_SWEEP_DEG,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            if (progress > 0.001f) {
                val fraction = GAUGE_SWEEP_DEG * progress / 360f
                val brush = Brush.sweepGradient(
                    0f to colors.accent.copy(alpha = 0.25f),
                    fraction.coerceAtLeast(0.01f) to colors.accent,
                    1f to colors.accent,
                    center = center,
                )
                rotate(degrees = GAUGE_START_DEG, pivot = center) {
                    drawArc(
                        brush = brush,
                        startAngle = 0f,
                        sweepAngle = GAUGE_SWEEP_DEG * progress,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                }
                val radius = arcSize.width / 2f
                val headAngle = Math.toRadians((GAUGE_START_DEG + GAUGE_SWEEP_DEG * progress).toDouble())
                val head = Offset(
                    center.x + (cos(headAngle) * radius).toFloat(),
                    center.y + (sin(headAngle) * radius).toFloat(),
                )
                drawCircle(color = colors.accent.copy(alpha = 0.3f), radius = stroke * 0.95f, center = head)
                drawCircle(color = Color.White.copy(alpha = 0.92f), radius = stroke * 0.38f, center = head)
            }
            val outer = size.minDimension / 2f - inset - stroke * 1.15f
            val inner = outer - size.minDimension * 0.03f
            var tick = 0
            while (tick <= max.toInt()) {
                val angle = Math.toRadians((GAUGE_START_DEG + GAUGE_SWEEP_DEG * tick / max).toDouble())
                drawLine(
                    color = colors.textMuted.copy(alpha = 0.4f),
                    start = Offset(center.x + (cos(angle) * inner).toFloat(), center.y + (sin(angle) * inner).toFloat()),
                    end = Offset(center.x + (cos(angle) * outer).toFloat(), center.y + (sin(angle) * outer).toFloat()),
                    strokeWidth = 1.5.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                tick += tickStep
            }
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = speed?.toString() ?: "--",
                color = colors.text,
                fontSize = (side.value * 0.27f).sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            Text(
                text = unitLabel,
                color = colors.textMuted,
                fontSize = (side.value * 0.075f).sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 4.dp, bottom = (side.value * 0.035f).dp),
            )
        }
    }
}

/** Compass dial with a needle pointing along [heading] (degrees, 0 = north). */
@Composable
fun CompassDial(
    heading: Float?,
    modifier: Modifier = Modifier,
    dialSize: Dp = 88.dp,
) {
    val colors = Auto.colors
    var unwrapped by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(heading) {
        if (heading != null) {
            val delta = ((-heading - unwrapped + 540f) % 360f + 360f) % 360f - 180f
            unwrapped += delta
        }
    }
    val rotation by animateFloatAsState(
        targetValue = unwrapped,
        animationSpec = tween(durationMillis = 250, easing = LinearOutSlowInEasing),
        label = "compass-rotation",
    )
    Box(modifier = modifier.size(dialSize), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2f
            drawCircle(color = colors.surfaceHigh, radius = radius)
            drawCircle(color = colors.outline, radius = radius, style = Stroke(width = 2.dp.toPx()))
            if (heading != null) {
                rotate(degrees = rotation, pivot = center) {
                    val needle = radius * 0.72f
                    drawLine(
                        color = colors.danger,
                        start = center,
                        end = Offset(center.x, center.y - needle),
                        strokeWidth = 5.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = colors.textMuted,
                        start = center,
                        end = Offset(center.x, center.y + needle * 0.7f),
                        strokeWidth = 5.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
            drawCircle(color = Color.White.copy(alpha = if (colors.isDark) 0.9f else 0.2f), radius = 4.dp.toPx())
        }
    }
}

/** Eight-point cardinal label for a heading in degrees. */
fun cardinal(heading: Float): String {
    val labels = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    val index = (((heading % 360f) + 360f) % 360f / 45f + 0.5f).toInt() % labels.size
    return labels[index]
}
