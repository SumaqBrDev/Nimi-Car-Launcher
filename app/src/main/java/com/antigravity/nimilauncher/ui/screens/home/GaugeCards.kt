package com.antigravity.nimilauncher.ui.screens.home

import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antigravity.nimilauncher.data.SpeedUnit
import com.antigravity.nimilauncher.data.TimeFormat
import com.antigravity.nimilauncher.ui.clockParts
import com.antigravity.nimilauncher.ui.components.AutoCard
import com.antigravity.nimilauncher.ui.components.rememberNow
import com.antigravity.nimilauncher.ui.theme.Auto
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

private const val DEGREES_PER_HOUR = 30f
private const val DEGREES_PER_MINUTE = 6f
private const val FULL_CIRCLE = 360f
private const val SECONDS_PER_MINUTE = 60f
private const val MINUTES_PER_HOUR = 60f
private const val HOURS_ON_FACE = 12f
private const val TOP_DEG = -90f
private const val SPEED_START_DEG = 150f
private const val SPEED_SWEEP_DEG = 240f
private const val MAX_KMH = 200f
private const val MAX_MPH = 120f

/** Gauge variant of the clock: analog face with a seconds ring, digital time and date beside it. */
@Composable
fun GaugeClockCard(timeFormat: TimeFormat, modifier: Modifier = Modifier) {
    val colors = Auto.colors
    val context = LocalContext.current
    val now by rememberNow()
    val clock = remember(now / 1000, timeFormat) { context.clockParts(timeFormat, now) }
    val dateLine = remember(now / 60_000L) {
        val locale = Locale.getDefault()
        val pattern = DateFormat.getBestDateTimePattern(locale, "EEEMMMd")
        SimpleDateFormat(pattern, locale).format(Date(now))
    }
    val calendar = remember(now / 1000) { Calendar.getInstance().apply { timeInMillis = now } }
    val seconds = calendar.get(Calendar.SECOND) / SECONDS_PER_MINUTE
    val minutes = calendar.get(Calendar.MINUTE) + seconds
    val hours = (calendar.get(Calendar.HOUR) % HOURS_ON_FACE.toInt()) + minutes / MINUTES_PER_HOUR

    AutoCard(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        containerColor = colors.surfaceHigh,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            // The dial never takes more than ~40% of the width, so the digital time always fits beside it.
            val dial = minOf(maxHeight, maxWidth * 0.4f)
            val textWidth = (maxWidth - dial - 14.dp).value
            val timeSize = minOf(maxHeight.value * 0.42f, textWidth * 0.26f).coerceIn(16f, 48f)
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Canvas(modifier = Modifier.size(dial)) {
                    drawClockFace(
                        hours = hours,
                        minutes = minutes,
                        seconds = seconds,
                        text = colors.text,
                        muted = colors.textMuted,
                        track = colors.outline,
                        accent = colors.accent,
                    )
                }
                Column(verticalArrangement = Arrangement.Center) {
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = clock.time,
                            color = colors.text,
                            fontSize = timeSize.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        clock.suffix?.let {
                            Text(
                                text = it,
                                color = colors.text,
                                fontSize = (timeSize * 0.4f).sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(bottom = (timeSize * 0.14f).dp),
                            )
                        }
                    }
                    Text(text = dateLine, color = colors.accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}

private fun DrawScope.drawClockFace(
    hours: Float,
    minutes: Float,
    seconds: Float,
    text: Color,
    muted: Color,
    track: Color,
    accent: Color,
) {
    val ring = size.minDimension * 0.06f
    val inset = ring / 2f
    val arcSize = Size(size.width - ring, size.height - ring)
    drawArc(
        color = track,
        startAngle = 0f,
        sweepAngle = FULL_CIRCLE,
        useCenter = false,
        topLeft = Offset(inset, inset),
        size = arcSize,
        style = Stroke(width = ring),
    )
    drawArc(
        color = accent,
        startAngle = TOP_DEG,
        sweepAngle = FULL_CIRCLE * seconds,
        useCenter = false,
        topLeft = Offset(inset, inset),
        size = arcSize,
        style = Stroke(width = ring, cap = StrokeCap.Round),
    )
    val radius = size.minDimension / 2f
    val center = Offset(size.width / 2f, size.height / 2f)
    for (mark in 0 until 12) {
        val angle = Math.toRadians((mark * DEGREES_PER_HOUR + TOP_DEG).toDouble())
        val outer = radius - ring * 1.7f
        val inner = outer - ring * if (mark % 3 == 0) 1.6f else 0.9f
        drawLine(
            color = muted.copy(alpha = if (mark % 3 == 0) 0.8f else 0.4f),
            start = Offset(center.x + (cos(angle) * inner).toFloat(), center.y + (sin(angle) * inner).toFloat()),
            end = Offset(center.x + (cos(angle) * outer).toFloat(), center.y + (sin(angle) * outer).toFloat()),
            strokeWidth = ring * 0.4f,
            cap = StrokeCap.Round,
        )
    }
    drawHand(center, hours * DEGREES_PER_HOUR, radius * 0.4f, ring * 0.9f, text)
    drawHand(center, minutes * DEGREES_PER_MINUTE, radius * 0.6f, ring * 0.65f, text)
    drawCircle(color = accent, radius = ring * 0.8f, center = center)
}

private fun DrawScope.drawHand(
    center: Offset,
    degreesFromTop: Float,
    length: Float,
    width: Float,
    color: Color,
) {
    val angle = Math.toRadians((degreesFromTop + TOP_DEG).toDouble())
    drawLine(
        color = color,
        start = center,
        end = Offset(center.x + (cos(angle) * length).toFloat(), center.y + (sin(angle) * length).toFloat()),
        strokeWidth = width,
        cap = StrokeCap.Round,
    )
}

/**
 * Gauge variant of the speedometer: the speed as a large number inside a 240 degree arc whose filled
 * part is the speed over a fixed scale maximum (200 km/h or 120 mph). [speed] is already in [unit].
 */
@Composable
fun GaugeSpeedometer(speed: Int?, unit: SpeedUnit, unitLabel: String, modifier: Modifier = Modifier) {
    val colors = Auto.colors
    val max = if (unit == SpeedUnit.KMH) MAX_KMH else MAX_MPH
    val fraction = ((speed ?: 0) / max).coerceIn(0f, 1f)
    BoxWithConstraints(modifier = modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth, maxHeight)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = size.minDimension * 0.05f
            val inset = stroke / 2f + size.minDimension * 0.02f
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)
            drawArc(
                color = colors.outline,
                startAngle = SPEED_START_DEG,
                sweepAngle = SPEED_SWEEP_DEG,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            if (fraction > 0.001f) {
                drawArc(
                    color = colors.accent,
                    startAngle = SPEED_START_DEG,
                    sweepAngle = SPEED_SWEEP_DEG * fraction,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = speed?.toString() ?: "--",
                color = colors.text,
                fontSize = (side.value * 0.34f).sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            Text(
                text = unitLabel,
                color = colors.textMuted,
                fontSize = (side.value * 0.08f).sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}
