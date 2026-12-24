package io.github.bmpapad81.akordio.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Colours of the tuner. They stay the same in every theme: the tuner sits on its own dark panel. */
object Neon {
    val space = Color(0xFF070B12)
    val grid = Color(0x0F2DD4BF)
    val cyan = Color(0xFF2DD4BF)
    val ice = Color(0xFFE6FFFB)
    val green = Color(0xFF22C55E)
    val mint = Color(0xFF86EFAC)
    val amber = Color(0xFFFCD34D)
    val blue = Color(0xFF93C5FD)
    val violet = Color(0xFFA78BFA)
    val idle = Color(0xFF4B6A80)
    val label = Color(0xFF8FB3C9)
}

/** The looks of the tuner. All of them show the same things; only the picture differs. */
enum class TunerLook(val label: String, val note: String) {
    Laser("Λέιζερ", "Οι χορδές ως ακτίνες που δονούνται"),
    Planet("Πλανήτης", "Σωματίδια που μαζεύονται σε δακτύλιο"),
    Hologram("Ολόγραμμα", "Δακτύλιοι με κουκκίδα που κλειδώνει"),
}

/**
 * What the pictures need to know.
 * [cents] is smoothed, [phase] moves all the time (0..2π), [flash] goes 1 → 0 just after a string is tuned.
 */
class TunerFrame(
    val strings: Int,
    val active: Int,
    val done: Set<Int>,
    val heard: Boolean,
    val inTune: Boolean,
    val cents: Float,
    val phase: Float,
    val flash: Float,
    val pairs: Boolean,
)

/** A line drawn three times, wide and faint first, for a glow without blur. */
private fun DrawScope.glowLine(color: Color, a: Offset, b: Offset, width: Float, glow: Boolean = true) {
    if (glow) {
        drawLine(color.copy(alpha = 0.12f), a, b, width * 6, StrokeCap.Round)
        drawLine(color.copy(alpha = 0.25f), a, b, width * 3, StrokeCap.Round)
    }
    drawLine(color, a, b, width, StrokeCap.Round)
}

private fun DrawScope.glowPath(path: Path, core: Color, halo: Color, width: Float) {
    drawPath(path, halo.copy(alpha = 0.14f), style = Stroke(width * 6, cap = StrokeCap.Round))
    drawPath(path, halo.copy(alpha = 0.3f), style = Stroke(width * 2.6f, cap = StrokeCap.Round))
    drawPath(path, core, style = Stroke(width, cap = StrokeCap.Round))
}

/** Short rays around a point, for the moment a string is tuned. */
private fun DrawScope.burst(c: Offset, flash: Float, r: Float) {
    if (flash <= 0f) return
    val grow = 1f + (1f - flash) * 0.5f
    for (k in 0 until 10) {
        val a = k * 36f * PI.toFloat() / 180f
        val p1 = Offset(c.x + cos(a) * r * 1.3f * grow, c.y + sin(a) * r * 1.3f * grow)
        val p2 = Offset(c.x + cos(a) * r * 2.5f * grow, c.y + sin(a) * r * 2.5f * grow)
        glowLine(Neon.mint.copy(alpha = flash), p1, p2, 2.5f * density)
    }
}

/** Faint square grid, like a screen in a lab. */
fun DrawScope.neonGrid() {
    val step = 24 * density
    var x = 0f
    while (x < size.width) { drawLine(Neon.grid, Offset(x, 0f), Offset(x, size.height), 1f); x += step }
    var y = 0f
    while (y < size.height) { drawLine(Neon.grid, Offset(0f, y), Offset(size.width, y), 1f); y += step }
}

/** X position of string [i] of [n], matching a row of equal-width labels below. */
fun laneX(width: Float, n: Int, i: Int) = width * (i + 0.5f) / n

/** Strings as laser beams. The one being played shakes; the shaking calms down as it gets closer. */
@Composable
fun LaserView(f: TunerFrame, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        val h = size.height
        val d = density
        for (i in 0 until f.strings) {
            val x = laneX(size.width, f.strings, i)
            val offs = if (f.pairs) listOf(-5f * d, 5f * d) else listOf(0f)
            for (o in offs) {
                val xx = x + o
                when {
                    i == f.active && f.heard && !f.inTune -> {
                        val amp = min(13f, abs(f.cents) * 0.8f + 1.5f) * d
                        val path = Path()
                        var y = 0f
                        while (y <= h) {
                            val off = amp * sin(y / (11f * d) + f.phase * 3f) * sin(PI.toFloat() * y / h)
                            if (y == 0f) path.moveTo(xx + off, y) else path.lineTo(xx + off, y)
                            y += 4f * d
                        }
                        glowPath(path, Neon.ice, Neon.cyan, (if (f.pairs) 2.2f else 3f) * d)
                    }
                    i == f.active && f.inTune -> glowLine(Neon.ice, Offset(xx, 0f), Offset(xx, h), 3f * d).also {
                        drawLine(Neon.green.copy(alpha = 0.35f), Offset(xx, 0f), Offset(xx, h), 14f * d)
                    }
                    i in f.done -> glowLine(Neon.green, Offset(xx, 0f), Offset(xx, h), 2.2f * d)
                    i == f.active -> glowLine(Neon.cyan.copy(alpha = 0.8f), Offset(xx, 0f), Offset(xx, h), 2f * d)
                    else -> drawLine(Neon.idle.copy(alpha = 0.7f), Offset(xx, 0f), Offset(xx, h), 1.4f * d)
                }
            }
        }
        val x = laneX(size.width, f.strings, f.active)
        val c = Offset(x, h / 2)
        if (f.inTune) {
            burst(c, maxOf(f.flash, 0.35f), 22f * d)
            drawCircle(Color(0xFF052E16), 22f * d, c)
            drawCircle(Neon.green, 22f * d, c, style = Stroke(2.5f * d))
            check(c, 9f * d)
        } else if (f.heard) {
            // the target window in the middle of the beam
            drawRoundRect(
                Neon.cyan.copy(alpha = 0.55f), Offset(x - 38f * d, h / 2 - 30f * d), Size(76f * d, 60f * d),
                androidx.compose.ui.geometry.CornerRadius(12f * d),
                style = Stroke(1.5f * d, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f * d, 4f * d))),
            )
        }
    }
}

private fun DrawScope.check(c: Offset, s: Float) {
    val p = Path().apply {
        moveTo(c.x - s, c.y)
        lineTo(c.x - s * 0.3f, c.y + s * 0.7f)
        lineTo(c.x + s, c.y - s * 0.6f)
    }
    drawPath(p, Neon.ice, style = Stroke(s * 0.35f, cap = StrokeCap.Round))
}

/** The note as a planet. Off tune the particles scatter and stream away; in tune they settle into a ring. */
@Composable
fun PlanetView(f: TunerFrame, modifier: Modifier = Modifier) {
    val seeds = remember {
        val r = Random(7)
        List(170) { floatArrayOf(r.nextFloat() * 2f * PI.toFloat(), r.nextFloat() * 2f - 1f, r.nextFloat(), r.nextFloat()) }
    }
    val colors = listOf(Neon.cyan, Color(0xFF5EEAD4), Neon.violet, Neon.ice)
    Canvas(modifier.fillMaxSize()) {
        val d = density
        val c = Offset(size.width / 2, size.height / 2)
        val core = min(size.width, size.height) * 0.17f
        val ring = core * 2f
        // 0 = tidy ring, 1 = scattered
        val spread = if (!f.heard) 0.55f else if (f.inTune) 0f else (abs(f.cents) / 30f).coerceIn(0.12f, 1f)
        val glowCol = if (f.inTune) Neon.green else Neon.cyan
        drawCircle(glowCol.copy(alpha = 0.10f + 0.15f * f.flash), core * 1.8f, c)
        drawCircle(glowCol.copy(alpha = 0.08f), core * 2.6f, c)
        for ((i, s) in seeds.withIndex()) {
            val a = s[0] + f.phase * (0.25f + s[2] * 0.25f)
            val rr = ring * (1f + s[1] * (0.08f + spread * 0.55f))
            val tilt = 0.32f + spread * 0.5f
            val x = c.x + cos(a) * rr
            val y = c.y + sin(a) * rr * tilt - cos(a) * rr * 0.12f
            val col = if (f.inTune) Neon.mint else colors[i % colors.size]
            drawCircle(col.copy(alpha = 0.45f + s[3] * 0.55f), (0.9f + s[3] * 1.6f) * d, Offset(x, y))
        }
        // the stream shows the way: up = tighten, down = loosen
        if (f.heard && !f.inTune) {
            val up = f.cents < 0
            val col = if (up) Neon.amber else Neon.blue
            for (k in 0 until 26) {
                val t = ((k / 26f) + f.phase / (2f * PI.toFloat())) % 1f
                val yy = if (up) c.y - core - t * core * 2.2f else c.y + core + t * core * 2.2f
                val xx = c.x + sin(t * 9f + k) * 6f * d
                drawCircle(col.copy(alpha = 1f - t), 1.8f * d, Offset(xx, yy))
            }
        }
        drawCircle(Color(0xFF0B2A30), core, c)
        drawCircle(glowCol.copy(alpha = 0.3f), core + 4f * d, c, style = Stroke(6f * d))
        drawCircle(glowCol, core, c, style = Stroke(2.5f * d))
        if (f.inTune) burst(c, f.flash, core * 0.9f)
        // dashed orbit
        rotate(-14f, c) {
            drawOval(
                glowCol.copy(alpha = 0.45f), Offset(c.x - ring * 1.12f, c.y - ring * 0.25f), Size(ring * 2.24f, ring * 0.5f),
                style = Stroke(1.2f * d, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f * d, 6f * d), f.phase * 20f)),
            )
        }
    }
}

/** A ring display: the dot runs along the track towards the green target at the top and locks there. */
@Composable
fun HologramView(f: TunerFrame, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        val d = density
        val c = Offset(size.width / 2, size.height / 2)
        val R = min(size.width, size.height) / 2 - 8f * d
        val main = if (f.inTune) Neon.green else Neon.cyan
        // tick marks
        for (i in 0 until 120) {
            val a = (i * 3f - 90f) * PI.toFloat() / 180f
            val long = i % 5 == 0
            val r1 = R * 0.9f
            val r2 = if (long) R else R * 0.95f
            drawLine(
                main.copy(alpha = if (long) 0.6f else 0.25f),
                Offset(c.x + cos(a) * r1, c.y + sin(a) * r1), Offset(c.x + cos(a) * r2, c.y + sin(a) * r2),
                (if (long) 1.5f else 1f) * d,
            )
        }
        val track = R * 0.8f
        val box = Size(track * 2, track * 2)
        val tl = Offset(c.x - track, c.y - track)
        drawCircle(main.copy(alpha = 0.2f), track, c, style = Stroke(1f * d))
        // green target at the top
        drawArc(Neon.green.copy(alpha = 0.3f), -96f, 12f, false, tl, box, style = Stroke(16f * d, cap = StrokeCap.Round))
        drawArc(Neon.green, -96f, 12f, false, tl, box, style = Stroke(7f * d, cap = StrokeCap.Round))
        // the dot: −50 cents is far left, +50 far right, 0 on the target
        val ang = -90f + (if (f.heard) f.cents else 0f) / 50f * 120f
        if (f.heard && !f.inTune) {
            val from = minOf(ang, -90f)
            val sweep = abs(ang + 90f)
            drawArc(Neon.cyan.copy(alpha = 0.3f), from, sweep, false, tl, box, style = Stroke(10f * d, cap = StrokeCap.Round))
            drawArc(Neon.cyan, from, sweep, false, tl, box, style = Stroke(4f * d, cap = StrokeCap.Round))
        }
        val ar = ang * PI.toFloat() / 180f
        val dot = Offset(c.x + cos(ar) * track, c.y + sin(ar) * track)
        if (f.heard) {
            drawCircle(Neon.ice.copy(alpha = 0.25f), 16f * d, dot)
            drawCircle(Neon.ice, 8f * d, dot)
        }
        // inner dashed ring turns while listening
        rotate(f.phase * 57.3f * (if (f.heard) 1f else 0.3f), c) {
            drawCircle(
                Neon.violet.copy(alpha = 0.55f), R * 0.7f, c,
                style = Stroke(2f * d, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f * d, 10f * d))),
            )
        }
        drawCircle(main.copy(alpha = 0.05f), R * 0.58f, c)
        drawCircle(main.copy(alpha = 0.3f), R * 0.58f, c, style = Stroke(1f * d))
        if (f.inTune) {
            drawCircle(Neon.green.copy(alpha = 0.25f * maxOf(f.flash, 0.4f)), track, c, style = Stroke(14f * d))
            burst(Offset(c.x, c.y - track), f.flash, 12f * d)
        }
    }
}
