package io.github.bmpapad81.akordio.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** The Papyros palette (teal on charcoal / paper). */
@Immutable
data class Palette(
    val bg: Color,
    val panel: Color,
    val panel2: Color,
    val line: Color,
    val text: Color,
    val muted: Color,
    val dim: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val past: Color,
    val string: Color,
    val nut: Color,
)

val DarkPalette = Palette(
    bg = Color(0xFF17191C), panel = Color(0xFF202327), panel2 = Color(0xFF26292E),
    line = Color(0xFF33373D), text = Color(0xFFE6E7E9), muted = Color(0xFF9AA0A8),
    dim = Color(0xFF6F747B), accent = Color(0xFF2DD4BF), onAccent = Color(0xFF042F2E),
    accentSoft = Color(0xFF134E4A), past = Color(0xFF1B1E21), string = Color(0xFF4D535A),
    nut = Color(0xFFC4C8CE),
)

val LightPalette = Palette(
    bg = Color(0xFFF3F1EC), panel = Color(0xFFFFFFFF), panel2 = Color(0xFFF8F7F4),
    line = Color(0xFFE3E0D8), text = Color(0xFF1F2328), muted = Color(0xFF6B6F76),
    dim = Color(0xFFA3A6AB), accent = Color(0xFF0F766E), onAccent = Color(0xFFFFFFFF),
    accentSoft = Color(0xFFCCFBF1), past = Color(0xFFECEAE4), string = Color(0xFFC5C1B8),
    nut = Color(0xFF1F2328),
)

val LocalPalette = staticCompositionLocalOf { DarkPalette }

@Composable
fun AkordioTheme(mode: io.github.bmpapad81.akordio.data.ThemeMode = io.github.bmpapad81.akordio.data.ThemeMode.System, content: @Composable () -> Unit) {
    val dark = when (mode) {
        io.github.bmpapad81.akordio.data.ThemeMode.Dark -> true
        io.github.bmpapad81.akordio.data.ThemeMode.Light -> false
        else -> isSystemInDarkTheme()
    }
    val p = if (dark) DarkPalette else LightPalette
    val scheme = if (dark) {
        darkColorScheme(
            primary = p.accent, onPrimary = p.onAccent, background = p.bg, onBackground = p.text,
            surface = p.panel, onSurface = p.text, surfaceVariant = p.panel2, onSurfaceVariant = p.muted,
            outline = p.line,
        )
    } else {
        lightColorScheme(
            primary = p.accent, onPrimary = p.onAccent, background = p.bg, onBackground = p.text,
            surface = p.panel, onSurface = p.text, surfaceVariant = p.panel2, onSurfaceVariant = p.muted,
            outline = p.line,
        )
    }
    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
