package io.github.bmpapad81.akordio.data

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import io.github.bmpapad81.akordio.music.Instrument
import io.github.bmpapad81.akordio.music.Music
import io.github.bmpapad81.akordio.music.pretty
import java.io.File

/** What goes on the sheet; chosen in the preview. */
data class PdfOptions(
    val lyrics: Boolean = true,
    val diagrams: Boolean = true,
    /** Bars with one box per beat (after the lyrics when both are on). */
    val bars: Boolean = false,
    val paper: Paper = Paper.A4,
    val textSize: TextSize = TextSize.Normal,
    val instrument: Instrument = Instrument.Guitar,
    val leftHanded: Boolean = false,
    /** Chords with their colour (Am7, Gsus4…) where the analysis found it. */
    val detailed: Boolean = false,
    /** Tablature of the chord shapes, a stroke on each beat. */
    val tab: Boolean = false,
    /** Piano on a grand staff: the chord in the right hand, its root in the left. */
    val staff: Boolean = false,
)

/**
 * The chord sheet in style "Α · Καθαρό": title, artist and key chips, the chord diagrams between two thin
 * lines, then the verses and choruses with the chords over the words (or bars, when there are no lyrics).
 */
object ChordSheetPdf {
    private const val M = 42f
    private val TEAL = Color.rgb(0x0F, 0x76, 0x6E)
    private val CHIP_BG = Color.rgb(0xE1, 0xF5, 0xEE)
    private val CHIP_FG = Color.rgb(0x08, 0x50, 0x41)
    private val RULE = Color.rgb(0xE5, 0xE7, 0xEB)
    private val GREY = Color.rgb(0x5F, 0x66, 0x70)
    private val LIGHT = Color.rgb(0x9A, 0xA0, 0xA8)

    fun shareIntent(context: Context, file: File, title: String): Intent {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, "Φύλλο συγχορδιών")
    }

    fun fileName(song: SavedSong): String =
        song.title.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().take(40).ifEmpty { "Akordio" } + ".pdf"

    /** [transpose] = how the song sounds; [capo] = capo fret, the shapes are drawn [capo] frets lower. */
    fun create(context: Context, song: SavedSong, transpose: Int, capo: Int, lyrics: Lyrics?, opt: PdfOptions): File {
        val pages = layout(song, transpose, capo, lyrics, opt)
        val doc = PdfDocument()
        val w = opt.paper.width; val h = opt.paper.height
        val footer = Paint().apply { color = LIGHT; textSize = 8f; isAntiAlias = true }
        val usedLyrics = lyrics != null && opt.lyrics
        val left = "Akordio" + if (usedLyrics) " · Στίχοι: ${lyrics!!.source}" +
            (if (!lyrics.synced) " · θέσεις συγχορδιών κατά προσέγγιση" else "") else ""
        pages.forEachIndexed { i, ops ->
            val page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, i + 1).create())
            val c = page.canvas
            ops.forEach { it(c) }
            c.drawText(left, M, h - 18f, footer)
            val num = "${i + 1} / ${pages.size}"
            c.drawText(num, w - M - footer.measureText(num), h - 18f, footer)
            doc.finishPage(page)
        }
        val dir = File(context.cacheDir, "pdf").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, fileName(song))
        out.outputStream().use { doc.writeTo(it) }
        doc.close()
        return out
    }

    private fun layout(song: SavedSong, transpose: Int, capo: Int, lyrics: Lyrics?, opt: PdfOptions): List<List<(Canvas) -> Unit>> {
        val f = opt.textSize.scale
        val w = opt.paper.width.toFloat(); val h = opt.paper.height.toFloat()
        val bottom = h - M - 8f
        val chords = song.chords.indices.map { Music.transpose(song.shown(it, opt.detailed), transpose - capo) }
        val key = Music.transpose(song.key, transpose)

        val pages = ArrayList<MutableList<(Canvas) -> Unit>>()
        var ops = ArrayList<(Canvas) -> Unit>().also { pages.add(it) }
        var y = M
        fun newPage() { ops = ArrayList<(Canvas) -> Unit>().also { pages.add(it) }; y = M }
        fun need(space: Float) { if (y + space > bottom) newPage() }

        val titleP = Paint().apply { color = Color.rgb(0x17, 0x19, 0x1C); textSize = 20f * f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true }
        val artistP = Paint().apply { color = GREY; textSize = 11f * f; isAntiAlias = true }
        val chipP = Paint().apply { color = CHIP_FG; textSize = 9f * f; isAntiAlias = true }
        val chipBg = Paint().apply { color = CHIP_BG; isAntiAlias = true }
        val rule = Paint().apply { color = RULE; strokeWidth = 1f }
        val words = Paint().apply { color = Color.rgb(0x17, 0x19, 0x1C); textSize = 11.5f * f; isAntiAlias = true }
        val chordP = Paint().apply { color = TEAL; textSize = 10.5f * f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true }
        val greyP = Paint().apply { color = GREY; textSize = 9.5f * f; isAntiAlias = true }
        val pillP = Paint().apply { color = TEAL; textSize = 8.5f * f; typeface = Typeface.DEFAULT_BOLD; letterSpacing = 0.06f; isAntiAlias = true }
        val pillStroke = Paint().apply { color = TEAL; style = Paint.Style.STROKE; strokeWidth = 0.9f; isAntiAlias = true }
        val barLine = Paint().apply { color = Color.rgb(0xC9, 0xCD, 0xD2); style = Paint.Style.STROKE; strokeWidth = 0.8f }
        val dotP = Paint().apply { color = Color.rgb(0xB4, 0xB9, 0xBF); textSize = 10f * f; isAntiAlias = true }

        // ---- header ----
        val title = song.title.let { if (titleP.measureText(it) > w - 2 * M) ellipsize(it, titleP, w - 2 * M) else it }
        y += 20f * f
        val ty = y; ops.add { it.drawText(title, M, ty, titleP) }
        if (song.artist.isNotBlank()) { y += 15f * f; val ay = y; ops.add { it.drawText(song.artist, M, ay, artistP) } }
        y += 10f
        val chips = listOfNotNull(
            "Τόνος: ${Music.keyNameGreek(key)}" + if (transpose != 0) " (${if (transpose > 0) "+" else ""}$transpose)" else "",
            if (song.method == MicSongs.METHOD) null else "%.0f BPM".format(song.bpm),
            if (capo > 0) "Capo: ${capo}ο τάστο" else "Capo: —",
            opt.instrument.takeIf { it != Instrument.Guitar }?.label,
        )
        var cx = M
        val chipH = 15f * f
        for (t in chips) {
            val tw = SymbolText.width(t, chipP) + 12f
            val x0 = cx; val y0 = y
            ops.add { c ->
                c.drawRoundRect(RectF(x0, y0, x0 + tw, y0 + chipH), 4f, 4f, chipBg)
                SymbolText.draw(c, t, x0 + 6f, y0 + chipH * 0.72f, chipP)
            }
            cx += tw + 6f
        }
        y += chipH + 12f

        // ---- diagrams ----
        val used = chords.filter { it != "N" }.distinct()
        if (opt.diagrams && used.isNotEmpty()) {
            val dw = 52f; val dh = 86f; val gap = 14f
            val perRow = ((w - 2 * M + gap) / (dw + gap)).toInt().coerceAtLeast(1)
            val rows = (used.size + perRow - 1) / perRow
            val ry = y
            ops.add { it.drawLine(M, ry, w - M, ry, rule) }
            y += 8f
            for (r in 0 until rows) {
                need(dh)
                val rowY = y
                used.subList(r * perRow, minOf(used.size, (r + 1) * perRow)).forEachIndexed { i, ch ->
                    val x = M + i * (dw + gap)
                    ops.add { drawDiagram(it, ch, x, rowY, opt.instrument, opt.leftHanded) }
                }
                y += dh
            }
            val ry2 = y
            ops.add { it.drawLine(M, ry2, w - M, ry2, rule) }
            y += 10f
        }

        // ---- body ----
        val maxW = w - 2 * M
        val showLyrics = lyrics != null && opt.lyrics
        val showBars = opt.bars || (!showLyrics && !opt.tab && !opt.staff)
        if (showLyrics) {
            for (row in LyricsLayout.rows(chords, song.beats, lyrics)) {
                when (row) {
                    is SheetRow.Gap -> y += 6f * f
                    is SheetRow.Section -> {
                        need(18f * f + 30f * f)
                        y += 8f * f
                        val label = row.label.uppercase()
                        val tw = pillP.measureText(label) + 14f
                        val ph = 13f * f
                        val y0 = y
                        ops.add { c ->
                            c.drawRoundRect(RectF(M, y0, M + tw, y0 + ph), ph / 2, ph / 2, pillStroke)
                            c.drawText(label, M + 7f, y0 + ph * 0.73f, pillP)
                        }
                        y += ph + 5f
                    }
                    is SheetRow.Chords -> {
                        need(16f * f)
                        y += 12f * f
                        var x = M
                        row.label?.let { l ->
                            val yy = y; val t = "$l:"
                            ops.add { it.drawText(t, M, yy, greyP) }
                            x += greyP.measureText(t) + 6f
                        }
                        for (name in row.chords) {
                            val ch = name.pretty()
                            val tw = SymbolText.width(ch, chordP)
                            if (x + tw > w - M) { x = M + 16f; y += 14f * f; need(14f * f) }
                            val xx = x; val yy = y
                            ops.add { SymbolText.draw(it, ch, xx, yy, chordP) }
                            x += tw + 12f
                        }
                        y += 6f * f
                    }
                    is SheetRow.Line -> {
                        for ((text, here) in wrap(row, words, maxW)) {
                            need(if (here.isEmpty()) 16f * f else 29f * f)
                            if (here.isNotEmpty()) {
                                var minX = M
                                val yy = y + 11f * f
                                for ((at, name) in here) {
                                    val ch = name.pretty()
                                    val x = maxOf(M + words.measureText(text, 0, at.coerceIn(0, text.length)), minX)
                                    ops.add { SymbolText.draw(it, ch, x, yy, chordP) }
                                    minX = x + SymbolText.width(ch, chordP) + 5f
                                }
                                y += 13f * f
                            }
                            val ly = y + 12f * f
                            ops.add { it.drawText(text, M, ly, words) }
                            y += 16f * f
                        }
                    }
                }
            }
        }
        if (showBars) {
            // bars: 4 per row, one box per beat; the chord is written where it starts,
            // the following beats of the same chord are lightly tinted
            if (showLyrics) {
                need(40f * f)
                y += 12f * f
                val label = "ΜΠΑΡΕΣ"
                val tw = pillP.measureText(label) + 14f
                val ph = 13f * f
                val y0 = y
                ops.add { c ->
                    c.drawRoundRect(RectF(M, y0, M + tw, y0 + ph), ph / 2, ph / 2, pillStroke)
                    c.drawText(label, M + 7f, y0 + ph * 0.73f, pillP)
                }
                y += ph + 6f
            }
            val bb = song.barBeats
            val hint = "Κάθε κουτάκι = 1 χτύπος · $bb χτύποι ανά μπάρα"
            need(14f)
            val hy = y + 8f
            ops.add { it.drawText(hint, M, hy, greyP) }
            y += 16f
            val pad = (bb - song.downbeat % bb) % bb
            val total = pad + chords.size
            val numW = 16f
            val barGap = 7f
            val beatGap = 2f
            val barW = (maxW - numW - 3 * barGap) / 4f
            val beatW = (barW - (bb - 1) * beatGap) / bb
            val boxH = 22f * f
            val startFill = Paint().apply { color = Color.rgb(0xCD, 0xEF, 0xE6); isAntiAlias = true }
            val holdFill = Paint().apply { color = Color.rgb(0xEE, 0xF8, 0xF5); isAntiAlias = true }
            val emptyFill = Paint().apply { color = Color.rgb(0xF3, 0xF4, 0xF6); isAntiAlias = true }
            val edge = Paint().apply { color = TEAL; strokeWidth = 2f }
            val boxChord = Paint(chordP).apply { textSize = 9.5f * f }
            val numP = Paint().apply { color = LIGHT; textSize = 7.5f; textAlign = Paint.Align.RIGHT; isAntiAlias = true }
            var beat = 0
            var barNo = 1
            while (beat < total) {
                need(boxH + 4f)
                val y0 = y
                val no = barNo
                ops.add { it.drawText("$no", M + numW - 4f, y0 + boxH * 0.65f, numP) }
                for (b in 0 until 4) {
                    for (k in 0 until bb) {
                        val i = beat + b * bb + k - pad
                        val x0 = M + numW + b * (barW + barGap) + k * (beatW + beatGap)
                        val ch = if (i in chords.indices) chords[i] else null
                        val starts = ch != null && ch != "N" && (i == 0 || ch != chords[i - 1])
                        val fill = when {
                            ch == null || ch == "N" -> emptyFill
                            starts -> startFill
                            else -> holdFill
                        }
                        ops.add { c ->
                            c.drawRoundRect(RectF(x0, y0, x0 + beatW, y0 + boxH), 3f, 3f, fill)
                            if (starts) {
                                c.drawLine(x0 + 1f, y0 + 1f, x0 + 1f, y0 + boxH - 1f, edge)
                                SymbolText.draw(c, ch!!.pretty(), x0 + 3.5f, y0 + 10.5f * f, boxChord)
                            }
                        }
                    }
                }
                beat += 4 * bb
                barNo += 4
                y += boxH + 4f
            }
        }
        // ---- sheet music: tablature and piano, 4 bars a row ----
        if (opt.tab || opt.staff) {
            val n = song.beats.size.coerceAtMost(song.chords.size)
            val bb = song.barBeats
            val pad = (bb - song.downbeat % bb) % bb
            val sheetBars = io.github.bmpapad81.akordio.music.Sheet.bars(n, pad, bb, { chords[it] }) {
                Music.transpose(song.shown(it, opt.detailed), transpose)
            }
            val rows = sheetBars.chunked(SheetPdf.BARS_PER_ROW)
            fun section(label: String) {
                need(40f * f)
                y += 12f * f
                val tw = pillP.measureText(label) + 14f
                val ph = 13f * f
                val y0 = y
                ops.add { c ->
                    c.drawRoundRect(RectF(M, y0, M + tw, y0 + ph), ph / 2, ph / 2, pillStroke)
                    c.drawText(label, M + 7f, y0 + ph * 0.73f, pillP)
                }
                y += ph + 6f
            }
            if (opt.tab) {
                val inst = opt.instrument.takeIf { it != Instrument.Piano } ?: Instrument.Guitar
                val strings = inst.tuning.size
                section("ΤΑΜΠΛΑΤΟΥΡΑ · ${inst.label.uppercase()}" + if (capo > 0) " · CAPO $capo" else "")
                val rh = SheetPdf.tabRowHeight(strings)
                for (row in rows) {
                    need(rh + 4f)
                    val y0 = y
                    ops.add { c -> SheetPdf.drawTabRow(c, M, y0, maxW, row, bb, strings) { ch -> Music.voicings(ch, inst, false).firstOrNull() } }
                    y += rh + 4f
                }
            }
            if (opt.staff) {
                section("ΠΛΗΚΤΡΑ")
                val sig = io.github.bmpapad81.akordio.music.Sheet.keySignature(key)
                val voiced = io.github.bmpapad81.akordio.music.Sheet.voice(sheetBars, sig)
                val rh = SheetPdf.pianoRowHeight()
                rows.forEachIndexed { i, row ->
                    need(rh + 4f)
                    val y0 = y
                    ops.add { c -> SheetPdf.drawPianoRow(c, M, y0, maxW, row, bb, sig, i == 0, voiced) }
                    y += rh + 4f
                }
            }
        }
        return pages
    }

    private fun ellipsize(t: String, p: Paint, maxW: Float): String {
        var s = t
        while (s.isNotEmpty() && p.measureText("$s…") > maxW) s = s.dropLast(1)
        return "$s…"
    }

    /** Splits a long line at spaces so each piece fits the page; every chord goes with the piece its index falls in. */
    private fun wrap(row: SheetRow.Line, paint: Paint, maxW: Float): List<Pair<String, List<Pair<Int, String>>>> {
        val text = row.text
        if (paint.measureText(text) <= maxW) return listOf(text to row.chords)
        val out = ArrayList<Pair<String, List<Pair<Int, String>>>>()
        var from = 0
        while (from < text.length) {
            var end = text.length
            while (end > from && paint.measureText(text, from, end) > maxW) {
                val sp = text.lastIndexOf(' ', end - 1)
                end = if (sp > from) sp else end - 1
            }
            if (end <= from) end = minOf(text.length, from + 1)
            val piece = text.substring(from, end)
            val here = row.chords.filter { it.first >= from && (it.first < end || end == text.length) }
                .map { (it.first - from).coerceAtMost(piece.length) to it.second }
            out.add(piece to here)
            from = end
            while (from < text.length && text[from] == ' ') from++
        }
        return out
    }

    private fun drawDiagram(c: Canvas, chord: String, x: Float, y: Float, instrument: Instrument, leftHanded: Boolean) {
        val dark = Color.rgb(0x17, 0x19, 0x1C)
        if (instrument == Instrument.Piano) { drawPiano(c, chord, x, y); return }
        val shape = Music.shape(chord, instrument, leftHanded) ?: return
        val ink = Paint().apply { color = dark; isAntiAlias = true }
        val stroke = Paint().apply { color = Color.rgb(0x4D, 0x53, 0x5A); strokeWidth = 0.9f; style = Paint.Style.STROKE; isAntiAlias = true }
        val inkStroke = Paint().apply { color = dark; strokeWidth = 1f; style = Paint.Style.STROKE; isAntiAlias = true }
        val white = Paint().apply { color = Color.WHITE; textSize = 6.5f; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER; isAntiAlias = true }
        val label = Paint().apply { color = dark; textSize = 10f; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER; isAntiAlias = true }
        val num = Paint().apply { color = LIGHT; textSize = 7f; textAlign = Paint.Align.RIGHT; isAntiAlias = true }
        val n = shape.frets.size
        val sx = if (n >= 6) 8.4f else minOf(12f, 42f / (n - 1))
        val left = x + 9f + (42f - sx * (n - 1)) / 2f; val top = y + 12f; val sy = 12f; val r = 3.6f
        val base = shape.baseFret
        for (i in 0..4) {
            val p = if (i == 0 && base == 1) Paint(stroke).apply { strokeWidth = 2.4f } else stroke
            c.drawLine(left, top + i * sy, left + (n - 1) * sx, top + i * sy, p)
        }
        for (s in 0 until n) c.drawLine(left + s * sx, top, left + s * sx, top + 4 * sy, stroke)
        if (base > 1) c.drawText("$base", left - 2.5f, top + sy * 0.65f, num)
        for (s in 0 until n) {
            val cx = left + s * sx
            when {
                shape.frets[s] == 0 -> c.drawCircle(cx, top - 5f, 2.4f, inkStroke)
                shape.frets[s] < 0 -> {
                    c.drawLine(cx - 2.4f, top - 7.4f, cx + 2.4f, top - 2.6f, inkStroke)
                    c.drawLine(cx - 2.4f, top - 2.6f, cx + 2.4f, top - 7.4f, inkStroke)
                }
            }
        }
        val barre = shape.barreFret()
        val barreStrings = if (barre != null) (0 until n).filter { shape.frets[it] == barre && shape.fingers[it] == 1 } else emptyList()
        if (barre != null && barreStrings.size >= 2) {
            val by = top + (barre - base + 0.5f) * sy
            c.drawRoundRect(RectF(left + barreStrings.min() * sx - r, by - r, left + barreStrings.max() * sx + r, by + r), r, r, ink)
        }
        for (s in 0 until n) {
            val fr = shape.frets[s]
            if (fr <= 0 || (barre != null && s in barreStrings)) continue
            val cx = left + s * sx; val cy = top + (fr - base + 0.5f) * sy
            c.drawCircle(cx, cy, r, ink)
            if (shape.fingers[s] > 0) c.drawText("${shape.fingers[s]}", cx, cy + 2.3f, white)
        }
        SymbolText.draw(c, chord.pretty(), left + (n - 1) / 2f * sx, top + 4 * sy + 13f, label)
    }

    /** One octave and a half of keys with the chord's notes coloured. */
    private fun drawPiano(c: Canvas, chord: String, x: Float, y: Float) {
        val pcs = Music.pitchClasses(chord) ?: return
        val whites = intArrayOf(0, 2, 4, 5, 7, 9, 11)
        val kw = 5.2f; val kh = 34f; val top = y + 10f
        val lit = Paint().apply { color = TEAL; isAntiAlias = true }
        val white = Paint().apply { color = Color.WHITE; isAntiAlias = true }
        val black = Paint().apply { color = Color.rgb(0x17, 0x19, 0x1C); isAntiAlias = true }
        val edge = Paint().apply { color = Color.rgb(0x9A, 0xA0, 0xA8); style = Paint.Style.STROKE; strokeWidth = 0.6f }
        val root = pcs[0]
        fun on(pc: Int, octave: Int): Boolean { val abs = octave * 12 + pc; return pc in pcs && abs >= root && abs < root + 12 }
        for (i in 0 until 10) {
            val pc = whites[i % 7]
            val r = RectF(x + i * kw, top, x + (i + 1) * kw, top + kh)
            c.drawRect(r, if (on(pc, i / 7)) lit else white)
            c.drawRect(r, edge)
        }
        val blacks = listOf(0 to 1, 1 to 3, 3 to 6, 4 to 8, 5 to 10)
        for (oct in 0 until 2) for ((after, pc) in blacks) {
            val idx = oct * 7 + after + 1
            if (idx >= 10) continue
            val bx = x + idx * kw - kw * 0.32f
            c.drawRect(RectF(bx, top, bx + kw * 0.64f, top + kh * 0.6f), if (on(pc, oct)) lit else black)
        }
        val label = Paint().apply { color = Color.rgb(0x17, 0x19, 0x1C); textSize = 10f; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER; isAntiAlias = true }
        SymbolText.draw(c, chord.pretty(), x + 5 * kw, top + kh + 14f, label)
    }
}
