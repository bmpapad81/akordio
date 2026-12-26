package io.github.bmpapad81.akordio.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.bmpapad81.akordio.data.IconStyle
import io.github.bmpapad81.akordio.data.Settings
import io.github.bmpapad81.akordio.data.ThemeMode
import io.github.bmpapad81.akordio.music.Instrument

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
    /** Colour of the next chord; equal to [text] when the theme does not mark it. */
    val next: Color = text,
    /** Fill for the playing chord and the play button (a gradient in Aurora). */
    val accentBrush: Brush? = null,
    /** The playing chord glows (Neon). */
    val glow: Boolean = false,
    val dark: Boolean = true,
)

val DarkPalette = Palette(
    bg = Color(0xFF17191C), panel = Color(0xFF202327), panel2 = Color(0xFF26292E),
    line = Color(0xFF40454C), text = Color(0xFFE6E7E9), muted = Color(0xFF9AA0A8),
    dim = Color(0xFF8E949C), accent = Color(0xFF2DD4BF), onAccent = Color(0xFF042F2E),
    accentSoft = Color(0xFF134E4A), past = Color(0xFF1B1E21), string = Color(0xFF4D535A),
    nut = Color(0xFFC4C8CE),
)

val LightPalette = Palette(
    bg = Color(0xFFF3F1EC), panel = Color(0xFFFFFFFF), panel2 = Color(0xFFF8F7F4),
    line = Color(0xFFCFCBC1), text = Color(0xFF1F2328), muted = Color(0xFF5A5E65),
    dim = Color(0xFF686C73), accent = Color(0xFF0F766E), onAccent = Color(0xFFFFFFFF),
    accentSoft = Color(0xFFCCFBF1), past = Color(0xFFECEAE4), string = Color(0xFFC5C1B8),
    nut = Color(0xFF1F2328), dark = false,
)

private val OledPalette = DarkPalette.copy(
    bg = Color(0xFF000000), panel = Color(0xFF0E0F11), panel2 = Color(0xFF141518),
    line = Color(0xFF24272B), past = Color(0xFF08090A),
)

private val AuroraPalette = Palette(
    bg = Color(0xFF0B0D12), panel = Color(0xFF151922), panel2 = Color(0xFF1B2030),
    line = Color(0xFF232937), text = Color(0xFFECEFF5), muted = Color(0xFF8B93A7),
    dim = Color(0xFF8B93A7), accent = Color(0xFF67E8F9), onAccent = Color(0xFF0B0D12),
    accentSoft = Color(0xFF1E3A4A), past = Color(0xFF0F1218), string = Color(0xFF3A4256),
    nut = Color(0xFFC9CFDC), next = Color(0xFFC4B5FD),
    accentBrush = Brush.linearGradient(listOf(Color(0xFF22D3EE), Color(0xFFA78BFA))),
)

private val NeonPalette = Palette(
    bg = Color(0xFF050506), panel = Color(0xFF0E0E11), panel2 = Color(0xFF141418),
    line = Color(0xFF1F1F25), text = Color(0xFFF5F5F7), muted = Color(0xFF8A8A96),
    dim = Color(0xFF8A8A96), accent = Color(0xFFFF2E88), onAccent = Color(0xFFFFFFFF),
    accentSoft = Color(0xFF4A0F2C), past = Color(0xFF09090B), string = Color(0xFF34343E),
    nut = Color(0xFFD0D0D8), next = Color(0xFF22D3EE), glow = true,
)

/** Accent colours the Papyros themes can use: (dark-theme colour, text on it, light-theme colour). */
data class Accent(val name: String, val dark: Color, val onDark: Color, val light: Color)

val ACCENTS = listOf(
    Accent("Πράσινο", Color(0xFF2DD4BF), Color(0xFF042F2E), Color(0xFF0F766E)),
    Accent("Μπλε", Color(0xFF60A5FA), Color(0xFF04223F), Color(0xFF1D4ED8)),
    Accent("Μωβ", Color(0xFFA78BFA), Color(0xFF1E1040), Color(0xFF6D28D9)),
    Accent("Ροζ", Color(0xFFF472B6), Color(0xFF3A0A22), Color(0xFFBE185D)),
    Accent("Λαχανί", Color(0xFF4ADE80), Color(0xFF052E14), Color(0xFF15803D)),
    Accent("Κίτρινο", Color(0xFFFBBF24), Color(0xFF2B1A02), Color(0xFFB45309)),
)

private fun Palette.withAccent(index: Int): Palette {
    if (index <= 0) return this
    val a = ACCENTS.getOrNull(index) ?: return this
    return if (dark) copy(accent = a.dark, onAccent = a.onDark, accentSoft = a.dark.copy(alpha = 0.25f))
    else copy(accent = a.light, onAccent = Color.White, accentSoft = a.light.copy(alpha = 0.15f))
}

private fun fromScheme(c: ColorScheme, dark: Boolean) = Palette(
    bg = c.surface, panel = c.surfaceContainer, panel2 = c.surfaceContainerHigh, line = c.outlineVariant,
    text = c.onSurface, muted = c.onSurfaceVariant, dim = c.outline, accent = c.primary, onAccent = c.onPrimary,
    accentSoft = c.primaryContainer, past = c.surfaceContainerLow, string = c.outlineVariant, nut = c.onSurface,
    next = c.tertiary, dark = dark,
)

/** Green for "done / in tune", readable on this theme's panels (4.5:1 or more). */
val Palette.good: Color get() = if (dark) Color(0xFF4ADE80) else Color(0xFF15803D)

/** Red for deleting and stopping, readable on this theme's panels. */
val Palette.danger: Color get() = if (dark) Color(0xFFF87171) else Color(0xFFB42318)

/** Amber for "attention / new version", readable on this theme's panels. */
val Palette.warn: Color get() = if (dark) Color(0xFFFBBF24) else Color(0xFFB45309)

/**
 * The type scale of the app: every text uses one of these sizes, so the screens look like
 * one family. Bigger numbers (tuner, the chord playing now) are display sizes of their own.
 */
object TextSizes {
    val caption = 12.sp
    val small = 13.sp
    val body = 15.sp
    val title = 18.sp
    val headline = 22.sp
    val display = 28.sp
}

/** Corner rounding: small chips and boxes, buttons and fields, cards, big cards and sheets. */
object Corners {
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 20.dp
}

/** The least size of anything you tap, as Android asks (48 dp). */
val TouchSize = 48.dp

val LocalPalette = staticCompositionLocalOf { DarkPalette }

/** What the diagrams are drawn for. */
data class DiagramPrefs(val instrument: Instrument = Instrument.Guitar, val leftHanded: Boolean = false, val scale: Float = 1f)

val LocalDiagramPrefs = staticCompositionLocalOf { DiagramPrefs() }
val LocalIconStyle = staticCompositionLocalOf { IconStyle.Line }

/** True when this phone can use Material You colours (Android 12+). */
val materialYouAvailable: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

@Composable
fun AkordioTheme(settings: Settings = Settings(), content: @Composable () -> Unit) {
    val systemDark = isSystemInDarkTheme()
    val context = LocalContext.current
    val p = when (settings.theme) {
        ThemeMode.System -> (if (systemDark) DarkPalette else LightPalette).withAccent(settings.accent)
        ThemeMode.Dark -> DarkPalette.withAccent(settings.accent)
        ThemeMode.Light -> LightPalette.withAccent(settings.accent)
        ThemeMode.Oled -> OledPalette.withAccent(settings.accent)
        ThemeMode.Aurora -> AuroraPalette
        ThemeMode.Neon -> NeonPalette
        ThemeMode.MaterialYou -> if (materialYouAvailable) {
            fromScheme(if (systemDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context), systemDark)
        } else if (systemDark) DarkPalette else LightPalette
    }
    val scheme = if (p.dark) {
        darkColorScheme(
            primary = p.accent, onPrimary = p.onAccent, background = p.bg, onBackground = p.text,
            surface = p.panel, onSurface = p.text, surfaceVariant = p.panel2, onSurfaceVariant = p.muted,
            outline = p.line, surfaceContainerLow = p.panel, surfaceContainer = p.panel, surfaceContainerHigh = p.panel2,
        )
    } else {
        lightColorScheme(
            primary = p.accent, onPrimary = p.onAccent, background = p.bg, onBackground = p.text,
            surface = p.panel, onSurface = p.text, surfaceVariant = p.panel2, onSurfaceVariant = p.muted,
            outline = p.line, surfaceContainerLow = p.panel, surfaceContainer = p.panel, surfaceContainerHigh = p.panel2,
        )
    }
    CompositionLocalProvider(
        LocalPalette provides p,
        LocalDiagramPrefs provides DiagramPrefs(settings.instrument, settings.leftHanded, settings.diagramSize.scale),
        LocalIconStyle provides settings.iconStyle,
    ) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

/**
 * Ink of the chord playing now in the beat strip and the big diagrams: the text colour on light
 * themes, a soft grey on dark ones (pure white is too bright there). Theme colours stay as they are.
 */
val Palette.playInk: Color get() = if (dark) androidx.compose.ui.graphics.lerp(text, muted, 0.55f) else text

/** Fills with the accent (gradient in Aurora) and adds the Neon glow. */
fun Modifier.accentFill(p: Palette, shape: Shape): Modifier {
    val glow = if (p.glow) this.shadow(14.dp, shape, ambientColor = p.accent, spotColor = p.accent) else this
    val clipped = glow.clip(shape)
    return if (p.accentBrush != null) clipped.background(p.accentBrush) else clipped.background(p.accent)
}
