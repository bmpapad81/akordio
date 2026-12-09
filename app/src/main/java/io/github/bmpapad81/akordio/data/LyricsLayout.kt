package io.github.bmpapad81.akordio.data

/** A row of the chord sheet when it has lyrics. */
sealed interface SheetRow {
    /** A sung line with chords above it; each chord sits over the character at its index. */
    class Line(val text: String, val chords: List<Pair<Int, String>>) : SheetRow
    /** Chords with no words: intro, instrumental parts, ending. */
    class Chords(val label: String?, val chords: List<String>) : SheetRow
    data object Gap : SheetRow
    /** Start of a verse or chorus. */
    class Section(val label: String) : SheetRow
}

/** Puts the chords of the song over the words of the lyrics, using the time of every beat. */
object LyricsLayout {
    private const val MAX_LINE_SECONDS = 8f
    private const val EARLY = 0.35f

    private class Change(val time: Float, val chord: String)

    fun rows(chords: List<String>, beats: List<Float>, lyrics: Lyrics): List<SheetRow> {
        val n = minOf(chords.size, beats.size)
        if (n == 0) return lyrics.lines.map { if (it.text.isEmpty()) SheetRow.Gap else SheetRow.Line(it.text, emptyList()) }
        val changes = ArrayList<Change>()
        for (i in 0 until n) if (i == 0 || chords[i] != chords[i - 1]) changes.add(Change(beats[i], chords[i]))
        val songEnd = beats[n - 1] + 1f

        val lines = timed(lyrics, changes, songEnd)
        val out = ArrayList<SheetRow>()
        if (lines.isEmpty()) return out

        fun chordsBetween(a: Float, b: Float) = changes.filter { it.time >= a && it.time < b && it.chord != "N" }.map { it.chord }
        fun activeAt(t: Float): String? = changes.lastOrNull { it.time <= t }?.chord?.takeIf { it != "N" }

        val labels = sectionLabels(lines, lyrics.synced)
        val firstStart = lines.first().first
        intro(chordsBetween(0f, firstStart - EARLY))?.let { out.add(SheetRow.Chords("Εισαγωγή", it)); out.add(SheetRow.Gap) }

        for ((idx, pair) in lines.withIndex()) {
            val (start, text) = pair
            val next = lines.getOrNull(idx + 1)?.first ?: songEnd
            if (text.isEmpty()) {
                if (out.lastOrNull() !is SheetRow.Gap) out.add(SheetRow.Gap)
                val inst = dedupe(chordsBetween(start - EARLY, next - EARLY))
                if (inst.size >= 2) { out.add(SheetRow.Chords("Οργανικό", inst)); out.add(SheetRow.Gap) }
                continue
            }
            labels[idx]?.let { if (out.lastOrNull() is SheetRow.Gap) out.removeAt(out.size - 1); out.add(SheetRow.Section(it)) }
            val span = minOf(next - start, MAX_LINE_SECONDS).coerceAtLeast(1f)
            val placed = ArrayList<Pair<Int, String>>()
            val first = changes.firstOrNull { it.time >= start - EARLY && it.time < start + EARLY }
            (first?.chord?.takeIf { it != "N" } ?: activeAt(start))?.let { placed.add(0 to it) }
            for (c in changes) {
                if (c.time < start + EARLY || c.time >= start + span - EARLY / 2 || c.chord == "N") continue
                var at = wordStart(text, ((c.time - start) / span * text.length).toInt())
                val prev = placed.lastOrNull()?.first ?: -1
                if (at <= prev) at = minOf(text.length, prev + 1)
                if (placed.lastOrNull()?.second != c.chord) placed.add(at to c.chord)
            }
            out.add(SheetRow.Line(text, placed))
            val tail = dedupe(chordsBetween(start + span - EARLY / 2, next - EARLY))
            if (tail.size >= 2 || (tail.isNotEmpty() && next - start - span > 6f)) {
                out.add(SheetRow.Chords(if (next - start - span > 10f) "Οργανικό" else null, tail))
            }
        }
        // what follows the last line is already in the last line's tail; label it as the ending
        val last = out.lastOrNull()
        if (last is SheetRow.Chords && last.label == "Οργανικό" && lines.last().first + MAX_LINE_SECONDS < songEnd - 2f) {
            out[out.size - 1] = SheetRow.Chords("Τέλος", last.chords)
        }
        return out
    }

    /**
     * Splits the lines into blocks (at empty lines, or long pauses in timed lyrics) and names them:
     * a block whose opening line comes back later is the chorus, the rest are verses.
     * Returns the label for the first line of each block; nothing when the song is one block.
     */
    private fun sectionLabels(lines: List<Pair<Float, String>>, synced: Boolean): Map<Int, String> {
        val blocks = ArrayList<MutableList<Int>>()
        var current: MutableList<Int>? = null
        var prevStart = -100f
        for ((i, l) in lines.withIndex()) {
            if (l.second.isEmpty()) { current = null; continue }
            if (current == null || (synced && l.first - prevStart > 12f)) {
                current = ArrayList(); blocks.add(current)
            }
            current.add(i)
            prevStart = l.first
        }
        if (blocks.size < 2) return emptyMap()
        fun key(i: Int) = lines[i].second.lowercase().replace(Regex("[^\\p{L}\\p{N} ]"), "").trim()
        val counts = blocks.groupingBy { key(it.first()) }.eachCount()
        return blocks.associate { b -> b.first() to if ((counts[key(b.first())] ?: 0) > 1) "Ρεφρέν" else "Κουπλέ" }
    }

    /** Pairs of (start time, text). Lyrics without timing are spread evenly over the part of the song that has chords. */
    private fun timed(lyrics: Lyrics, changes: List<Change>, songEnd: Float): List<Pair<Float, String>> {
        if (lyrics.synced) {
            return lyrics.lines.filter { it.time != null }.map { it.time!! to it.text }
                .dropWhile { it.second.isEmpty() }
        }
        val sung = lyrics.lines
        val from = changes.firstOrNull { it.chord != "N" }?.time ?: 0f
        val to = changes.lastOrNull { it.chord != "N" }?.let { maxOf(it.time + 2f, songEnd - 1f) } ?: songEnd
        val step = (to - from) / sung.size.coerceAtLeast(1)
        return sung.mapIndexed { i, l -> (from + i * step) to l.text }
    }

    private fun intro(chords: List<String>): List<String>? {
        val d = dedupe(chords)
        return d.takeIf { it.isNotEmpty() }
    }

    /** Drops consecutive repeats and shortens long runs to one pass of a repeating pattern. */
    private fun dedupe(list: List<String>): List<String> {
        val out = ArrayList<String>()
        for (c in list) if (out.lastOrNull() != c) out.add(c)
        for (p in 2..4) {
            if (out.size >= p * 2 && out.indices.all { out[it] == out[it % p] }) return out.subList(0, p) + listOf("×${out.size / p}")
        }
        return if (out.size > 16) out.subList(0, 16) + "…" else out
    }

    /** Moves an index to the start of the word it falls in (or the next word if closer). */
    private fun wordStart(text: String, index: Int): Int {
        if (text.isEmpty()) return 0
        val i = index.coerceIn(0, text.length - 1)
        var back = i
        while (back > 0 && text[back - 1] != ' ') back--
        var fwd = i
        while (fwd < text.length && text[fwd] != ' ') fwd++
        if (fwd < text.length) fwd++
        return if (fwd < text.length && fwd - i < i - back) fwd else back
    }
}
