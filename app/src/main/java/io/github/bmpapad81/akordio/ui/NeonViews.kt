package io.github.bmpapad81.akordio.ui

import io.github.bmpapad81.akordio.music.pretty
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import io.github.bmpapad81.akordio.music.ChordShape
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Choices shared by the tuner, the chords and the metronome, and shown in Settings too. */
object ToolPrefs {
    private var prefs: SharedPreferences? = null
    var look by mutableStateOf(TunerLook.Laser); private set
    var voice by mutableStateOf(false); private set
    var noise by mutableStateOf(true); private set
    var haptic by mutableStateOf(true); private set

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("ui", Context.MODE_PRIVATE)
        prefs = p
        look = TunerLook.entries.getOrElse(p.getInt("tunerLook", 0)) { TunerLook.Laser }
        voice = p.getBoolean("tunerVoice", false)
        noise = p.getBoolean("tunerNoise", true)
        haptic = p.getBoolean("tunerHaptic", true)
    }

    fun changeLook(v: TunerLook) { look = v; prefs?.edit()?.putInt("tunerLook", v.ordinal)?.apply() }
    fun changeVoice(v: Boolean) { voice = v; prefs?.edit()?.putBoolean("tunerVoice", v)?.apply() }
    fun changeNoise(v: Boolean) { noise = v; prefs?.edit()?.putBoolean("tunerNoise", v)?.apply() }
    fun changeHaptic(v: Boolean) { haptic = v; prefs?.edit()?.putBoolean("tunerHaptic", v)?.apply() }
}

/** The dark "space" colours used by the tools and Settings, whatever the theme. */
fun neonPalette(): Palette = DarkPalette.copy(
    bg = Neon.space, panel = Color(0xFF0B1219), panel2 = Color(0xFF111C26),
    line = Color(0x332DD4BF), text = Color(0xFFE6F6FF), muted = Neon.label, dim = Color(0xFF56708A),
    accent = Neon.cyan, onAccent = Color(0xFF042F2E), accentSoft = Color(0x262DD4BF),
    past = Color(0xFF0B1219), string = Neon.idle, nut = Neon.ice, next = Color(0xFFE6F6FF),
)

private fun DrawScope.glow(color: Color, a: Offset, b: Offset, w: Float) {
    drawLine(color.copy(alpha = 0.12f), a, b, w * 6, StrokeCap.Round)
    drawLine(color.copy(alpha = 0.28f), a, b, w * 3, StrokeCap.Round)
    drawLine(color, a, b, w, StrokeCap.Round)
}

private fun DrawScope.label(tm: TextMeasurer, text: String, c: Offset, size: Float, color: Color, bold: Boolean = true, mono: Boolean = false) {
    val layout = tm.measure(
        text,
        TextStyle(
            color = color, fontSize = size.sp, fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.Normal,
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
        ),
    )
    drawText(layout, topLeft = Offset(c.x - layout.size.width / 2f, c.y - layout.size.height / 2f))
}

/* ---------------------------------- chords ---------------------------------- */

/** A chord diagram made of light: the strings that sound are beams, the fingers glow. */
@Composable
fun NeonChordDiagram(shape: ChordShape, modifier: Modifier = Modifier) {
    val tm = rememberTextMeasurer()
    Canvas(modifier.fillMaxSize()) {
        val d = density
        val n = shape.frets.size
        val base = shape.baseFret
        val rows = maxOf(4, (shape.frets.filter { it > 0 }.maxOrNull() ?: 0) - base + 1)
        val top = 34f * d
        val dx = min(size.width * 0.7f / (n - 1).coerceAtLeast(1), 44f * d)
        val dy = min((size.height - top - 10f * d) / rows, 54f * d)
        val w = dx * (n - 1)
        val x0 = (size.width - w) / 2
        val y0 = top
        val h = dy * rows
        for (k in 1..rows) drawLine(Neon.cyan.copy(alpha = 0.25f), Offset(x0, y0 + k * dy), Offset(x0 + w, y0 + k * dy), 1f * d)
        for (s in 0 until n) {
            val x = x0 + s * dx
            if (shape.frets[s] < 0) drawLine(Neon.idle, Offset(x, y0), Offset(x, y0 + h), 1.2f * d)
            else glow(Neon.cyan, Offset(x, y0), Offset(x, y0 + h), 2f * d)
        }
        if (base == 1) glow(Neon.ice, Offset(x0 - 4 * d, y0), Offset(x0 + w + 4 * d, y0), 4f * d)
        else label(tm, "${base}η", Offset(x0 - 22 * d, y0 + dy / 2), 12f, Neon.label, mono = true)
        for (s in 0 until n) {
            val x = x0 + s * dx
            when (val f = shape.frets[s]) {
                -1 -> label(tm, "×", Offset(x, y0 - 16 * d), 15f, Color(0xFFF87171))
                0 -> drawCircle(Color(0xFF5EEAD4), 6f * d, Offset(x, y0 - 16 * d), style = Stroke(2f * d))
                else -> {
                    val c = Offset(x, y0 + (f - base + 0.5f) * dy)
                    val r = min(12f * d, dx * 0.4f)
                    drawCircle(Neon.cyan.copy(alpha = 0.3f), r * 1.6f, c)
                    drawCircle(Neon.ice, r, c)
                    val fg = shape.fingers.getOrElse(s) { 0 }
                    if (fg > 0) label(tm, "$fg", c, 12f, Color(0xFF042F2E))
                }
            }
        }
    }
}

/** The chord as a planet; the chords heard before turn around it like moons. [sure] 0..1 tidies the ring. */
@Composable
fun ChordPlanet(chord: String, before: List<String>, sure: Float, live: Boolean, phase: Float, modifier: Modifier = Modifier) {
    val tm = rememberTextMeasurer()
    val seeds = remember {
        val r = Random(11)
        List(150) { floatArrayOf(r.nextFloat() * 2f * PI.toFloat(), r.nextFloat() * 2f - 1f, r.nextFloat()) }
    }
    val colors = listOf(Neon.cyan, Color(0xFF5EEAD4), Neon.violet, Neon.ice)
    Canvas(modifier.fillMaxSize()) {
        val d = density
        val c = Offset(size.width / 2, size.height / 2)
        val core = min(size.width, size.height) * 0.2f
        val ring = core * 1.8f
        val spread = 1f - sure.coerceIn(0f, 1f)
        drawCircle(Neon.cyan.copy(alpha = 0.12f), core * 1.7f, c)
        for ((i, s) in seeds.withIndex()) {
            val a = s[0] + phase * 0.3f
            val rr = ring * (1f + s[1] * (0.06f + spread * 0.5f))
            val p = Offset(c.x + cos(a) * rr, c.y + sin(a) * rr * 0.36f - cos(a) * rr * 0.1f)
            drawCircle(colors[i % colors.size].copy(alpha = 0.4f + s[2] * 0.6f), (0.8f + s[2] * 1.6f) * d, p)
        }
        drawCircle(Color(0xFF0B2A30), core, c)
        drawCircle(Neon.cyan.copy(alpha = if (live) 0.35f else 0.15f), core + 4 * d, c, style = Stroke(7f * d))
        drawCircle(if (live) Neon.cyan else Neon.idle, core, c, style = Stroke(2.5f * d))
        label(tm, chord.pretty(), c, if (chord.length > 3) 34f else 46f, Neon.ice)
        before.takeLast(4).reversed().forEachIndexed { k, name ->
            val a = (200f + k * 55f) * PI.toFloat() / 180f + phase * 0.05f
            val m = Offset(c.x + cos(a) * ring * 1.25f, c.y + sin(a) * ring * 0.9f)
            drawCircle(Color(0xFF0B1A22), 17f * d, m)
            drawCircle(Neon.violet.copy(alpha = 0.7f - k * 0.12f), 17f * d, m, style = Stroke(1.5f * d))
            label(tm, name.pretty(), m, 12f, Color(0xFFC4B5FD))
        }
    }
}

private val FIFTHS = listOf("C", "G", "D", "A", "E", "B", "F♯", "D♭", "A♭", "E♭", "B♭", "F")

/** The circle of fifths as a hologram: the notes of the chord light up and join into a shape. */
@Composable
fun ChordHologram(chord: String, pcs: IntArray?, sure: Float, phase: Float, modifier: Modifier = Modifier) {
    val tm = rememberTextMeasurer()
    Canvas(modifier.fillMaxSize()) {
        val d = density
        val c = Offset(size.width / 2, size.height / 2)
        val R = min(size.width, size.height) / 2 - 6f * d
        for (i in 0 until 120) {
            val a = (i * 3f - 90f) * PI.toFloat() / 180f
            val long = i % 10 == 0
            val r1 = R * 0.9f
            val r2 = if (long) R else R * 0.95f
            drawLine(
                Neon.cyan.copy(alpha = if (long) 0.55f else 0.2f),
                Offset(c.x + cos(a) * r1, c.y + sin(a) * r1), Offset(c.x + cos(a) * r2, c.y + sin(a) * r2), 1f * d,
            )
        }
        // how sure the AI is, as a ring that fills up
        val box = Size(R * 2, R * 2)
        drawArc(Neon.cyan.copy(alpha = 0.25f), -90f, 360f * sure, false, Offset(c.x - R, c.y - R), box, style = Stroke(9f * d))
        drawArc(Neon.cyan, -90f, 360f * sure, false, Offset(c.x - R, c.y - R), box, style = Stroke(3f * d, cap = StrokeCap.Round))
        val rn = R * 0.72f
        val lit = pcs?.toSet() ?: emptySet()
        val pts = ArrayList<Offset>()
        for (k in 0 until 12) {
            val a = (k * 30f - 90f) * PI.toFloat() / 180f
            val p = Offset(c.x + cos(a) * rn, c.y + sin(a) * rn)
            if ((k * 7) % 12 in lit) pts.add(p)
        }
        if (pts.size >= 2) {
            val path = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) }; close() }
            drawPath(path, Neon.cyan.copy(alpha = 0.12f))
            drawPath(path, Neon.cyan.copy(alpha = 0.3f), style = Stroke(7f * d))
            drawPath(path, Neon.cyan, style = Stroke(2f * d))
        }
        for (k in 0 until 12) {
            val a = (k * 30f - 90f) * PI.toFloat() / 180f
            val p = Offset(c.x + cos(a) * rn, c.y + sin(a) * rn)
            val on = (k * 7) % 12 in lit
            drawCircle(if (on) Color(0xFF0B2A30) else Neon.space, if (on) 15f * d else 12f * d, p)
            drawCircle(Neon.cyan.copy(alpha = if (on) 1f else 0.25f), if (on) 15f * d else 12f * d, p, style = Stroke((if (on) 2f else 1f) * d))
            label(tm, FIFTHS[k], p, if (on) 12f else 10f, if (on) Neon.ice else Color(0xFF56708A))
        }
        rotate(phase * 20f, c) {
            drawCircle(
                Neon.violet.copy(alpha = 0.45f), R * 0.45f, c,
                style = Stroke(1.5f * d, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f * d, 8f * d))),
            )
        }
        label(tm, chord.pretty(), c, if (chord.length > 3) 26f else 34f, Neon.ice)
    }
}

/* -------------------------------- metronome -------------------------------- */

/** [pattern] has one entry per click: 2 = first beat, 1 = start of a group. [beat] is the click now, −1 when stopped. */
class MetroFrame(val pattern: IntArray, val beat: Int, val running: Boolean, val pulse: Float, val progress: Float)

private fun beatColor(level: Int) = if (level == 2) Neon.amber else Neon.cyan

/** One beam per click; the one sounding now lights up. */
@Composable
fun MetroLaser(f: MetroFrame, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        val d = density
        val n = f.pattern.size
        val h = size.height
        for (i in 0 until n) {
            val x = size.width * (i + 0.5f) / n
            val lvl = f.pattern[i]
            val hh = h * (if (lvl == 2) 0.95f else if (lvl == 1) 0.75f else 0.55f)
            val on = f.running && i == f.beat
            val past = f.running && i < f.beat
            val col = beatColor(lvl)
            val top = Offset(x, h - hh)
            if (on) {
                drawRect(col.copy(alpha = 0.15f + 0.2f * f.pulse), Offset(x - 16 * d, h - hh), Size(32 * d, hh))
                glow(Neon.ice, Offset(x, h), top, 4f * d)
                drawCircle(Neon.ice, (7f + 4f * f.pulse) * d, top)
            } else {
                drawLine(col.copy(alpha = if (past) 0.75f else 0.3f), Offset(x, h), top, 2f * d)
                drawCircle(col.copy(alpha = if (past) 0.9f else 0.4f), 4f * d, top)
            }
        }
    }
}

/** The clicks are moons around the planet with the tempo; each one bursts when it sounds. */
@Composable
fun MetroPlanet(f: MetroFrame, bpm: Int, modifier: Modifier = Modifier) {
    val tm = rememberTextMeasurer()
    Canvas(modifier.fillMaxSize()) {
        val d = density
        val c = Offset(size.width / 2, size.height / 2)
        val R = min(size.width, size.height) / 2 - 22f * d
        val n = f.pattern.size
        drawCircle(
            Neon.cyan.copy(alpha = 0.3f), R, c,
            style = Stroke(1.2f * d, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f * d, 6f * d))),
        )
        val core = R * 0.62f
        drawCircle(Neon.cyan.copy(alpha = 0.1f + 0.15f * f.pulse), core * (1.2f + 0.08f * f.pulse), c)
        drawCircle(Color(0xFF0B2A30), core, c)
        drawCircle(Neon.cyan.copy(alpha = 0.25f), core + 10 * d, c, style = Stroke(6f * d))
        drawCircle(Neon.cyan, core, c, style = Stroke(2.5f * d))
        label(tm, "$bpm", Offset(c.x, c.y - 6 * d), 44f, Neon.ice)
        label(tm, "BPM", Offset(c.x, c.y + 26 * d), 11f, Neon.label, bold = false, mono = true)
        for (i in 0 until n) {
            val a = (i * 360f / n - 90f) * PI.toFloat() / 180f
            val p = Offset(c.x + cos(a) * R, c.y + sin(a) * R)
            val lvl = f.pattern[i]
            val r = (if (lvl == 2) 10f else if (lvl == 1) 8f else 6f) * d
            val on = f.running && i == f.beat
            val col = beatColor(lvl)
            if (on) {
                drawCircle(col.copy(alpha = 0.25f * f.pulse + 0.1f), r * 3f, p)
                for (k in 0 until 10) {
                    val b = k * 36f * PI.toFloat() / 180f
                    val dist = r * (1.6f + 1.8f * (1f - f.pulse))
                    drawCircle(Neon.ice.copy(alpha = f.pulse), 1.6f * d, Offset(p.x + cos(b) * dist, p.y + sin(b) * dist))
                }
                drawCircle(Neon.ice, r + 4 * d, p)
            } else drawCircle(col.copy(alpha = 0.55f), r, p)
        }
    }
}

/** A clock: each part of the ring is a click; the hand goes round once a bar. */
@Composable
fun MetroHologram(f: MetroFrame, bpm: Int, modifier: Modifier = Modifier) {
    val tm = rememberTextMeasurer()
    Canvas(modifier.fillMaxSize()) {
        val d = density
        val c = Offset(size.width / 2, size.height / 2)
        val R = min(size.width, size.height) / 2 - 6f * d
        for (i in 0 until 120) {
            val a = (i * 3f - 90f) * PI.toFloat() / 180f
            val long = i % 5 == 0
            val r1 = R * 0.9f
            val r2 = if (long) R else R * 0.95f
            drawLine(
                Neon.cyan.copy(alpha = if (long) 0.5f else 0.2f),
                Offset(c.x + cos(a) * r1, c.y + sin(a) * r1), Offset(c.x + cos(a) * r2, c.y + sin(a) * r2), 1f * d,
            )
        }
        val n = f.pattern.size
        val tr = R * 0.78f
        val tl = Offset(c.x - tr, c.y - tr)
        val box = Size(tr * 2, tr * 2)
        val seg = 360f / n
        for (i in 0 until n) {
            val on = f.running && i == f.beat
            val past = f.running && i < f.beat
            val col = if (on) Neon.ice else beatColor(f.pattern[i])
            val alpha = if (on) 1f else if (past) 0.7f else 0.22f
            if (on) drawArc(col.copy(alpha = 0.3f), -90f + i * seg + 3f, seg - 6f, false, tl, box, style = Stroke(20f * d, cap = StrokeCap.Round))
            drawArc(col.copy(alpha = alpha), -90f + i * seg + 3f, seg - 6f, false, tl, box, style = Stroke((if (on) 9f else 6f) * d, cap = StrokeCap.Round))
        }
        if (f.running) {
            val a = (-90f + f.progress * 360f) * PI.toFloat() / 180f
            glow(Neon.ice, c, Offset(c.x + cos(a) * tr * 0.88f, c.y + sin(a) * tr * 0.88f), 2.5f * d)
        }
        drawCircle(Neon.cyan.copy(alpha = 0.05f), R * 0.5f, c)
        drawCircle(
            Neon.violet.copy(alpha = 0.5f), R * 0.5f, c,
            style = Stroke(1.5f * d, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f * d, 8f * d))),
        )
        label(tm, "$bpm", Offset(c.x, c.y - 6 * d), 42f, Neon.ice)
        label(tm, "BPM", Offset(c.x, c.y + 24 * d), 11f, Neon.label, bold = false, mono = true)
    }
}

/** A small ring with a check, for the top of Settings. */
@Composable
fun StatusRing(ok: Boolean, phase: Float, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val d = density
        val c = Offset(size.width / 2, size.height / 2)
        val R = min(size.width, size.height) / 2 - 2 * d
        for (i in 0 until 60) {
            val a = (i * 6f) * PI.toFloat() / 180f
            val long = i % 5 == 0
            drawLine(
                Neon.cyan.copy(alpha = if (long) 0.6f else 0.25f),
                Offset(c.x + cos(a) * R * 0.9f, c.y + sin(a) * R * 0.9f),
                Offset(c.x + cos(a) * R * (if (long) 1f else 0.95f), c.y + sin(a) * R * (if (long) 1f else 0.95f)), 1f * d,
            )
        }
        val main = if (ok) Neon.green else Neon.amber
        drawCircle(main.copy(alpha = 0.3f), R * 0.74f, c, style = Stroke(10f * d))
        drawCircle(main, R * 0.74f, c, style = Stroke(4f * d))
        rotate(phase * 30f, c) {
            drawCircle(
                Neon.violet.copy(alpha = 0.5f), R * 0.56f, c,
                style = Stroke(1.2f * d, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f * d, 5f * d))),
            )
        }
        val s = R * 0.2f
        val p = Path().apply {
            if (ok) { moveTo(c.x - s, c.y); lineTo(c.x - s * 0.3f, c.y + s * 0.7f); lineTo(c.x + s, c.y - s * 0.6f) }
            else { moveTo(c.x, c.y - s); lineTo(c.x, c.y + s * 0.3f) }
        }
        drawPath(p, Neon.ice, style = Stroke(s * 0.35f, cap = StrokeCap.Round))
        if (!ok) drawCircle(Neon.ice, s * 0.18f, Offset(c.x, c.y + s * 0.8f))
    }
}

/** Background for the tools and Settings: deep dark with a faint grid. */
fun DrawScope.spaceBackground() {
    drawRect(Neon.space)
    drawCircle(Color(0x1A2DD4BF), size.minDimension * 0.7f, Offset(size.width * 0.5f, size.height * 0.3f))
    neonGrid()
}
