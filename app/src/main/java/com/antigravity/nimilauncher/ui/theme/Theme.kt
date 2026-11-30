package com.antigravity.nimilauncher.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.antigravity.nimilauncher.data.Accent
import com.antigravity.nimilauncher.data.AppTheme

/** Semantic palette used across every screen. */
@Immutable
data class AutoColors(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val outline: Color,
    val text: Color,
    val textMuted: Color,
    val accent: Color,
    val onAccent: Color,
    val good: Color,
    val danger: Color,
)

/** Accent override colour, or null when the theme's own accent applies ([Accent.THEME]). */
private fun accentFor(accent: Accent, dark: Boolean): Color? = when (accent) {
    Accent.THEME -> null
    Accent.BLUE -> if (dark) Color(0xFF2B8CF5) else Color(0xFF0B63CE)
    Accent.CYAN -> if (dark) Color(0xFF2DD4FF) else Color(0xFF0086B3)
    Accent.AMBER -> if (dark) Color(0xFFFFB020) else Color(0xFFB36B00)
    Accent.LIME -> if (dark) Color(0xFF9BE15D) else Color(0xFF3F8A12)
    Accent.VIOLET -> if (dark) Color(0xFFA78BFA) else Color(0xFF6D4BD8)
    Accent.CORAL -> if (dark) Color(0xFFFF6B6B) else Color(0xFFD13B3B)
}

/** Preview colour for an accent swatch in settings (always the dark-mode tone). */
fun accentSwatch(accent: Accent): Color = accentFor(accent, true) ?: Color(0xFF2B8CF5)

private val LightPalette = AutoColors(
    isDark = false,
    bg = Color(0xFFEFF3F8),
    surface = Color(0xFFFFFFFF),
    surfaceHigh = Color(0xFFE3E9F1),
    outline = Color(0xFFCBD4E0),
    text = Color(0xFF0E1621),
    textMuted = Color(0xFF58667A),
    accent = Color(0xFF0B63CE),
    onAccent = Color(0xFFFFFFFF),
    good = Color(0xFF1E9E5A),
    danger = Color(0xFFC62828),
)

private val DarkPalette = AutoColors(
    isDark = true,
    bg = Color(0xFF0C0C0E),
    surface = Color(0xFF1C1D20),
    surfaceHigh = Color(0xFF28292D),
    outline = Color(0xFF2C2D31),
    text = Color(0xFFF2F4F7),
    textMuted = Color(0xFF9A9EA6),
    accent = Color(0xFF2B8CF5),
    onAccent = Color(0xFF05080C),
    good = Color(0xFF3DDC84),
    danger = Color(0xFFF0645C),
)

private val FrostPalette = AutoColors(
    isDark = false,
    bg = Color(0xFFE6F0F7),
    surface = Color(0xFFF6FAFD),
    surfaceHigh = Color(0xFFD7E6F2),
    outline = Color(0xFFBBD0E1),
    text = Color(0xFF0F2233),
    textMuted = Color(0xFF4A6176),
    accent = Color(0xFF0A78BF),
    onAccent = Color(0xFFFFFFFF),
    good = Color(0xFF1B9A63),
    danger = Color(0xFFC0392B),
)

private val PolarPalette = AutoColors(
    isDark = false,
    bg = Color(0xFFF1F1F4),
    surface = Color(0xFFFFFFFF),
    surfaceHigh = Color(0xFFE7E7EC),
    outline = Color(0xFFD2D2DA),
    text = Color(0xFF121216),
    textMuted = Color(0xFF5B5B68),
    accent = Color(0xFF5B49D6),
    onAccent = Color(0xFFFFFFFF),
    good = Color(0xFF1E9E5A),
    danger = Color(0xFFC62828),
)

private val SunsetPalette = AutoColors(
    isDark = true,
    bg = Color(0xFF140D14),
    surface = Color(0xFF241822),
    surfaceHigh = Color(0xFF33242F),
    outline = Color(0xFF402E3A),
    text = Color(0xFFFBEFE8),
    textMuted = Color(0xFFB99FA6),
    accent = Color(0xFFFF8A4C),
    onAccent = Color(0xFF1B0C05),
    good = Color(0xFF58D68D),
    danger = Color(0xFFFF6B6B),
)

private val ForestNightPalette = AutoColors(
    isDark = true,
    bg = Color(0xFF0A110D),
    surface = Color(0xFF15211A),
    surfaceHigh = Color(0xFF1F3025),
    outline = Color(0xFF284034),
    text = Color(0xFFE8F2EA),
    textMuted = Color(0xFF8FA899),
    accent = Color(0xFF7FD48F),
    onAccent = Color(0xFF04120A),
    good = Color(0xFF3DDC84),
    danger = Color(0xFFF0645C),
)

private val DeepOceanPalette = AutoColors(
    isDark = true,
    bg = Color(0xFF060E1A),
    surface = Color(0xFF0F1C2E),
    surfaceHigh = Color(0xFF182B44),
    outline = Color(0xFF223853),
    text = Color(0xFFE6F0FA),
    textMuted = Color(0xFF8CA4BF),
    accent = Color(0xFF2DD4FF),
    onAccent = Color(0xFF03121C),
    good = Color(0xFF3DDC84),
    danger = Color(0xFFF0645C),
)

private val BlossomPalette = AutoColors(
    isDark = false,
    bg = Color(0xFFFBEFF1),
    surface = Color(0xFFFFF8F9),
    surfaceHigh = Color(0xFFF6DFE3),
    outline = Color(0xFFE8C6CD),
    text = Color(0xFF2A1218),
    textMuted = Color(0xFF7A525B),
    accent = Color(0xFFC21B3F),
    onAccent = Color(0xFFFFFFFF),
    good = Color(0xFF1E9E5A),
    danger = Color(0xFFB3261E),
)

private val EspressoPalette = AutoColors(
    isDark = true,
    bg = Color(0xFF15100C),
    surface = Color(0xFF241B15),
    surfaceHigh = Color(0xFF33271E),
    outline = Color(0xFF42332A),
    text = Color(0xFFF8EDE3),
    textMuted = Color(0xFFB9A18F),
    accent = Color(0xFFFFB38A),
    onAccent = Color(0xFF2A1405),
    good = Color(0xFF7FD48F),
    danger = Color(0xFFFF7A6B),
)

private val OnyxPalette = AutoColors(
    isDark = true,
    bg = Color(0xFF000000),
    surface = Color(0xFF0D0D0D),
    surfaceHigh = Color(0xFF1A1A1A),
    outline = Color(0xFF2A2A2A),
    text = Color(0xFFF5F5F5),
    textMuted = Color(0xFF8C8C8C),
    accent = Color(0xFFFFFFFF),
    onAccent = Color(0xFF000000),
    good = Color(0xFF3DDC84),
    danger = Color(0xFFF0645C),
)

private val FernPalette = AutoColors(
    isDark = true,
    bg = Color(0xFF0E1210),
    surface = Color(0xFF1A201C),
    surfaceHigh = Color(0xFF252D28),
    outline = Color(0xFF333D36),
    text = Color(0xFFEDF3EE),
    textMuted = Color(0xFF93A398),
    accent = Color(0xFF4ADE80),
    onAccent = Color(0xFF03150A),
    good = Color(0xFF4ADE80),
    danger = Color(0xFFF0645C),
)

/** The full palette of [theme] with no accent override. */
fun themePalette(theme: AppTheme): AutoColors = when (theme) {
    AppTheme.LIGHT -> LightPalette
    AppTheme.DARK -> DarkPalette
    AppTheme.FROST -> FrostPalette
    AppTheme.SUNSET -> SunsetPalette
    AppTheme.POLAR -> PolarPalette
    AppTheme.FOREST_NIGHT -> ForestNightPalette
    AppTheme.DEEP_OCEAN -> DeepOceanPalette
    AppTheme.BLOSSOM -> BlossomPalette
    AppTheme.ESPRESSO -> EspressoPalette
    AppTheme.ONYX -> OnyxPalette
    AppTheme.FERN -> FernPalette
}

/** Builds the palette for [theme], replacing its accent when the user picked a specific [accent]. */
fun autoColors(theme: AppTheme, accent: Accent): AutoColors {
    val base = themePalette(theme)
    val override = accentFor(accent, base.isDark) ?: return base
    return base.copy(accent = override)
}

val LocalAutoColors = staticCompositionLocalOf { autoColors(AppTheme.DARK, Accent.THEME) }

/** Shortcut to the active palette: `Auto.colors.accent`. */
object Auto {
    val colors: AutoColors
        @Composable get() = LocalAutoColors.current
}

/** Applies the Antigravity palette to both the custom tokens and Material 3 widgets. */
@Composable
fun AntigravityTheme(theme: AppTheme, accent: Accent, content: @Composable () -> Unit) {
    val colors = autoColors(theme, accent)
    val scheme = if (colors.isDark) {
        darkColorScheme(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            background = colors.bg,
            onBackground = colors.text,
            surface = colors.surface,
            onSurface = colors.text,
            surfaceVariant = colors.surfaceHigh,
            onSurfaceVariant = colors.textMuted,
            outline = colors.outline,
            error = colors.danger,
        )
    } else {
        lightColorScheme(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            background = colors.bg,
            onBackground = colors.text,
            surface = colors.surface,
            onSurface = colors.text,
            surfaceVariant = colors.surfaceHigh,
            onSurfaceVariant = colors.textMuted,
            outline = colors.outline,
            error = colors.danger,
        )
    }
    CompositionLocalProvider(LocalAutoColors provides colors) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
