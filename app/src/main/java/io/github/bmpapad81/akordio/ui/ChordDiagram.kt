package io.github.bmpapad81.akordio.ui

import io.github.bmpapad81.akordio.music.pretty
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.bmpapad81.akordio.music.Instrument
import io.github.bmpapad81.akordio.music.Music

/**
 * Guitar chord diagram in the classic layout: strings top to bottom, the first fret number
 * on the left, ○/× above the strings, dark dots with the finger number, and a barre drawn
 * as one bar across the strings with "1" at its ends. The chord name sits under it.
 */
@Composable
fun ChordDiagram(
    chord: String,
    ink: Color,
    inkText: Color,
    nameColor: Color,
    width: Dp = 84.dp,
) {
    val p = LocalPalette.current
    val prefs = LocalDiagramPrefs.current
    val measurer = rememberTextMeasurer()
    val shape = Music.shape(chord, prefs.instrument, prefs.leftHanded)
    val height = width * 1.05f
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(width, height)) {
            if (prefs.instrument == Instrument.Piano) {
                drawPiano(Music.pitchClasses(chord), ink, p.string, p.panel2, p.text)
                return@Canvas
            }
            if (shape == null) return@Canvas
            drawDiagram(shape.frets, shape.fingers, shape.baseFret, shape.barreFret(), measurer, ink, inkText, p.string, p.muted)
        }
        Text(
            chord.pretty(),
            color = nameColor,
            fontSize = (width.value / 5.2f).sp,
            fontWeight = FontWeight.Medium
        )
    }
}

private fun DrawScope.drawDiagram(
    frets: IntArray,
    fingers: IntArray,
    base: Int,
    barre: Int?,
    measurer: TextMeasurer,
    ink: Color,
    inkText: Color,
    line: Color,
    muted: Color,
) {
    val w = size.width
    val h = size.height
    val n0 = frets.size
    val full = w * 0.78f
    val span = full * minOf(1f, (n0 - 1) / 5f * 1.35f)
    val left = w * 0.18f + (full - span) / 2f
    val right = left + span
    val top = h * 0.17f
    val bottom = h * 0.98f
    val n = frets.size
    val sx = (right - left) / (n - 1).coerceAtLeast(1)
    val rows = 4
    val sy = (bottom - top) / rows
    val r = minOf(sx, sy, (right - left) / 5f * 1.25f) * 0.42f
    val thin = 1.2.dp.toPx()

    // frets and the nut
    for (i in 0..rows) {
        val y = top + i * sy
        drawLine(line, Offset(left, y), Offset(right, y), if (i == 0 && base == 1) 3.dp.toPx() else thin)
    }
    // strings
    for (s in 0 until n) {
        val x = left + s * sx
        drawLine(line, Offset(x, top), Offset(x, bottom), thin)
    }
    // first fret number on the left
    val fretStyle = TextStyle(color = muted, fontSize = (sy / 2.4f).toSp())
    val label = measurer.measure("$base", fretStyle)
    drawText(label, topLeft = Offset(left - label.size.width - 4.dp.toPx(), top + sy / 2 - label.size.height / 2))

    // open and muted strings above the nut
    val markR = r * 0.75f
    for (s in 0 until n) {
        val x = left + s * sx
        val y = top - markR - 3.dp.toPx()
        if (frets[s] == 0) {
            drawCircle(ink, markR, Offset(x, y), style = Stroke(1.4.dp.toPx()))
        } else if (frets[s] < 0) {
            val d = markR * 0.8f
            drawLine(ink, Offset(x - d, y - d), Offset(x + d, y + d), 1.4.dp.toPx())
            drawLine(ink, Offset(x - d, y + d), Offset(x + d, y - d), 1.4.dp.toPx())
        }
    }

    val numStyle = TextStyle(color = inkText, fontSize = (r * 1.25f).toSp(), fontWeight = FontWeight.Bold)
    fun number(text: String, c: Offset) {
        val m = measurer.measure(text, numStyle)
        drawText(m, topLeft = Offset(c.x - m.size.width / 2f, c.y - m.size.height / 2f))
    }

    // barre: one bar across the strings pressed by finger 1 at the barre fret
    val barreStrings = if (barre != null) frets.indices.filter { frets[it] == barre && fingers[it] == 1 } else emptyList()
    if (barre != null && barreStrings.size >= 2) {
        val first = barreStrings.min()
        val last = barreStrings.max()
        val y = top + (barre - base + 0.5f) * sy
        val x0 = left + first * sx
        val x1 = left + last * sx
        drawRoundRect(ink, Offset(x0 - r, y - r), Size(x1 - x0 + 2 * r, 2 * r), CornerRadius(r, r))
        number("1", Offset(x0, y))
        number("1", Offset(x1, y))
    }

    // finger dots
    for (s in 0 until n) {
        val f = frets[s]
        if (f <= 0) continue
        if (barre != null && s in barreStrings) continue
        val row = f - base
        if (row !in 0 until rows) continue
        val c = Offset(left + s * sx, top + (row + 0.5f) * sy)
        drawCircle(ink, r, c)
        if (fingers[s] > 0) number("${fingers[s]}", c)
    }
}


/** Two octaves of keys from C, with the chord's notes coloured; the root a little darker. */
fun DrawScope.drawPiano(pcs: IntArray?, ink: Color, line: Color, white: Color, black: Color) {
    val w = size.width
    val h = size.height
    val whites = intArrayOf(0, 2, 4, 5, 7, 9, 11)
    val n = 14
    val kw = w / n
    val top = h * 0.2f
    val kh = h * 0.6f
    val notes = pcs?.toSet() ?: emptySet()
    // pick the octave so the chord is played upward from its root
    fun on(pc: Int, octave: Int): Boolean {
        if (pcs == null || pc !in notes) return false
        val root = pcs[0]
        val abs = octave * 12 + pc
        return abs >= root && abs < root + 12
    }
    for (i in 0 until n) {
        val pc = whites[i % 7]
        val lit = on(pc, i / 7)
        drawRoundRect(if (lit) ink else white, Offset(i * kw + 0.5f, top), Size(kw - 1f, kh), CornerRadius(2f, 2f))
        drawRoundRect(line, Offset(i * kw + 0.5f, top), Size(kw - 1f, kh), CornerRadius(2f, 2f), style = Stroke(1f))
    }
    val blacks = listOf(0 to 1, 1 to 3, 3 to 6, 4 to 8, 5 to 10)
    for (oct in 0 until 2) for ((after, pc) in blacks) {
        val x = (oct * 7 + after + 1) * kw - kw * 0.3f
        val lit = on(pc, oct)
        drawRoundRect(if (lit) ink else black, Offset(x, top), Size(kw * 0.6f, kh * 0.6f), CornerRadius(2f, 2f))
    }
}
