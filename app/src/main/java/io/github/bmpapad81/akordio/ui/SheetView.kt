package io.github.bmpapad81.akordio.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.bmpapad81.akordio.music.ChordShape
import io.github.bmpapad81.akordio.music.Sheet
import io.github.bmpapad81.akordio.music.SheetBar
import io.github.bmpapad81.akordio.music.StaffNote
import io.github.bmpapad81.akordio.music.pretty

private const val BARS_PER_ROW = 2

/** The notes of one chord for the piano: right hand and left hand. */
private class PianoChord(val right: List<StaffNote>, val left: StaffNote?)

/**
 * The song as sheet music, made from its chords: guitar tablature (the chord shapes, a stroke
 * on each beat) or the piano on a grand staff (the chord in the right hand, its root in the left).
 * The beat playing now is lit; tap a beat to go there, hold it to correct its chord.
 */
@Composable
fun SheetView(
    bars: List<SheetBar>,
    piano: Boolean,
    /** The key as it sounds, for the key signature. */
    key: String,
    barBeats: Int,
    cur: Int,
    beatCount: Int,
    strings: Int,
    tabShape: (String) -> ChordShape?,
    onSeek: (Int) -> Unit,
    onEdit: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalPalette.current
    val measurer = rememberTextMeasurer()
    val sig = remember(key) { Sheet.keySignature(key) }
    // the right hand moves as little as it can from chord to chord, through the whole song
    val voiced = remember(bars, sig, piano) {
        if (!piano) emptyMap() else {
            val m = HashMap<Int, PianoChord>()
            var prev: List<StaffNote>? = null
            for (b in bars) for (c in b.chords) {
                val r = Sheet.rightHand(c.sounding, sig, prev)
                if (r.isNotEmpty()) prev = r
                m[c.beat] = PianoChord(r, Sheet.leftHand(c.sounding, sig))
            }
            m
        }
    }
    val rows = remember(bars) { bars.chunked(BARS_PER_ROW) }
    val curRow = rows.indexOfFirst { row -> row.any { cur >= it.firstBeat && cur < it.firstBeat + barBeats } }
    val state = rememberLazyListState()
    LaunchedEffect(curRow) { if (curRow >= 0) state.animateScrollToItem(curRow) }
    val rowHeight = if (piano) 140.dp else 92.dp

    Box(
        modifier.clip(RoundedCornerShape(Corners.m)).background(p.panel)
            .border(1.dp, p.line, RoundedCornerShape(Corners.m))
    ) {
        LazyColumn(state = state, contentPadding = PaddingValues(vertical = 4.dp)) {
            items(rows.size) { r ->
                val row = rows[r]
                val geo = remember(piano, sig, r, strings) { RowGeometry(piano, sig, first = r == 0, strings = strings) }
                Canvas(
                    Modifier.fillMaxWidth().height(rowHeight)
                        .pointerInput(row, barBeats, beatCount) {
                            fun beatAt(x: Float): Int? {
                                val start = geo.headerWidth(this, barBeats)
                                val barW = (size.width - start) / BARS_PER_ROW
                                val k = ((x - start) / barW).toInt()
                                val bar = row.getOrNull(k) ?: return null
                                val inner = barW - geo.padL(this) - geo.padR(this)
                                val pos = ((x - start - k * barW - geo.padL(this)) / (inner / barBeats)).toInt().coerceIn(0, barBeats - 1)
                                return (bar.firstBeat + pos).takeIf { it in 0 until beatCount }
                            }
                            detectTapGestures(
                                onTap = { o -> beatAt(o.x)?.let(onSeek) },
                                onLongPress = { o -> beatAt(o.x)?.let(onEdit) },
                            )
                        }
                ) {
                    val colors = SheetColors(ink = p.text, line = p.muted, dim = p.dim, accent = p.accent, bg = p.panel)
                    if (piano) drawPianoRow(geo, row, barBeats, cur, voiced, colors, measurer)
                    else drawTabRow(geo, row, barBeats, cur, strings, tabShape, colors, measurer)
                }
            }
        }
    }
}

private class SheetColors(val ink: Color, val line: Color, val dim: Color, val accent: Color, val bg: Color)

/** Sizes of one row of the sheet. */
private class RowGeometry(val piano: Boolean, val sig: Int, val first: Boolean, val strings: Int) {
    fun space(d: androidx.compose.ui.unit.Density): Float = with(d) { 6.dp.toPx() }
    fun padL(d: androidx.compose.ui.unit.Density): Float = space(d) * 2.4f
    fun padR(d: androidx.compose.ui.unit.Density): Float = space(d) * 1.0f

    /** Clef, key signature and (in the first row) time signature. */
    fun headerWidth(d: androidx.compose.ui.unit.Density, barBeats: Int): Float {
        val sp = space(d)
        if (!piano) return with(d) { 22.dp.toPx() }
        var w = sp * 4.2f + kotlin.math.abs(sig) * sp * 1.1f
        if (first) w += sp * 2.6f
        return w
    }
}

private fun DrawScope.glyph(path: Path, x: Float, y: Float, sp: Float, color: Color) {
    val k = sp / MusicGlyphs.SPACE
    translate(x, y) { scale(k, k, pivot = Offset.Zero) { drawPath(path, color) } }
}

/** A chord name above the staff: smaller when it has little room, never past the right edge. */
private fun DrawScope.label(m: TextMeasurer, text: String, x: Float, y: Float, color: Color, fontSize: Float, bold: Boolean = false, room: Float = Float.MAX_VALUE) {
    var t = m.measure(text, TextStyle(color = color, fontSize = fontSize.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal))
    if (t.size.width > room) t = m.measure(text, TextStyle(color = color, fontSize = (fontSize * 0.8f).sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal))
    drawText(t, topLeft = Offset(minOf(x, size.width - t.size.width - 2.dp.toPx()).coerceAtLeast(0f), y))
}

private fun DrawScope.drawPianoRow(
    geo: RowGeometry, row: List<SheetBar>, barBeats: Int, cur: Int,
    voiced: Map<Int, PianoChord>, c: SheetColors, m: TextMeasurer,
) {
    val sp = geo.space(this)
    val trebleTop = 18.dp.toPx() + sp * 2.5f
    val bassTop = trebleTop + sp * 9f
    val bottom = bassTop + sp * 4f
    fun yTreble(step: Int) = trebleTop + (38 - step) * sp / 2f
    fun yBass(step: Int) = bassTop + (26 - step) * sp / 2f
    val stroke = 1.dp.toPx()
    val left = 2.dp.toPx()

    // highlight of the beat playing now
    val start = geo.headerWidth(this, barBeats) + left
    val barW = (size.width - start) / BARS_PER_ROW
    val inner = barW - geo.padL(this) - geo.padR(this)
    val beatW = inner / barBeats
    row.forEachIndexed { k, bar ->
        val pos = cur - bar.firstBeat
        if (pos in 0 until barBeats) drawRect(
            c.accent.copy(alpha = 0.18f),
            Offset(start + k * barW + geo.padL(this) + pos * beatW - beatW * 0.1f, trebleTop - sp * 2.5f),
            Size(beatW, bottom - trebleTop + sp * 4.5f),
        )
    }

    // staves
    for (l in 0..4) {
        drawLine(c.line, Offset(left, trebleTop + l * sp), Offset(size.width, trebleTop + l * sp), stroke)
        drawLine(c.line, Offset(left, bassTop + l * sp), Offset(size.width, bassTop + l * sp), stroke)
    }
    drawLine(c.ink, Offset(left, trebleTop), Offset(left, bottom), stroke * 1.5f)
    // clefs
    glyph(MusicGlyphs.G_CLEF, left + sp * 0.5f, yTreble(32), sp, c.ink)
    glyph(MusicGlyphs.F_CLEF, left + sp * 0.5f, yBass(24), sp, c.ink)
    // key signature
    var x = left + sp * 3.6f
    val sharpSteps = intArrayOf(38, 35, 39, 36, 33, 37, 34)
    val flatSteps = intArrayOf(34, 37, 33, 36, 32, 35, 31)
    for (i in 0 until kotlin.math.abs(geo.sig)) {
        val st = if (geo.sig > 0) sharpSteps[i] else flatSteps[i]
        val g = if (geo.sig > 0) MusicGlyphs.SHARP else MusicGlyphs.FLAT
        glyph(g, x, yTreble(st), sp, c.ink)
        glyph(g, x, yBass(st - 14), sp, c.ink)
        x += sp * 1.1f
    }
    // time signature, in the first row only
    if (geo.first) {
        val top = barBeats; val bot = if (barBeats >= 5) 8 else 4
        fun digits(v: Int, y: Float) {
            val ds = v.toString().map { it - '0' }
            val w = ds.sumOf { MusicGlyphs.DIGIT_W[it].toDouble() }.toFloat() * sp / MusicGlyphs.SPACE
            var dx = x + sp * 0.3f + (sp * 1.8f - w) / 2f
            for (d in ds) { glyph(MusicGlyphs.DIGITS[d], dx, y, sp, c.ink); dx += MusicGlyphs.DIGIT_W[d] * sp / MusicGlyphs.SPACE }
        }
        digits(top, yTreble(36)); digits(bot, yTreble(32))
        digits(top, yBass(22)); digits(bot, yBass(18))
    }

    row.forEachIndexed { k, bar ->
        val bx = start + k * barW
        drawLine(c.ink, Offset(bx + barW, trebleTop), Offset(bx + barW, bottom), stroke)
        val keyAlters = Sheet.keyAlters(geo.sig)
        val trebleState = HashMap<Int, Int>()
        val bassState = HashMap<Int, Int>()
        for (ch in bar.chords) {
            val playing = cur >= ch.beat && cur < ch.beat + ch.len
            val color = if (playing) c.accent else c.ink
            val cx = bx + geo.padL(this) + ch.pos * beatW
            label(m, ch.sounding.pretty(), cx - sp * 0.2f, 0f, color, 13f, bold = true, room = ch.len * beatW)
            val v = voiced[ch.beat] ?: continue
            val kind = when {
                ch.len >= 4 || (ch.len == barBeats && barBeats >= 4) -> 0
                ch.len >= 2 -> 1
                else -> 2
            }
            val dotted = ch.len == 3 && kind == 1
            drawChordNotes(v.right, cx, sp, kind, dotted, color, c, keyAlters, trebleState, ::yTreble, middle = 34, low = 30, high = 38)
            v.left?.let { drawChordNotes(listOf(it), cx, sp, kind, dotted, color, c, keyAlters, bassState, ::yBass, middle = 22, low = 18, high = 26) }
        }
    }
}

private fun DrawScope.drawChordNotes(
    notes: List<StaffNote>, x: Float, sp: Float, kind: Int, dotted: Boolean, color: Color, c: SheetColors,
    keyAlters: IntArray, state: HashMap<Int, Int>, y: (Int) -> Float, middle: Int, low: Int, high: Int,
) {
    if (notes.isEmpty()) return
    val head = when (kind) { 0 -> MusicGlyphs.HEAD_WHOLE; 1 -> MusicGlyphs.HEAD_HALF; else -> MusicGlyphs.HEAD_BLACK }
    val headW = (if (kind == 0) MusicGlyphs.HEAD_WHOLE_W else MusicGlyphs.HEAD_BLACK_W) * sp / MusicGlyphs.SPACE
    val sorted = notes.sortedBy { it.step }
    val stroke = 1.dp.toPx()
    // ledger lines
    val lo = sorted.first().step; val hi = sorted.last().step
    var s = low - 2
    while (s >= lo) { drawLine(c.line, Offset(x - sp * 0.4f, y(s)), Offset(x + headW + sp * 0.4f, y(s)), stroke); s -= 2 }
    s = high + 2
    while (s <= hi) { drawLine(c.line, Offset(x - sp * 0.4f, y(s)), Offset(x + headW + sp * 0.4f, y(s)), stroke); s += 2 }
    // heads; the upper note of a second goes beside the other
    var prevStep = Int.MIN_VALUE; var prevShifted = false
    val xs = FloatArray(sorted.size)
    sorted.forEachIndexed { i, nt ->
        val shifted = nt.step - prevStep == 1 && !prevShifted
        xs[i] = if (shifted) x + headW else x
        glyph(head, xs[i], y(nt.step), sp, color)
        if (dotted) glyph(MusicGlyphs.DOT, xs[i] + headW + sp * 0.3f, y(nt.step) - if (nt.step % 2 == 0) sp / 2f else 0f, sp, color)
        prevStep = nt.step; prevShifted = shifted
    }
    // accidentals, in columns so they do not touch
    val cols = ArrayList<MutableList<Int>>()
    for (nt in sorted.reversed()) {
        val now = state[nt.step] ?: keyAlters[nt.letter]
        if (nt.alter == now) continue
        state[nt.step] = nt.alter
        var col = cols.indexOfFirst { used -> used.all { kotlin.math.abs(it - nt.step) >= 6 } }
        if (col < 0) { cols += mutableListOf<Int>(); col = cols.size - 1 }
        cols[col] += nt.step
        val g = when (nt.alter) { 1 -> MusicGlyphs.SHARP; -1 -> MusicGlyphs.FLAT; else -> MusicGlyphs.NATURAL }
        glyph(g, x - sp * 1.25f - col * sp * 1.1f, y(nt.step), sp, color)
    }
    // stem
    if (kind != 0) {
        val avg = sorted.sumOf { it.step } / sorted.size.toFloat()
        val up = avg < middle
        val sx = if (up) x + headW - stroke / 2 else x + stroke / 2
        if (up) drawLine(color, Offset(sx, y(lo)), Offset(sx, y(hi) - sp * 3.5f), stroke * 1.2f)
        else drawLine(color, Offset(sx, y(hi)), Offset(sx, y(lo) + sp * 3.5f), stroke * 1.2f)
    }
}

private fun DrawScope.drawTabRow(
    geo: RowGeometry, row: List<SheetBar>, barBeats: Int, cur: Int, strings: Int,
    tabShape: (String) -> ChordShape?, c: SheetColors, m: TextMeasurer,
) {
    val top = 24.dp.toPx()
    val ls = 9.dp.toPx()
    val bottom = top + (strings - 1) * ls
    val stroke = 1.dp.toPx()
    val left = 2.dp.toPx()
    val start = geo.headerWidth(this, barBeats) + left
    val barW = (size.width - start) / BARS_PER_ROW
    val inner = barW - geo.padL(this) - geo.padR(this)
    val beatW = inner / barBeats

    row.forEachIndexed { k, bar ->
        val pos = cur - bar.firstBeat
        if (pos in 0 until barBeats) drawRect(
            c.accent.copy(alpha = 0.18f),
            Offset(start + k * barW + geo.padL(this) + pos * beatW - beatW * 0.2f, top - ls),
            Size(beatW, bottom - top + ls * 3.2f),
        )
    }
    for (l in 0 until strings) drawLine(c.line, Offset(left, top + l * ls), Offset(size.width, top + l * ls), stroke)
    drawLine(c.ink, Offset(left, top), Offset(left, bottom), stroke * 1.5f)
    // T A B
    val letterH = (bottom - top) / 3f
    "TAB".forEachIndexed { i, ch ->
        val t = m.measure(ch.toString(), TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold))
        drawText(t, c.ink, Offset(left + 6.dp.toPx(), top + i * letterH + (letterH - t.size.height) / 2f))
    }
    val numStyle = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold)
    row.forEachIndexed { k, bar ->
        val bx = start + k * barW
        drawLine(c.ink, Offset(bx + barW, top), Offset(bx + barW, bottom), stroke)
        for (ch in bar.chords) {
            val playing = cur >= ch.beat && cur < ch.beat + ch.len
            val color = if (playing) c.accent else c.ink
            val shape = tabShape(ch.chord)
            for (b in 0 until ch.len) {
                val cx = bx + geo.padL(this) + (ch.pos + b) * beatW + beatW * 0.3f
                if (b == 0) label(m, ch.chord.pretty(), cx - 4.dp.toPx(), 0f, color, 13f, bold = true, room = ch.len * beatW)
                val ink = if (b == 0) color else if (playing) color.copy(alpha = 0.75f) else c.dim
                if (shape != null) for (si in shape.frets.indices) {
                    val f = shape.frets[si]
                    if (f < 0) continue
                    val line = strings - 1 - si
                    if (line !in 0 until strings) continue
                    val t = m.measure(f.toString(), numStyle)
                    val ty = top + line * ls - t.size.height / 2f
                    drawRect(c.bg, Offset(cx - t.size.width / 2f - 1.dp.toPx(), top + line * ls - ls * 0.45f), Size(t.size.width + 2.dp.toPx(), ls * 0.9f))
                    drawText(t, ink, Offset(cx - t.size.width / 2f, ty))
                }
                val arrow = m.measure("↓", TextStyle(fontSize = 12.sp))
                drawText(arrow, if (b == 0) color else c.dim, Offset(cx - arrow.size.width / 2f, bottom + ls * 0.4f))
            }
        }
    }
}

/** Height of the sheet box. */
val SheetHeight: Dp = 292.dp
