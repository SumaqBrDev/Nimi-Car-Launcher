package com.antigravity.nimilauncher.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.DistanceUnit
import com.antigravity.nimilauncher.data.SpeedUnit
import com.antigravity.nimilauncher.data.speedIn
import com.antigravity.nimilauncher.navigation.GuidanceStatus
import com.antigravity.nimilauncher.navigation.NavUiState
import com.antigravity.nimilauncher.ui.components.AutoCard
import com.antigravity.nimilauncher.ui.formatDistance
import com.antigravity.nimilauncher.ui.screens.nav.maneuverIcon
import com.antigravity.nimilauncher.ui.theme.Auto

private const val MOVING_SPEED_MPS = 0.55f
private const val METERS_PER_DASH_CYCLE = 9f
private const val MAX_CYCLES_PER_SECOND = 2.5f
private const val NANOS_PER_SECOND = 1_000_000_000f
private const val DASH_COUNT = 8
private const val DASH_FILL = 0.45f
private const val HORIZON = 0.34f
private const val ROAD_TOP_HALF = 0.05f
private const val ROAD_BOTTOM_HALF = 0.46f

private val CarLight = Color(0xFFFF4D4D)
private val CarTyre = Color(0xFF111214)
private val CarGlass = Color(0xFF1B1C1F)

/**
 * Decorative "road view": a perspective road whose lane dashes scroll with the current speed, a
 * simple car seen from behind, the speed on top and, while guiding, the next manoeuvre in a corner.
 * The scroll runs only while the vehicle moves and the screen is started; otherwise it is static.
 */
@Composable
fun RoadViewCard(
    speedMps: Float?,
    speedUnit: SpeedUnit,
    distanceUnit: DistanceUnit,
    nav: NavUiState,
    modifier: Modifier = Modifier,
) {
    val colors = Auto.colors
    val context = LocalContext.current
    val moving = (speedMps ?: 0f) >= MOVING_SPEED_MPS
    val latestSpeed by rememberUpdatedState(speedMps ?: 0f)
    var phase by remember { mutableFloatStateOf(0f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(moving, lifecycle) {
        if (!moving) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var last = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                val seconds = (now - last) / NANOS_PER_SECOND
                last = now
                val cycles = minOf(latestSpeed / METERS_PER_DASH_CYCLE, MAX_CYCLES_PER_SECOND)
                phase = (phase + cycles * seconds) % 1f
            }
        }
    }

    val speed = speedMps?.let { speedIn(speedUnit, it) } ?: 0
    val title = stringResource(R.string.road_view_title)
    val step = nav.maneuver?.takeIf {
        nav.status == GuidanceStatus.GUIDING || nav.status == GuidanceStatus.REROUTING
    }
    val accent = colors.accent
    val roadColor = colors.text.copy(alpha = 0.10f)
    val edgeColor = colors.textMuted
    val dashColor = colors.text.copy(alpha = 0.85f)

    AutoCard(
        modifier = modifier.semantics { contentDescription = title },
        contentPadding = PaddingValues(0.dp),
        containerColor = colors.surfaceHigh,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier.fillMaxSize().drawWithCache {
                    // Geometry depends only on the size; the per-frame phase is read inside the draw block.
                    val road = roadPath(size)
                    val car = carShapes(size)
                    onDrawBehind {
                        drawRoad(road, phase, edgeColor, roadColor, dashColor)
                        drawCar(car, accent)
                    }
                },
            )
            Column(
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = speed.toString(),
                    color = colors.text,
                    fontSize = 46.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(if (speedUnit == SpeedUnit.KMH) R.string.unit_kmh else R.string.unit_mph),
                    color = colors.textMuted,
                    fontSize = 14.sp,
                )
            }
            Text(
                text = title,
                color = colors.textMuted,
                fontSize = 12.sp,
                modifier = Modifier.align(Alignment.TopStart).padding(start = 14.dp, top = 12.dp),
            )
            if (step != null) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surface)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(maneuverIcon(step.maneuver), contentDescription = null, tint = accent, modifier = Modifier.size(28.dp))
                    step.distanceToStepM?.let { meters ->
                        Text(
                            text = context.formatDistance(distanceUnit, meters.toDouble()),
                            color = colors.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

/** Fraction of the road half-width at screen depth [p] (0 at the horizon, 1 at the bottom edge). */
private fun halfWidth(p: Float, width: Float): Float =
    width * (ROAD_TOP_HALF + (ROAD_BOTTOM_HALF - ROAD_TOP_HALF) * p)

private val RoadSides = intArrayOf(-1, 1)
private val DashLanes = floatArrayOf(-1f / 3f, 1f / 3f)

/** Road surface trapezoid for a canvas of [size]. */
private fun roadPath(size: Size): Path {
    val horizonY = size.height * HORIZON
    val centerX = size.width / 2f
    return Path().apply {
        moveTo(centerX - halfWidth(0f, size.width), horizonY)
        lineTo(centerX + halfWidth(0f, size.width), horizonY)
        lineTo(centerX + halfWidth(1f, size.width), size.height)
        lineTo(centerX - halfWidth(1f, size.width), size.height)
        close()
    }
}

private fun DrawScope.drawRoad(road: Path, phase: Float, edgeColor: Color, roadColor: Color, dashColor: Color) {
    val horizonY = size.height * HORIZON
    val span = size.height - horizonY
    val centerX = size.width / 2f
    drawPath(road, roadColor)
    for (side in RoadSides) {
        drawLine(
            color = edgeColor,
            start = Offset(centerX + side * halfWidth(0f, size.width), horizonY),
            end = Offset(centerX + side * halfWidth(1f, size.width), size.height),
            strokeWidth = 3.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
    for (lane in DashLanes) {
        for (index in 0 until DASH_COUNT) {
            val start = ((index + phase) / DASH_COUNT).let { it * it }
            val end = (((index + phase + DASH_FILL) / DASH_COUNT).coerceAtMost(1f)).let { it * it }
            if (end <= start) continue
            val startY = horizonY + span * start
            val endY = horizonY + span * end
            drawLine(
                color = dashColor,
                start = Offset(centerX + lane * halfWidth(start, size.width) * 2f, startY),
                end = Offset(centerX + lane * halfWidth(end, size.width) * 2f, endY),
                strokeWidth = (1f + 5f * end).dp.toPx(),
                cap = StrokeCap.Butt,
            )
        }
    }
}

/** Car roof and window outlines, rebuilt only when the canvas size changes. */
private class CarShapes(val cabin: Path, val glass: Path)

private fun carShapes(size: Size): CarShapes {
    val carWidth = size.width * 0.28f
    val carHeight = carWidth * 0.62f
    val left = (size.width - carWidth) / 2f
    val bottom = size.height * 0.93f
    val top = bottom - carHeight
    val cabin = Path().apply {
        moveTo(left + carWidth * 0.18f, top + carHeight * 0.42f)
        lineTo(left + carWidth * 0.28f, top)
        lineTo(left + carWidth * 0.72f, top)
        lineTo(left + carWidth * 0.82f, top + carHeight * 0.42f)
        close()
    }
    val glass = Path().apply {
        moveTo(left + carWidth * 0.23f, top + carHeight * 0.40f)
        lineTo(left + carWidth * 0.31f, top + carHeight * 0.1f)
        lineTo(left + carWidth * 0.69f, top + carHeight * 0.1f)
        lineTo(left + carWidth * 0.77f, top + carHeight * 0.40f)
        close()
    }
    return CarShapes(cabin, glass)
}

private fun DrawScope.drawCar(shapes: CarShapes, body: Color) {
    val carWidth = size.width * 0.28f
    val carHeight = carWidth * 0.62f
    val left = (size.width - carWidth) / 2f
    val bottom = size.height * 0.93f
    val top = bottom - carHeight
    val darker = lerp(body, Color.Black, 0.35f)

    drawOval(
        color = Color.Black.copy(alpha = 0.28f),
        topLeft = Offset(left - carWidth * 0.04f, bottom - carHeight * 0.12f),
        size = Size(carWidth * 1.08f, carHeight * 0.26f),
    )
    val wheel = Size(carWidth * 0.16f, carHeight * 0.34f)
    drawRoundRect(CarTyre, Offset(left + carWidth * 0.02f, bottom - wheel.height), wheel, CornerRadius(4.dp.toPx()))
    drawRoundRect(CarTyre, Offset(left + carWidth * 0.82f, bottom - wheel.height), wheel, CornerRadius(4.dp.toPx()))

    drawPath(shapes.cabin, darker)
    drawPath(shapes.glass, CarGlass.copy(alpha = 0.85f))
    drawRoundRect(
        color = body,
        topLeft = Offset(left, top + carHeight * 0.38f),
        size = Size(carWidth, carHeight * 0.50f),
        cornerRadius = CornerRadius(8.dp.toPx()),
    )
    val light = Size(carWidth * 0.2f, carHeight * 0.14f)
    drawRoundRect(CarLight, Offset(left + carWidth * 0.06f, top + carHeight * 0.50f), light, CornerRadius(3.dp.toPx()))
    drawRoundRect(CarLight, Offset(left + carWidth * 0.74f, top + carHeight * 0.50f), light, CornerRadius(3.dp.toPx()))
}
