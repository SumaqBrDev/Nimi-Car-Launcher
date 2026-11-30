package com.antigravity.nimilauncher.ui.screens.nav

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.DistanceUnit
import com.antigravity.nimilauncher.navigation.PlaceResult
import com.antigravity.nimilauncher.ui.PlacePanel
import com.antigravity.nimilauncher.ui.components.TouchTarget
import com.antigravity.nimilauncher.ui.components.tappable
import com.antigravity.nimilauncher.ui.formatDistance
import com.antigravity.nimilauncher.ui.theme.Auto
import java.util.Locale

/**
 * Overlay list of search suggestions or nearby places. Each row shows name, address, distance and,
 * for category results, rating and open-now. Tapping a row picks it as the destination.
 */
@Composable
fun PlaceList(
    panel: PlacePanel,
    distanceUnit: DistanceUnit,
    onPick: (PlaceResult) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Auto.colors
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(colors.surface.copy(alpha = LIST_ALPHA))
            .border(1.dp, colors.outline, shape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = panel.titleRes?.let { stringResource(it) } ?: stringResource(R.string.nav_suggestions),
                color = colors.textMuted,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (panel.loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.5.dp,
                    color = colors.accent,
                )
            }
            Box(
                modifier = Modifier
                    .size(TouchTarget)
                    .clip(CircleShape)
                    .tappable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.nav_dismiss), tint = colors.textMuted)
            }
        }
        LazyColumn(modifier = Modifier.heightIn(max = LIST_MAX_HEIGHT)) {
            items(panel.items, key = { it.id.ifEmpty { it.name + it.address } }) { place ->
                PlaceRow(place, distanceUnit, onClick = { onPick(place) })
            }
        }
    }
}

@Composable
private fun PlaceRow(place: PlaceResult, distanceUnit: DistanceUnit, onClick: () -> Unit) {
    val colors = Auto.colors
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TouchTarget)
            .tappable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(Icons.Rounded.Place, contentDescription = null, tint = colors.accent, modifier = Modifier.size(26.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = place.name,
                color = colors.text,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (place.address.isNotBlank()) {
                Text(
                    text = place.address,
                    color = colors.textMuted,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            place.distanceM?.let {
                Text(
                    text = context.formatDistance(distanceUnit, it),
                    color = colors.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            val extras = listOfNotNull(
                place.rating?.let { String.format(Locale.getDefault(), "%.1f", it) + " ★" },
            )
            if (extras.isNotEmpty()) {
                Text(text = extras.joinToString("  "), color = colors.textMuted, fontSize = 13.sp)
            }
            place.openNow?.let { open ->
                Text(
                    text = stringResource(if (open) R.string.nav_open_now else R.string.nav_closed),
                    color = if (open) colors.good else colors.danger,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

private const val LIST_ALPHA = 0.96f
private val LIST_MAX_HEIGHT = 340.dp
