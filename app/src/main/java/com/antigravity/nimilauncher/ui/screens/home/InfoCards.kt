package com.antigravity.nimilauncher.ui.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbCloudy
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.text.format.DateFormat
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.CardStyle
import com.antigravity.nimilauncher.data.TemperatureUnit
import com.antigravity.nimilauncher.data.TimeFormat
import com.antigravity.nimilauncher.data.Weather
import com.antigravity.nimilauncher.data.temperatureIn
import com.antigravity.nimilauncher.data.weatherLabel
import com.antigravity.nimilauncher.ui.WeatherStatus
import com.antigravity.nimilauncher.ui.WeatherUi
import com.antigravity.nimilauncher.ui.clockParts
import com.antigravity.nimilauncher.ui.components.AutoCard
import com.antigravity.nimilauncher.ui.components.rememberNow
import com.antigravity.nimilauncher.ui.theme.Auto
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val CardPadding = PaddingValues(14.dp)

/** Big clock honouring the 12/24-hour setting, with the weekday and date on the right. */
@Composable
fun ClockCard(timeFormat: TimeFormat, cardStyle: CardStyle, modifier: Modifier = Modifier) {
    if (cardStyle == CardStyle.GAUGE) {
        GaugeClockCard(timeFormat, modifier)
        return
    }
    val colors = Auto.colors
    val context = LocalContext.current
    val now by rememberNow()
    val clock = remember(now / 1000, timeFormat) { context.clockParts(timeFormat, now) }
    val dateLine = remember(now / 60_000L) {
        val locale = Locale.getDefault()
        val pattern = DateFormat.getBestDateTimePattern(locale, "MMMd")
        ClockDate(
            weekday = SimpleDateFormat("EEE", locale).format(Date(now)).uppercase(locale),
            date = SimpleDateFormat(pattern, locale).format(Date(now)),
        )
    }
    AutoCard(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        containerColor = colors.surfaceHigh,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val timeSize = minOf(maxHeight.value * 0.52f, maxWidth.value * 0.17f).coerceIn(24f, 64f)
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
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
                            modifier = Modifier.padding(bottom = (timeSize * 0.14f).dp),
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(text = dateLine.weekday, color = colors.textMuted, fontSize = 13.sp, maxLines = 1)
                    Text(
                        text = dateLine.date,
                        color = colors.accent,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

private data class ClockDate(val weekday: String, val date: String)

/** Month, weekday and the previous / today / next day numbers with today in the accent colour. */
@Composable
fun CalendarCard(modifier: Modifier = Modifier) {
    val colors = Auto.colors
    val now by rememberNow()
    val day = now / 60_000L
    val info = remember(day) {
        val locale = Locale.getDefault()
        val calendar = Calendar.getInstance().apply { timeInMillis = now }
        fun dayOfMonth(offset: Int): Int = (calendar.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, offset) }
            .get(Calendar.DAY_OF_MONTH)
        CalendarInfo(
            month = SimpleDateFormat("MMMM", locale).format(Date(now)),
            weekday = SimpleDateFormat("EEEE", locale).format(Date(now)),
            previous = dayOfMonth(-1),
            today = dayOfMonth(0),
            next = dayOfMonth(1),
        )
    }
    AutoCard(modifier = modifier, contentPadding = CardPadding) {
        Box(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopStart),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${info.weekday}, ${info.month}",
                    color = colors.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(20.dp))
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.Center),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = info.previous.toString(), color = colors.textMuted.copy(alpha = 0.4f), fontSize = 32.sp, fontWeight = FontWeight.Bold)
                Text(text = info.today.toString(), color = colors.accent, fontSize = 42.sp, fontWeight = FontWeight.Bold)
                Text(text = info.next.toString(), color = colors.textMuted.copy(alpha = 0.4f), fontSize = 32.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

private data class CalendarInfo(
    val month: String,
    val weekday: String,
    val previous: Int,
    val today: Int,
    val next: Int,
)

/** Current condition, temperature in the chosen unit and the city name from reverse geocoding. */
@Composable
fun WeatherCard(
    state: WeatherUi,
    city: String?,
    unit: TemperatureUnit,
    modifier: Modifier = Modifier,
) {
    val colors = Auto.colors
    val weather = state.weather
    AutoCard(modifier = modifier, contentPadding = CardPadding) {
        Box(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopStart),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (weather != null) {
                        stringResource(weatherLabel(weather.code))
                    } else {
                        stringResource(
                            when (state.status) {
                                WeatherStatus.LOADING -> R.string.weather_loading
                                WeatherStatus.NO_LOCATION -> R.string.weather_no_location
                                else -> R.string.weather_offline
                            },
                        )
                    },
                    color = colors.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = weather?.let { weatherIcon(it) } ?: Icons.Rounded.CloudOff,
                    contentDescription = null,
                    tint = if (weather != null) colors.text else colors.textMuted,
                    modifier = Modifier.size(22.dp),
                )
            }
            if (weather != null) {
                val degrees = temperatureIn(unit, weather.temperatureC).roundToInt()
                val symbol = if (unit == TemperatureUnit.CELSIUS) "C" else "F"
                Text(
                    text = "$degrees°$symbol",
                    color = colors.accent,
                    fontSize = 40.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            if (!city.isNullOrBlank()) {
                Text(
                    text = city,
                    color = colors.textMuted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomStart),
                )
            }
        }
    }
}

private fun weatherIcon(weather: Weather): ImageVector = when (weather.code) {
    0 -> if (weather.isDay) Icons.Rounded.WbSunny else Icons.Rounded.NightsStay
    1, 2 -> if (weather.isDay) Icons.Rounded.WbCloudy else Icons.Rounded.NightsStay
    3, 45, 48 -> Icons.Rounded.Cloud
    in 51..67, in 80..82 -> Icons.Rounded.WaterDrop
    in 71..77, 85, 86 -> Icons.Rounded.AcUnit
    in 95..99 -> Icons.Rounded.FlashOn
    else -> Icons.Rounded.Cloud
}
