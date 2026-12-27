package io.github.bmpapad81.akordio.data

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path

/**
 * Writes text with ♭ and ♯ on a canvas (the PDF). The symbols are drawn here as lines, in the weight
 * of the letters next to them: the phone's own symbol font makes them thin and small beside bold
 * chord names, and a phone without such a font would show empty boxes.
 */
object SymbolText {
    private const val FLAT = '♭'
    private const val SHARP = '♯'

    /** False: use the phone's font where it has the symbols (kept to compare the two). */
    var alwaysDrawn = true

    private fun drawn(s: String, p: Paint): Boolean =
        (s.indexOf(FLAT) >= 0 || s.indexOf(SHARP) >= 0) && (alwaysDrawn || !(p.hasGlyph("♭") && p.hasGlyph("♯")))

    private fun advance(p: Paint) = p.textSize * 0.5f

    fun width(s: String, p: Paint): Float {
        if (!drawn(s, p)) return p.measureText(s)
        var w = 0f
        for (part in parts(s)) w += if (part == "♭" || part == "♯") advance(p) else p.measureText(part)
        return w
    }

    fun draw(c: Canvas, s: String, x: Float, y: Float, p: Paint) {
        if (!drawn(s, p)) { c.drawText(s, x, y, p); return }
        val w = width(s, p)
        var cx = when (p.textAlign) {
            Paint.Align.CENTER -> x - w / 2
            Paint.Align.RIGHT -> x - w
            else -> x
        }
        val align = p.textAlign
        p.textAlign = Paint.Align.LEFT
        for (part in parts(s)) {
            when (part) {
                "♭" -> { flat(c, cx, y, p); cx += advance(p) }
                "♯" -> { sharp(c, cx, y, p); cx += advance(p) }
                else -> { c.drawText(part, cx, y, p); cx += p.measureText(part) }
            }
        }
        p.textAlign = align
    }

    private fun parts(s: String): List<String> {
        val out = mutableListOf<String>()
        val run = StringBuilder()
        for (ch in s) {
            if (ch == FLAT || ch == SHARP) {
                if (run.isNotEmpty()) { out.add(run.toString()); run.clear() }
                out.add(ch.toString())
            } else run.append(ch)
        }
        if (run.isNotEmpty()) out.add(run.toString())
        return out
    }

    private fun pen(p: Paint, weight: Float) = Paint(p).apply {
        style = Paint.Style.STROKE
        strokeWidth = p.textSize * weight * (if (p.typeface?.isBold == true) 1.25f else 1f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private fun flat(c: Canvas, x: Float, y: Float, p: Paint) {
        val t = p.textSize
        val pen = pen(p, 0.075f)
        val x0 = x + t * 0.13f
        c.drawLine(x0, y - t * 0.78f, x0, y, pen)
        c.drawPath(Path().apply {
            moveTo(x0, y - t * 0.3f)
            cubicTo(x0 + t * 0.36f, y - t * 0.5f, x0 + t * 0.4f, y - t * 0.12f, x0, y)
        }, pen)
    }

    private fun sharp(c: Canvas, x: Float, y: Float, p: Paint) {
        val t = p.textSize
        val thin = pen(p, 0.06f)
        val thick = pen(p, 0.1f)
        c.drawLine(x + t * 0.18f, y - t * 0.74f, x + t * 0.18f, y + t * 0.06f, thin)
        c.drawLine(x + t * 0.32f, y - t * 0.8f, x + t * 0.32f, y, thin)
        c.drawLine(x + t * 0.06f, y - t * 0.22f, x + t * 0.44f, y - t * 0.31f, thick)
        c.drawLine(x + t * 0.06f, y - t * 0.48f, x + t * 0.44f, y - t * 0.57f, thick)
    }
}
