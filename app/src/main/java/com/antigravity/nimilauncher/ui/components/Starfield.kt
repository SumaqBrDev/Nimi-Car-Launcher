package com.antigravity.nimilauncher.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.antigravity.nimilauncher.ui.theme.Auto
import kotlin.math.hypot
import kotlin.random.Random

private const val STAR_COUNT = 76
private const val SEED = 2026
private const val MAX_LINKS = 22
private const val LINK_DISTANCE_FRACTION = 0.13f
private const val STAR_ALPHA_MIN = 0.12f
private const val STAR_ALPHA_RANGE = 0.30f
private const val LINK_ALPHA = 0.10f

private data class Star(val position: Offset, val radiusDp: Float, val alpha: Float, val accented: Boolean)

/**
 * Static constellation drawn behind the launcher: small low-alpha dots and a few faint links between
 * nearby points. Deterministic for a given size and tinted from the palette so it reads on light and
 * dark themes alike.
 */
@Composable
fun Starfield(modifier: Modifier = Modifier) {
    val colors = Auto.colors
    val dotColor = colors.text
    val accentColor = colors.accent
    Spacer(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val width = size.width
                val height = size.height
                val random = Random(SEED)
                val stars = List(STAR_COUNT) {
                    Star(
                        position = Offset(random.nextFloat() * width, random.nextFloat() * height),
                        radiusDp = 0.8f + random.nextFloat() * 1.4f,
                        alpha = STAR_ALPHA_MIN + random.nextFloat() * STAR_ALPHA_RANGE,
                        accented = random.nextFloat() < 0.18f,
                    )
                }
                val reach = minOf(width, height) * LINK_DISTANCE_FRACTION
                val links = buildList {
                    for (i in stars.indices) {
                        for (j in i + 1 until stars.size) {
                            val a = stars[i].position
                            val b = stars[j].position
                            if (hypot(a.x - b.x, a.y - b.y) < reach) add(a to b)
                        }
                    }
                }.take(MAX_LINKS)
                onDrawBehind {
                    links.forEach { (a, b) ->
                        drawLine(
                            color = dotColor.copy(alpha = LINK_ALPHA),
                            start = a,
                            end = b,
                            strokeWidth = 1.dp.toPx(),
                        )
                    }
                    stars.forEach { star ->
                        val tint: Color = if (star.accented) accentColor else dotColor
                        drawCircle(
                            color = tint.copy(alpha = star.alpha),
                            radius = star.radiusDp.dp.toPx(),
                            center = star.position,
                        )
                    }
                }
            },
    )
}
