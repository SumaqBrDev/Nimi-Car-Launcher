package com.antigravity.nimilauncher.ui.screens.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.TemperatureUnit
import com.antigravity.nimilauncher.data.obd.ObdState
import com.antigravity.nimilauncher.data.temperatureIn
import com.antigravity.nimilauncher.ui.components.AutoCard
import com.antigravity.nimilauncher.ui.theme.Auto
import java.util.Locale
import kotlin.math.roundToInt

private const val GAUGE_START_DEG = 150f
private const val GAUGE_SWEEP_DEG = 240f
private const val MAX_RPM = 8000f
private const val COOLANT_MIN_C = 40f
private const val COOLANT_MAX_C = 120f
private const val COOLANT_HOT_C = 110
private const val VOLTAGE_MIN = 9f
private const val VOLTAGE_MAX = 16f
private const val VOLTAGE_LOW = 11.8
private const val MAX_KPA = 255f
private const val WIDE_ASPECT = 2.2f
private const val NO_VALUE = "--"

/** One compact arc gauge: [fraction] of the arc is filled, [value] sits inside, [label] underneath. */
private data class EngineGauge(val label: String, val value: String, val fraction: Float, val alert: Boolean)

/**
 * Engine summary fed by the OBD-II adapter: RPM, coolant temperature, battery voltage and intake pressure
 * as four small arc gauges ("--" while a value is unknown) and a status dot that is green while connected.
 * Wide slots lay the gauges out in one row, narrow ones in a 2x2 grid.
 */
@Composable
fun EngineCard(state: ObdState, temperatureUnit: TemperatureUnit, modifier: Modifier = Modifier) {
    val colors = Auto.colors
    val readings = state.readings
    val tempLabel = stringResource(if (temperatureUnit == TemperatureUnit.CELSIUS) R.string.unit_celsius else R.string.unit_fahrenheit)
    val coolantC = readings.coolantC
    val voltage = readings.voltage
    val gauges = listOf(
        EngineGauge(
            label = stringResource(R.string.engine_rpm),
            value = readings.rpm?.toString() ?: NO_VALUE,
            fraction = (readings.rpm ?: 0) / MAX_RPM,
            alert = false,
        ),
        EngineGauge(
            label = "${stringResource(R.string.engine_coolant)} $tempLabel",
            value = coolantC?.let { temperatureIn(temperatureUnit, it.toDouble()).roundToInt().toString() } ?: NO_VALUE,
            fraction = ((coolantC ?: 0) - COOLANT_MIN_C) / (COOLANT_MAX_C - COOLANT_MIN_C),
            alert = coolantC != null && coolantC >= COOLANT_HOT_C,
        ),
        EngineGauge(
            label = "${stringResource(R.string.engine_battery)} ${stringResource(R.string.unit_volt)}",
            value = voltage?.let { String.format(Locale.US, "%.1f", it) } ?: NO_VALUE,
            fraction = ((voltage?.toFloat() ?: 0f) - VOLTAGE_MIN) / (VOLTAGE_MAX - VOLTAGE_MIN),
            alert = voltage != null && voltage < VOLTAGE_LOW,
        ),
        EngineGauge(
            label = "${stringResource(R.string.engine_intake)} ${stringResource(R.string.unit_kpa)}",
            value = readings.intakeKpa?.toString() ?: NO_VALUE,
            fraction = (readings.intakeKpa ?: 0) / MAX_KPA,
            alert = false,
        ),
    )
    val statusText = stringResource(if (state.connected) R.string.engine_connected else R.string.engine_disconnected)

    AutoCard(modifier = modifier, contentPadding = PaddingValues(12.dp)) {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.engine_title),
                    color = colors.textMuted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (state.connected) colors.good else colors.textMuted.copy(alpha = 0.6f))
                        .semantics { contentDescription = statusText },
                )
            }
            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (maxWidth.value / maxHeight.value >= WIDE_ASPECT) {
                    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        gauges.forEach { EngineGaugeView(it, Modifier.weight(1f).fillMaxHeight()) }
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        gauges.chunked(2).forEach { pair ->
                            Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                pair.forEach { EngineGaugeView(it, Modifier.weight(1f).fillMaxHeight()) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EngineGaugeView(gauge: EngineGauge, modifier: Modifier = Modifier) {
    val colors = Auto.colors
    val arcColor: Color = if (gauge.alert) colors.danger else colors.accent
    val fraction = gauge.fraction.coerceIn(0f, 1f)
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight)
            Box(modifier = Modifier.size(side), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = size.minDimension * 0.11f
                    val inset = stroke / 2f
                    val topLeft = Offset(inset, inset)
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    drawArc(
                        color = colors.outline,
                        startAngle = GAUGE_START_DEG,
                        sweepAngle = GAUGE_SWEEP_DEG,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                    if (fraction > 0.001f) {
                        drawArc(
                            color = arcColor,
                            startAngle = GAUGE_START_DEG,
                            sweepAngle = GAUGE_SWEEP_DEG * fraction,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Round),
                        )
                    }
                }
                Text(
                    text = gauge.value,
                    color = if (gauge.alert) colors.danger else colors.text,
                    fontSize = (side.value * 0.27f).coerceAtLeast(10f).sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
        Text(text = gauge.label, color = colors.textMuted, fontSize = 11.sp, maxLines = 1)
    }
}
