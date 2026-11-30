package com.antigravity.nimilauncher.ui.screens.nav

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.navigation.LaneArrow
import com.antigravity.nimilauncher.navigation.LaneInfo
import com.antigravity.nimilauncher.ui.theme.Auto
import com.google.android.libraries.mapsplatform.turnbyturn.model.LaneDirection.LaneShape
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private val LaneWidth = 40.dp
private val LaneHeight = 56.dp
private const val OVERLAY_ALPHA = 0.92f
private const val MUTED_ALPHA = 0.55f
private const val HIGHLIGHT_ALPHA = 0.18f
private const val ARROW_HEAD_DEGREES = 30f

/**
 * Compact lane strip for the upcoming step: one painted-arrow cell per lane, lanes that lead along
 * the route highlighted with the accent colour and the others muted. Nothing is drawn without lanes.
 */
@Composable
fun LaneStrip(lanes: List<LaneInfo>, modifier: Modifier = Modifier) {
    if (lanes.isEmpty()) return
    val colors = Auto.colors
    val description = stringResource(R.string.nav_lanes)
    Row(
        modifier = modifier
            .semantics { contentDescription = description }
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surface.copy(alpha = OVERLAY_ALPHA))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        lanes.forEach { LaneCell(it) }
    }
}

@Composable
private fun LaneCell(lane: LaneInfo) {
    val colors = Auto.colors
    val active = colors.accent
    val muted = colors.textMuted.copy(alpha = MUTED_ALPHA)
    val highlight = if (lane.recommended) active.copy(alpha = HIGHLIGHT_ALPHA) else Color.Transparent
    Canvas(
        modifier = Modifier
            .width(LaneWidth)
            .height(LaneHeight)
            .clip(RoundedCornerShape(8.dp))
            .background(highlight),
    ) {
        // Muted arrows first so a recommended arrow of the same lane is never covered.
        lane.arrows.sortedBy { it.recommended }.forEach { arrow ->
            drawLaneArrow(arrow, if (arrow.recommended) active else muted)
        }
    }
}

/** Heading of a lane shape in degrees clockwise from straight ahead; null for U-turns. */
private fun headingOf(shape: Int): Float? = when (shape) {
    LaneShape.SLIGHT_LEFT -> -45f
    LaneShape.SLIGHT_RIGHT -> 45f
    LaneShape.NORMAL_LEFT -> -90f
    LaneShape.NORMAL_RIGHT -> 90f
    LaneShape.SHARP_LEFT -> -135f
    LaneShape.SHARP_RIGHT -> 135f
    LaneShape.U_TURN_LEFT, LaneShape.U_TURN_RIGHT -> null
    else -> 0f
}

private fun DrawScope.drawLaneArrow(arrow: LaneArrow, color: Color) {
    val stroke = Stroke(width = size.width * 0.12f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val centerX = size.width / 2f
    val baseY = size.height * 0.92f
    val path = Path()
    val tip: Offset
    val direction: Offset
    val heading = headingOf(arrow.shape)
    if (heading == null) {
        val leftTurn = arrow.shape == LaneShape.U_TURN_LEFT
        val radius = size.width * 0.2f
        val stemX = if (leftTurn) centerX + radius else centerX - radius
        val endX = if (leftTurn) centerX - radius else centerX + radius
        val arcY = size.height * 0.34f
        path.moveTo(stemX, baseY)
        path.lineTo(stemX, arcY)
        path.arcTo(
            rect = Rect(centerX - radius, arcY - radius, centerX + radius, arcY + radius),
            startAngleDegrees = if (leftTurn) 0f else 180f,
            sweepAngleDegrees = if (leftTurn) -180f else 180f,
            forceMoveTo = false,
        )
        tip = Offset(endX, size.height * 0.62f)
        path.lineTo(tip.x, tip.y)
        direction = Offset(0f, 1f)
    } else {
        val radians = Math.toRadians(heading.toDouble())
        direction = Offset(sin(radians).toFloat(), -cos(radians).toFloat())
        path.moveTo(centerX, baseY)
        if (heading == 0f) {
            tip = Offset(centerX, size.height * 0.1f)
        } else {
            val pivot = Offset(centerX, size.height * 0.58f)
            val length = min(size.height * 0.4f, size.width * 0.42f)
            path.lineTo(pivot.x, pivot.y)
            tip = Offset(pivot.x + direction.x * length, pivot.y + direction.y * length)
        }
        path.lineTo(tip.x, tip.y)
    }
    drawPath(path, color, style = stroke)
    drawArrowHead(tip, direction, color, stroke)
}

private fun DrawScope.drawArrowHead(tip: Offset, direction: Offset, color: Color, stroke: Stroke) {
    val length = size.width * 0.26f
    for (sign in intArrayOf(-1, 1)) {
        val radians = Math.toRadians(180.0 + sign * ARROW_HEAD_DEGREES)
        val rotatedX = direction.x * cos(radians) - direction.y * sin(radians)
        val rotatedY = direction.x * sin(radians) + direction.y * cos(radians)
        drawLine(
            color = color,
            start = tip,
            end = Offset(tip.x + rotatedX.toFloat() * length, tip.y + rotatedY.toFloat() * length),
            strokeWidth = stroke.width,
            cap = StrokeCap.Round,
        )
    }
}
