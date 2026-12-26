package io.github.bmpapad81.akordio.ui

import io.github.bmpapad81.akordio.music.pretty
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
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
import io.github.bmpapad81.akordio.music.ChordShape
import io.github.bmpapad81.akordio.music.Instrument
import io.github.bmpapad81.akordio.music.Music

/**
 * The big diagram of the song screen, drawn like Chordify's: thick strings, light frets, the fret
 * number on the left, ○/× above, numbered finger dots. The chord playing now is dark (soft grey on
 * dark themes) with dots in the accent colour; the others are grey. Under it, the name with ‹ › to
 * step through other places on the neck.
 */
@Composable
fun BigChordDiagram(
    chord: String,
    shape: ChordShape?,
    playing: Boolean,
    width: Dp,
    canBrowse: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
) {
    val p = LocalPalette.current
    val prefs = LocalDiagramPrefs.current
    val measurer = rememberTextMeasurer()
    val ink = if (playing) p.playInk else p.dim
    val dot = if (playing) p.accent else p.dim
    val dotText = if (playing) p.onAccent else p.bg
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(width, width * 1.12f)) {
            if (prefs.instrument == Instrument.Piano) {
                drawPiano(Music.pitchClasses(chord), if (playing) p.accent else p.dim, p.string, p.panel2, p.text)
                return@Canvas
            }
            if (shape == null) return@Canvas
            drawBig(shape, measurer, ink, p.line, dot, dotText)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Arrow("‹", ink, canBrowse, onPrev)
            Text(
                chord.pretty(),
                color = ink,
                fontSize = (width.value / 4.4f).sp,
                fontWeight = if (playing) FontWeight.SemiBold else FontWeight.Normal,
                modifier = Modifier.width(width * 0.5f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                maxLines = 1,
            )
            Arrow("›", ink, canBrowse, onNext)
        }
    }
}

@Composable
private fun Arrow(text: String, color: Color, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(RoundedCornerShape(Corners.xl)).alpha(if (enabled) 1f else 0f)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = color, fontSize = TextSizes.display)
    }
}

private fun DrawScope.drawBig(
    shape: ChordShape,
    measurer: TextMeasurer,
    ink: Color,
    fretColor: Color,
    dot: Color,
    dotText: Color,
) {
    val frets = shape.frets
    val fingers = shape.fingers
    val n = frets.size
    val w = size.width
    val h = size.height
    val full = w * 0.72f
    val span = full * minOf(1f, (n - 1) / 5f * 1.35f)
    val left = w * 0.2f + (full - span) / 2f
    val right = left + span
    val top = h * 0.17f
    val bottom = h * 0.97f
    val rows = 5
    val sx = (right - left) / (n - 1).coerceAtLeast(1)
    val sy = (bottom - top) / rows
    val r = minOf(sx, sy) * 0.42f
    val base = shape.baseFret
    val stringW = 2.4.dp.toPx()

    // frets (light), then the nut or the top line
    for (i in 1..rows) {
        val y = top + i * sy
        drawLine(fretColor, Offset(left, y), Offset(right, y), 2.dp.toPx())
    }
    drawLine(ink, Offset(left - stringW / 2, top), Offset(right + stringW / 2, top), if (base == 1) 5.dp.toPx() else 2.dp.toPx())
    // strings (thick, in ink)
    for (s in 0 until n) {
        val x = left + s * sx
        drawLine(ink, Offset(x, top), Offset(x, bottom), stringW, cap = StrokeCap.Square)
    }
    // fret number on the left of the first row
    val label = measurer.measure("$base", TextStyle(color = ink, fontSize = (sy * 0.55f).toSp()))
    drawText(label, topLeft = Offset(left - label.size.width - 8.dp.toPx(), top + sy / 2 - label.size.height / 2))

    // open and muted strings above
    val markR = r * 0.72f
    for (s in 0 until n) {
        val x = left + s * sx
        val y = top - markR - 6.dp.toPx()
        if (frets[s] == 0) {
            drawCircle(ink, markR, Offset(x, y), style = Stroke(2.dp.toPx()))
        } else if (frets[s] < 0) {
            val d = markR * 0.75f
            drawLine(ink, Offset(x - d, y - d), Offset(x + d, y + d), 2.dp.toPx())
            drawLine(ink, Offset(x - d, y + d), Offset(x + d, y - d), 2.dp.toPx())
        }
    }

    val numStyle = TextStyle(color = dotText, fontSize = (r * 1.2f).toSp(), fontWeight = FontWeight.Bold)
    fun number(text: String, c: Offset) {
        val m = measurer.measure(text, numStyle)
        drawText(m, topLeft = Offset(c.x - m.size.width / 2f, c.y - m.size.height / 2f))
    }

    // barre: one bar across the strings pressed by finger 1
    val barre = shape.barreFret()
    val barreStrings = if (barre != null) frets.indices.filter { frets[it] == barre && fingers[it] == 1 } else emptyList()
    if (barre != null && barreStrings.size >= 2) {
        val y = top + (barre - base + 0.5f) * sy
        val x0 = left + barreStrings.min() * sx
        val x1 = left + barreStrings.max() * sx
        drawRoundRect(dot, Offset(x0 - r, y - r), Size(x1 - x0 + 2 * r, 2 * r), CornerRadius(r, r))
        number("1", Offset(x0, y))
        number("1", Offset(x1, y))
    }
    for (s in 0 until n) {
        val f = frets[s]
        if (f <= 0) continue
        if (barre != null && barreStrings.size >= 2 && s in barreStrings) continue
        val row = f - base
        if (row !in 0 until rows) continue
        val c = Offset(left + s * sx, top + (row + 0.5f) * sy)
        drawCircle(dot, r, c)
        if (fingers[s] > 0) number("${fingers[s]}", c)
    }
}
