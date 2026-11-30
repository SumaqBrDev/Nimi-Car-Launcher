package com.antigravity.nimilauncher.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.lerp
import androidx.palette.graphics.Palette
import com.antigravity.nimilauncher.ui.theme.Auto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Card background derived from the dominant colour of [art], animated when the track changes.
 * The swatch is blended with [base] so text keeps its contrast; without artwork [base] is returned.
 */
@Composable
fun rememberArtTint(art: ImageBitmap?, base: Color = Auto.colors.surface): State<Color> {
    val colors = Auto.colors
    val dominant by produceState<Color?>(initialValue = null, key1 = art, key2 = colors.isDark) {
        value = art?.let { image ->
            withContext(Dispatchers.Default) {
                runCatching {
                    val palette = Palette.from(image.asAndroidBitmap()).maximumColorCount(PALETTE_COLORS).generate()
                    val swatch = if (colors.isDark) {
                        palette.darkMutedSwatch ?: palette.dominantSwatch
                    } else {
                        palette.lightMutedSwatch ?: palette.dominantSwatch
                    }
                    swatch?.let { Color(it.rgb) }
                }.getOrNull()
            }
        }
    }
    val target = dominant?.let { lerp(base, it, TINT_STRENGTH) } ?: base
    return animateColorAsState(targetValue = target, animationSpec = tween(TINT_MS), label = "art-tint")
}

private const val PALETTE_COLORS = 16
private const val TINT_STRENGTH = 0.85f
private const val TINT_MS = 700

