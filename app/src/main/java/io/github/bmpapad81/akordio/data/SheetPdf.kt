package io.github.bmpapad81.akordio.data

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import androidx.compose.ui.graphics.asAndroidPath
import io.github.bmpapad81.akordio.music.ChordShape
import io.github.bmpapad81.akordio.music.Sheet
import io.github.bmpapad81.akordio.music.SheetBar
import io.github.bmpapad81.akordio.music.StaffNote
import io.github.bmpapad81.akordio.music.pretty
import io.github.bmpapad81.akordio.ui.MusicGlyphs
import kotlin.math.abs

/** Tablature and piano staff rows for the PDF, the same drawing as the "Παρτιτούρα" view, on paper. */
internal object SheetPdf {
    const val BARS_PER_ROW = 4
    private val INK = Color.rgb(0x17, 0x19, 0x1C)
    private val LINE = Color.rgb(0x8A, 0x90, 0x98)
    private val DIM = Color.rgb(0x9A, 0xA0, 0xA8)
    private val TEAL = Color.rgb(0x0F, 0x76, 0x6E)

    private val glyphs = HashMap<String, Path>()
    private fun g(name: String, p: () -> androidx.compose.ui.graphics.Path): Path = synchronized(glyphs) { glyphs.getOrPut(name) { p().asAndroidPath() } }
    private val gClef get() = g("g") { MusicGlyphs.G_CLEF }
    private val fClef get() = g("f") { MusicGlyphs.F_CLEF }
    private val whole get() = g("w") { MusicGlyphs.HEAD_WHOLE }
    private val half get() = g("h") { MusicGlyphs.HEAD_HALF }
    private val black get() = g("b") { MusicGlyphs.HEAD_BLACK }
    private val sharp get() = g("s") { MusicGlyphs.SHARP }
    private val flat get() = g("fl") { MusicGlyphs.FLAT }
    private val natural get() = g("n") { MusicGlyphs.NATURAL }
    private val dot get() = g("d") { MusicGlyphs.DOT }
    private fun digit(d: Int) = g("t$d") { MusicGlyphs.DIGITS[d] }

    private val fill = Paint().apply { color = INK; isAntiAlias = true; style = Paint.Style.FILL }

    private fun Canvas.glyph(p: Path, x: Float, y: Float, sp: Float, color: Int) {
        val k = sp / MusicGlyphs.SPACE
        save(); translate(x, y); scale(k, k)
        fill.color = color
        drawPath(p, fill)
        restore()
    }

    private fun line(color: Int, w: Float) = Paint().apply { this.color = color; strokeWidth = w; isAntiAlias = true }

    private fun name(c: Canvas, text: String, x: Float, y: Float, room: Float, right: Float, size: Float) {
        val p = Paint().apply { color = TEAL; textSize = size; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true }
        if (SymbolText.width(text, p) > room) p.textSize = size * 0.8f
        val w = SymbolText.width(text, p)
        SymbolText.draw(c, text, minOf(x, right - w).coerceAtLeast(0f), y, p)
    }

    // ---------------- tablature ----------------

    private const val TAB_LS = 7f

    fun tabRowHeight(strings: Int): Float = 13f + (strings - 1) * TAB_LS + 14f

    fun drawTabRow(
        c: Canvas, x0: Float, y0: Float, width: Float, row: List<SheetBar>, barBeats: Int, strings: Int,
        shape: (String) -> ChordShape?,
    ) {
        val top = y0 + 13f
        val bottom = top + (strings - 1) * TAB_LS
        val thin = line(LINE, 0.6f)
        val bar = line(INK, 0.8f)
        for (l in 0 until strings) c.drawLine(x0, top + l * TAB_LS, x0 + width, top + l * TAB_LS, thin)
        c.drawLine(x0, top, x0, bottom, line(INK, 1.2f))
        val tabP = Paint().apply { color = INK; textSize = 7f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true; textAlign = Paint.Align.CENTER }
        val lh = (bottom - top) / 3f
        "TAB".forEachIndexed { i, ch -> c.drawText(ch.toString(), x0 + 6f, top + i * lh + lh * 0.75f, tabP) }
        val start = x0 + 14f
        val barW = (x0 + width - start) / BARS_PER_ROW
        val padL = 9f; val padR = 4f
        val beatW = (barW - padL - padR) / barBeats
        val num = Paint().apply { textSize = 6.5f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true; textAlign = Paint.Align.CENTER }
        val gap = Paint().apply { color = Color.WHITE }
        val arrow = Paint().apply { textSize = 7.5f; isAntiAlias = true; textAlign = Paint.Align.CENTER }
        row.forEachIndexed { k, b ->
            val bx = start + k * barW
            c.drawLine(bx + barW, top, bx + barW, bottom, bar)
            for (ch in b.chords) {
                val sh = shape(ch.chord)
                for (i in 0 until ch.len) {
                    val cx = bx + padL + (ch.pos + i) * beatW + beatW * 0.3f
                    if (i == 0) name(c, ch.chord.pretty(), cx - 3f, y0 + 8f, ch.len * beatW, x0 + width, 8.5f)
                    num.color = if (i == 0) INK else DIM
                    if (sh != null) for (si in sh.frets.indices) {
                        val f = sh.frets[si]
                        if (f < 0) continue
                        val ln = strings - 1 - si
                        if (ln !in 0 until strings) continue
                        val t = f.toString()
                        val tw = num.measureText(t)
                        val ly = top + ln * TAB_LS
                        c.drawRect(cx - tw / 2f - 0.8f, ly - TAB_LS * 0.42f, cx + tw / 2f + 0.8f, ly + TAB_LS * 0.42f, gap)
                        c.drawText(t, cx, ly + 2.3f, num)
                    }
                    arrow.color = if (i == 0) INK else DIM
                    c.drawText("↓", cx, bottom + 10f, arrow)
                }
            }
        }
    }

    // ---------------- piano ----------------

    private const val SP = 4.4f

    fun pianoRowHeight(): Float = 13f + SP * 2.5f + SP * 13f + SP * 2.5f

    fun drawPianoRow(
        c: Canvas, x0: Float, y0: Float, width: Float, row: List<SheetBar>, barBeats: Int, sig: Int, first: Boolean,
        voiced: Map<Int, Sheet.PianoChord>,
    ) {
        val sp = SP
        val trebleTop = y0 + 13f + sp * 2.5f
        val bassTop = trebleTop + sp * 9f
        val bottom = bassTop + sp * 4f
        fun yT(step: Int) = trebleTop + (38 - step) * sp / 2f
        fun yB(step: Int) = bassTop + (26 - step) * sp / 2f
        val thin = line(LINE, 0.6f)
        for (l in 0..4) {
            c.drawLine(x0, trebleTop + l * sp, x0 + width, trebleTop + l * sp, thin)
            c.drawLine(x0, bassTop + l * sp, x0 + width, bassTop + l * sp, thin)
        }
        c.drawLine(x0, trebleTop, x0, bottom, line(INK, 1.2f))
        c.glyph(gClef, x0 + sp * 0.5f, yT(32), sp, INK)
        c.glyph(fClef, x0 + sp * 0.5f, yB(24), sp, INK)
        var x = x0 + sp * 3.6f
        val sharpSteps = intArrayOf(38, 35, 39, 36, 33, 37, 34)
        val flatSteps = intArrayOf(34, 37, 33, 36, 32, 35, 31)
        for (i in 0 until abs(sig)) {
            val st = if (sig > 0) sharpSteps[i] else flatSteps[i]
            val gl = if (sig > 0) sharp else flat
            c.glyph(gl, x, yT(st), sp, INK); c.glyph(gl, x, yB(st - 14), sp, INK)
            x += sp * 1.1f
        }
        if (first) {
            val topN = barBeats; val botN = if (barBeats >= 5) 8 else 4
            fun digits(v: Int, y: Float) {
                val ds = v.toString().map { it - '0' }
                val w = ds.sumOf { MusicGlyphs.DIGIT_W[it].toDouble() }.toFloat() * sp / MusicGlyphs.SPACE
                var dx = x + sp * 0.3f + (sp * 1.8f - w) / 2f
                for (d in ds) { c.glyph(digit(d), dx, y, sp, INK); dx += MusicGlyphs.DIGIT_W[d] * sp / MusicGlyphs.SPACE }
            }
            digits(topN, yT(36)); digits(botN, yT(32)); digits(topN, yB(22)); digits(botN, yB(18))
            x += sp * 2.6f
        }
        val start = x + sp * 0.6f
        val barW = (x0 + width - start) / BARS_PER_ROW
        val padL = sp * 2.4f; val padR = sp
        val beatW = (barW - padL - padR) / barBeats
        val barLine = line(INK, 0.8f)
        val keyAlters = Sheet.keyAlters(sig)
        row.forEachIndexed { k, b ->
            val bx = start + k * barW
            c.drawLine(bx + barW, trebleTop, bx + barW, bottom, barLine)
            val ts = HashMap<Int, Int>(); val bs = HashMap<Int, Int>()
            for (ch in b.chords) {
                val cx = bx + padL + ch.pos * beatW
                name(c, ch.sounding.pretty(), cx - sp * 0.2f, y0 + 8f, ch.len * beatW, x0 + width, 8.5f)
                val v = voiced[ch.beat] ?: continue
                val kind = when { ch.len >= 4 || (ch.len == barBeats && barBeats >= 4) -> 0; ch.len >= 2 -> 1; else -> 2 }
                val dotted = ch.len == 3 && kind == 1
                notes(c, v.right, cx, sp, kind, dotted, keyAlters, ts, ::yT, 34, 30, 38)
                v.left?.let { notes(c, listOf(it), cx, sp, kind, dotted, keyAlters, bs, ::yB, 22, 18, 26) }
            }
        }
    }

    private fun notes(
        c: Canvas, list: List<StaffNote>, x: Float, sp: Float, kind: Int, dotted: Boolean,
        keyAlters: IntArray, state: HashMap<Int, Int>, y: (Int) -> Float, middle: Int, low: Int, high: Int,
    ) {
        if (list.isEmpty()) return
        val head = when (kind) { 0 -> whole; 1 -> half; else -> black }
        val headW = (if (kind == 0) MusicGlyphs.HEAD_WHOLE_W else MusicGlyphs.HEAD_BLACK_W) * sp / MusicGlyphs.SPACE
        val sorted = list.sortedBy { it.step }
        val ledger = line(LINE, 0.6f)
        val lo = sorted.first().step; val hi = sorted.last().step
        var s = low - 2
        while (s >= lo) { c.drawLine(x - sp * 0.4f, y(s), x + headW + sp * 0.4f, y(s), ledger); s -= 2 }
        s = high + 2
        while (s <= hi) { c.drawLine(x - sp * 0.4f, y(s), x + headW + sp * 0.4f, y(s), ledger); s += 2 }
        var prev = Int.MIN_VALUE; var prevShifted = false
        for (nt in sorted) {
            val shifted = nt.step - prev == 1 && !prevShifted
            val hx = if (shifted) x + headW else x
            c.glyph(head, hx, y(nt.step), sp, INK)
            if (dotted) c.glyph(dot, hx + headW + sp * 0.3f, y(nt.step) - if (nt.step % 2 == 0) sp / 2f else 0f, sp, INK)
            prev = nt.step; prevShifted = shifted
        }
        val cols = ArrayList<MutableList<Int>>()
        for (nt in sorted.reversed()) {
            val now = state[nt.step] ?: keyAlters[nt.letter]
            if (nt.alter == now) continue
            state[nt.step] = nt.alter
            var col = cols.indexOfFirst { used -> used.all { abs(it - nt.step) >= 6 } }
            if (col < 0) { cols += mutableListOf<Int>(); col = cols.size - 1 }
            cols[col] += nt.step
            val gl = when (nt.alter) { 1 -> sharp; -1 -> flat; else -> natural }
            c.glyph(gl, x - sp * 1.25f - col * sp * 1.1f, y(nt.step), sp, INK)
        }
        if (kind != 0) {
            val stem = line(INK, 0.8f)
            val up = sorted.sumOf { it.step } / sorted.size.toFloat() < middle
            if (up) c.drawLine(x + headW - 0.4f, y(lo), x + headW - 0.4f, y(hi) - sp * 3.5f, stem)
            else c.drawLine(x + 0.4f, y(hi), x + 0.4f, y(lo) + sp * 3.5f, stem)
        }
    }
}
