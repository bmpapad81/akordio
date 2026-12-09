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
import io.github.bmpapad81.akordio.music.Music
import java.io.File

/** What goes on the sheet; chosen in the preview. */
data class PdfOptions(
    val lyrics: Boolean = true,
    val diagrams: Boolean = true,
    /** Bars instead of the lyrics. */
    val bars: Boolean = false,
    val paper: Paper = Paper.A4,
    val textSize: TextSize = TextSize.Normal,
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

    fun create(context: Context, song: SavedSong, transpose: Int, lyrics: Lyrics?, opt: PdfOptions): File {
        val pages = layout(song, transpose, lyrics, opt)
        val doc = PdfDocument()
        val w = opt.paper.width; val h = opt.paper.height
        val footer = Paint().apply { color = LIGHT; textSize = 8f; isAntiAlias = true }
        val usedLyrics = lyrics != null && opt.lyrics && !opt.bars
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

    private fun layout(song: SavedSong, transpose: Int, lyrics: Lyrics?, opt: PdfOptions): List<List<(Canvas) -> Unit>> {
        val f = opt.textSize.scale
        val w = opt.paper.width.toFloat(); val h = opt.paper.height.toFloat()
        val bottom = h - M - 8f
        val chords = song.chords.map { Music.transpose(it, transpose) }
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
        val capo = Music.capoFor(transpose)
        val chips = listOfNotNull(
            "Τόνος: ${Music.keyNameGreek(key)}" + if (transpose != 0) " (${if (transpose > 0) "+" else ""}$transpose)" else "",
            "%.0f BPM".format(song.bpm),
            if (transpose != 0 && capo != null) "ή capo ${capo}ο τάστο με τα αρχικά σχήματα" else "Capo: —",
        )
        var cx = M
        val chipH = 15f * f
        for (t in chips) {
            val tw = chipP.measureText(t) + 12f
            val x0 = cx; val y0 = y
            ops.add { c ->
                c.drawRoundRect(RectF(x0, y0, x0 + tw, y0 + chipH), 4f, 4f, chipBg)
                c.drawText(t, x0 + 6f, y0 + chipH * 0.72f, chipP)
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
                    ops.add { drawDiagram(it, ch, x, rowY) }
                }
                y += dh
            }
            val ry2 = y
            ops.add { it.drawLine(M, ry2, w - M, ry2, rule) }
            y += 10f
        }

        // ---- body ----
        val maxW = w - 2 * M
        if (lyrics != null && opt.lyrics && !opt.bars) {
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
                        for (ch in row.chords) {
                            val tw = chordP.measureText(ch)
                            if (x + tw > w - M) { x = M + 16f; y += 14f * f; need(14f * f) }
                            val xx = x; val yy = y
                            ops.add { it.drawText(ch, xx, yy, chordP) }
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
                                for ((at, ch) in here) {
                                    val x = maxOf(M + words.measureText(text, 0, at.coerceIn(0, text.length)), minX)
                                    ops.add { it.drawText(ch, x, yy, chordP) }
                                    minX = x + chordP.measureText(ch) + 5f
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
        } else {
            // bars: 4 per row, 4 beats per bar
            val pad = (4 - song.downbeat % 4) % 4
            val total = pad + chords.size
            val barW = maxW / 4f
            val rowH = 26f * f
            val bigChord = Paint(chordP).apply { textSize = 12.5f * f }
            y += 4f
            var beat = 0
            while (beat < total) {
                need(rowH)
                val y0 = y
                for (b in 0 until 4) {
                    val x0 = M + b * barW
                    ops.add { it.drawRect(RectF(x0, y0, x0 + barW, y0 + rowH), barLine) }
                    for (k in 0 until 4) {
                        val i = beat + b * 4 + k - pad
                        if (i < 0 || i >= chords.size) continue
                        val ch = chords[i]
                        val change = i == 0 || ch != chords[i - 1]
                        val x = x0 + 6f + k * (barW - 8f) / 4f
                        val by = y0 + rowH * 0.66f
                        if (change && ch != "N") ops.add { it.drawText(ch, x, by, bigChord) }
                        else ops.add { it.drawText("·", x, by, dotP) }
                    }
                }
                beat += 16
                y += rowH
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

    private fun drawDiagram(c: Canvas, chord: String, x: Float, y: Float) {
        val shape = Music.shape(chord) ?: return
        val dark = Color.rgb(0x17, 0x19, 0x1C)
        val ink = Paint().apply { color = dark; isAntiAlias = true }
        val stroke = Paint().apply { color = Color.rgb(0x4D, 0x53, 0x5A); strokeWidth = 0.9f; style = Paint.Style.STROKE; isAntiAlias = true }
        val inkStroke = Paint().apply { color = dark; strokeWidth = 1f; style = Paint.Style.STROKE; isAntiAlias = true }
        val white = Paint().apply { color = Color.WHITE; textSize = 6.5f; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER; isAntiAlias = true }
        val label = Paint().apply { color = dark; textSize = 10f; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER; isAntiAlias = true }
        val num = Paint().apply { color = LIGHT; textSize = 7f; textAlign = Paint.Align.RIGHT; isAntiAlias = true }
        val left = x + 9f; val top = y + 12f; val sx = 8.4f; val sy = 12f; val r = 3.6f
        val base = shape.baseFret
        for (i in 0..4) {
            val p = if (i == 0 && base == 1) Paint(stroke).apply { strokeWidth = 2.4f } else stroke
            c.drawLine(left, top + i * sy, left + 5 * sx, top + i * sy, p)
        }
        for (s in 0 until 6) c.drawLine(left + s * sx, top, left + s * sx, top + 4 * sy, stroke)
        if (base > 1) c.drawText("$base", left - 2.5f, top + sy * 0.65f, num)
        for (s in 0 until 6) {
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
        val barreStrings = if (barre != null) (0 until 6).filter { shape.frets[it] == barre && shape.fingers[it] == 1 } else emptyList()
        if (barre != null && barreStrings.size >= 2) {
            val by = top + (barre - base + 0.5f) * sy
            c.drawRoundRect(RectF(left + barreStrings.min() * sx - r, by - r, left + barreStrings.max() * sx + r, by + r), r, r, ink)
        }
        for (s in 0 until 6) {
            val fr = shape.frets[s]
            if (fr <= 0 || (barre != null && s in barreStrings)) continue
            val cx = left + s * sx; val cy = top + (fr - base + 0.5f) * sy
            c.drawCircle(cx, cy, r, ink)
            if (shape.fingers[s] > 0) c.drawText("${shape.fingers[s]}", cx, cy + 2.3f, white)
        }
        c.drawText(chord, left + 2.5f * sx, top + 4 * sy + 13f, label)
    }
}
