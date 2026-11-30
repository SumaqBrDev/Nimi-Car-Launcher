package com.antigravity.nimilauncher.ui.screens.home

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.MaintenanceKind
import com.antigravity.nimilauncher.data.MaintenanceLevel
import com.antigravity.nimilauncher.data.MaintenanceState
import com.antigravity.nimilauncher.data.MaintenanceStatus
import com.antigravity.nimilauncher.ui.components.AutoCard
import com.antigravity.nimilauncher.ui.components.tappable
import com.antigravity.nimilauncher.ui.theme.Auto
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val AmberLevel = Color(0xFFFFB300)
private val RingSize = 76.dp
private const val RING_START_DEGREES = -90f
private const val FULL_CIRCLE_DEGREES = 360f

/** String resource naming a maintenance item. */
@StringRes
fun maintenanceKindName(kind: MaintenanceKind): Int = when (kind) {
    MaintenanceKind.OIL -> R.string.maintenance_oil
    MaintenanceKind.TIRES -> R.string.maintenance_tires
    MaintenanceKind.FILTERS -> R.string.maintenance_filters
    MaintenanceKind.BATTERY -> R.string.maintenance_battery
}

/** Formats a distance in kilometres with a locale grouping separator and no decimals. */
fun formatKm(km: Double): String = String.format(Locale.getDefault(), "%,.0f", km)

/** Green, amber or red for a service [level]. */
@Composable
fun maintenanceLevelColor(level: MaintenanceLevel): Color = when (level) {
    MaintenanceLevel.OK -> Auto.colors.good
    MaintenanceLevel.SOON -> AmberLevel
    MaintenanceLevel.DUE -> Auto.colors.danger
}

/** "4,200 km left" or "Overdue by 300 km" for [status]. */
@Composable
fun maintenanceStatusText(status: MaintenanceStatus): String =
    if (status.kmLeft < 0) {
        stringResource(R.string.maintenance_overdue, formatKm(abs(status.kmLeft)))
    } else {
        stringResource(R.string.maintenance_km_left, formatKm(status.kmLeft))
    }

/**
 * Maintenance summary: a progress ring for the most urgent item (kilometres left, green, amber or
 * red) with its name. Tapping it calls [onOpen] to edit the records.
 */
@Composable
fun MaintenanceCard(
    state: MaintenanceState,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Auto.colors
    val urgent = state.mostUrgent
    AutoCard(
        modifier = modifier.tappable(onClick = onOpen),
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val remaining = urgent?.let { 1f - it.usedFraction } ?: 0f
            val ringColor = urgent?.let { maintenanceLevelColor(it.level) } ?: colors.textMuted
            Box(modifier = Modifier.size(RingSize), contentAlignment = Alignment.Center) {
                val track = colors.outline
                Canvas(modifier = Modifier.size(RingSize)) {
                    val stroke = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round)
                    val inset = stroke.width / 2f
                    val arcSize = Size(size.width - stroke.width, size.height - stroke.width)
                    drawArc(track, 0f, FULL_CIRCLE_DEGREES, false, Offset(inset, inset), arcSize, style = stroke)
                    if (remaining > 0f) {
                        drawArc(
                            color = ringColor,
                            startAngle = RING_START_DEGREES,
                            sweepAngle = FULL_CIRCLE_DEGREES * remaining,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = stroke,
                        )
                    }
                }
                Text(
                    text = if (urgent != null) "${(remaining * 100).roundToInt()}%" else "--",
                    color = colors.text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.maintenance_title),
                    color = colors.textMuted,
                    fontSize = 12.sp,
                    maxLines = 1,
                )
                if (urgent != null) {
                    Text(
                        text = stringResource(maintenanceKindName(urgent.item.kind)),
                        color = colors.text,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = maintenanceStatusText(urgent),
                        color = ringColor,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Text(
                        text = stringResource(
                            if (state.odometerKm == null) R.string.maintenance_set_odometer else R.string.maintenance_record_service,
                        ),
                        color = colors.text,
                        fontSize = 14.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
