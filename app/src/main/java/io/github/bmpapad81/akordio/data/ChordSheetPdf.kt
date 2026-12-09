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

/**
 * Makes an A4 chord sheet and opens the share menu. With lyrics: the words with the chords over them;
 * without: bars with chords. The diagrams of every chord used come at the end.
 */
object ChordSheetPdf {
    private const val W = 595
    private const val H = 842
    private const val M = 40f
    private val TEAL = Color.rgb(0x0F, 0x76, 0x6E)

    fun share(context: Context, song: SavedSong, transpose: Int, lyrics: Lyrics? = null) {
        val file = create(context, song, transpose, lyrics)
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, song.title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Φύλλο συγχορδιών").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun create(context: Context, song: SavedSong, transpose: Int, lyrics: Lyrics? = null): File {
        val chords = song.chords.map { Music.transpose(it, transpose) }
        val key = Music.transpose(song.key, transpose)
        val doc = PdfDocument()
        var pageNo = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
        var c: Canvas = page.canvas

        val title = Paint().apply { color = Color.BLACK; textSize = 20f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true }
        val small = Paint().apply { color = Color.DKGRAY; textSize = 10f; isAntiAlias = true }
        val chordP = Paint().apply { color = Color.BLACK; textSize = 12f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true }
        val dot = Paint().apply { color = Color.LTGRAY; textSize = 12f; isAntiAlias = true }
        val line = Paint().apply { color = Color.GRAY; strokeWidth = 0.8f; style = Paint.Style.STROKE; isAntiAlias = true }

        var y = M + 10f
        c.drawText(song.title.take(60), M, y, title)
        y += 18f
        val capo = Music.capoFor(transpose)
        val info = listOfNotNull(
            song.artist.takeIf { it.isNotBlank() },
            Music.keyNameGreek(key),
            "%.0f BPM".format(song.bpm),
            if (transpose != 0) "τόνος ${if (transpose > 0) "+" else ""}$transpose" else null,
            capo?.let { "ή capo ${it}ο με τα αρχικά σχήματα" }.takeIf { transpose != 0 },
        ).joinToString("  ·  ")
        c.drawText(info, M, y, small)
        y += 22f

        fun newPage() {
            doc.finishPage(page)
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
            c = page.canvas
            y = M
        }

        if (lyrics != null) {
            val words = Paint().apply { color = Color.BLACK; textSize = 11.5f; isAntiAlias = true }
            val chordT = Paint().apply { color = TEAL; textSize = 11f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true }
            val label = Paint().apply { color = TEAL; textSize = 9.5f; isAntiAlias = true }
            val maxW = W - 2 * M
            val rows = LyricsLayout.rows(chords, song.beats, lyrics)
            for (row in rows) {
                when (row) {
                    is SheetRow.Gap -> { y += 8f }
                    is SheetRow.Chords -> {
                        var x = M
                        if (y + 18f > H - M - 14f) newPage()
                        y += 13f
                        row.label?.let { c.drawText("$it:", x, y, label); x += label.measureText("$it:") + 8f }
                        for (ch in row.chords) {
                            val w = chordT.measureText(ch)
                            if (x + w > W - M) { x = M + 20f; y += 15f; if (y > H - M - 14f) { newPage(); y += 13f } }
                            c.drawText(ch, x, y, chordT)
                            x += w + 14f
                        }
                        y += 6f
                    }
                    is SheetRow.Line -> {
                        for ((text, chordsHere) in wrap(row, words, maxW)) {
                            val h = if (chordsHere.isEmpty()) 16f else 29f
                            if (y + h > H - M - 14f) newPage()
                            if (chordsHere.isNotEmpty()) {
                                var minX = M
                                for ((at, ch) in chordsHere) {
                                    val x = maxOf(M + words.measureText(text, 0, at.coerceIn(0, text.length)), minX)
                                    c.drawText(ch, x, y + 11f, chordT)
                                    minX = x + chordT.measureText(ch) + 5f
                                }
                                y += 13f
                            }
                            c.drawText(text, M, y + 12f, words)
                            y += 16f
                        }
                    }
                }
            }
        } else {
            // bars: 4 per row, 4 beats per bar
            val pad = (4 - song.downbeat % 4) % 4
            val total = pad + chords.size
            val barW = (W - 2 * M) / 4f
            val rowH = 24f
            var beat = 0
            while (beat < total) {
                if (y + rowH > H - M) newPage()
                for (b in 0 until 4) {
                    val x0 = M + b * barW
                    c.drawRect(RectF(x0, y, x0 + barW, y + rowH), line)
                    for (k in 0 until 4) {
                        val i = beat + b * 4 + k - pad
                        if (i < 0 || i >= chords.size) continue
                        val ch = chords[i]
                        val change = i == 0 || ch != chords[i - 1]
                        val x = x0 + 6f + k * (barW - 8f) / 4f
                        if (change && ch != "N") c.drawText(ch, x, y + 16f, chordP) else c.drawText("·", x, y + 16f, dot)
                    }
                }
                beat += 16
                y += rowH
            }

        }

        // diagrams of every chord used
        val used = chords.filter { it != "N" }.distinct()
        y += 24f
        if (y + 110f > H - M) {
            doc.finishPage(page); pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create()); c = page.canvas; y = M
        }
        var x = M
        for (ch in used) {
            if (x + 80f > W - M) { x = M; y += 120f }
            if (y + 110f > H - M) {
                doc.finishPage(page); pageNo++
                page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create()); c = page.canvas; y = M
            }
            drawDiagram(c, ch, x, y)
            x += 90f
        }
        lyrics?.let { l ->
            val note = "Στίχοι: ${l.source}" + if (!l.synced) " · θέσεις συγχορδιών κατά προσέγγιση" else ""
            c.drawText(note, M, H - 32f, small)
        }
        c.drawText("Akordio · github.com/bmpapad81/akordio", M, H - 20f, small)
        doc.finishPage(page)

        val dir = File(context.cacheDir, "pdf").apply { mkdirs() }
        val safe = song.title.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().take(40).ifEmpty { "Akordio" }
        val out = File(dir, "$safe.pdf")
        out.outputStream().use { doc.writeTo(it) }
        doc.close()
        return out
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
            val chordsHere = row.chords.filter { it.first >= from && (it.first < end || end == text.length) }
                .map { (it.first - from).coerceAtMost(piece.length) to it.second }
            out.add(piece to chordsHere)
            from = end
            while (from < text.length && text[from] == ' ') from++
        }
        return out
    }

    private fun drawDiagram(c: Canvas, chord: String, x: Float, y: Float) {
        val shape = Music.shape(chord) ?: return
        val ink = Paint().apply { color = Color.BLACK; isAntiAlias = true }
        val stroke = Paint().apply { color = Color.BLACK; strokeWidth = 1f; style = Paint.Style.STROKE; isAntiAlias = true }
        val white = Paint().apply { color = Color.WHITE; textSize = 7f; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER; isAntiAlias = true }
        val label = Paint().apply { color = Color.BLACK; textSize = 12f; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER; isAntiAlias = true }
        val num = Paint().apply { color = Color.DKGRAY; textSize = 8f; textAlign = Paint.Align.RIGHT; isAntiAlias = true }
        val left = x + 12f; val top = y + 14f; val sx = 11f; val sy = 15f; val r = 4.5f
        val base = shape.baseFret
        for (i in 0..4) {
            val p = if (i == 0 && base == 1) Paint(stroke).apply { strokeWidth = 2.5f } else stroke
            c.drawLine(left, top + i * sy, left + 5 * sx, top + i * sy, p)
        }
        for (s in 0 until 6) c.drawLine(left + s * sx, top, left + s * sx, top + 4 * sy, stroke)
        c.drawText("$base", left - 3f, top + sy * 0.65f, num)
        for (s in 0 until 6) {
            val cx = left + s * sx
            when {
                shape.frets[s] == 0 -> c.drawCircle(cx, top - 6f, 3f, stroke)
                shape.frets[s] < 0 -> {
                    c.drawLine(cx - 3f, top - 9f, cx + 3f, top - 3f, stroke)
                    c.drawLine(cx - 3f, top - 3f, cx + 3f, top - 9f, stroke)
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
            val f = shape.frets[s]
            if (f <= 0 || (barre != null && s in barreStrings)) continue
            val cx = left + s * sx; val cy = top + (f - base + 0.5f) * sy
            c.drawCircle(cx, cy, r, ink)
            if (shape.fingers[s] > 0) c.drawText("${shape.fingers[s]}", cx, cy + 2.5f, white)
        }
        c.drawText(chord, left + 2.5f * sx, top + 4 * sy + 16f, label)
    }
}
