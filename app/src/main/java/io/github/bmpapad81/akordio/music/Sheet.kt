package io.github.bmpapad81.akordio.music

/** One chord in a bar of the sheet: it starts on beat [pos] of the bar and lasts [len] beats. */
data class SheetChord(
    /** Index of its first beat in the song. */
    val beat: Int,
    val pos: Int,
    val len: Int,
    /** The name shown (and the shape played) with the capo. */
    val chord: String,
    /** The chord as it sounds, for the piano. */
    val sounding: String,
)

/** A bar of the sheet: [firstBeat] is the song index of its first beat (negative before the song starts). */
data class SheetBar(val index: Int, val firstBeat: Int, val chords: List<SheetChord>)

/** A note on the staff: its letter (C = 0 … B = 6), alteration (−1 flat, +1 sharp) and MIDI number. */
data class StaffNote(val letter: Int, val alter: Int, val midi: Int) {
    /** Diatonic step: C4 = 28, D4 = 29 … one per line or space. */
    val step: Int get() = ((midi - alter) / 12 - 1) * 7 + letter
}

object Sheet {
    private val LETTER_PC = intArrayOf(0, 2, 4, 5, 7, 9, 11)

    /** Splits the beats into bars, a chord per run of beats with the same chord. */
    fun bars(
        n: Int, pad: Int, barBeats: Int,
        chordAt: (Int) -> String, soundAt: (Int) -> String,
    ): List<SheetBar> {
        if (n <= 0) return emptyList()
        val count = (pad + n + barBeats - 1) / barBeats
        return List(count) { r ->
            val first = r * barBeats - pad
            val chords = ArrayList<SheetChord>()
            var c = 0
            while (c < barBeats) {
                val i = first + c
                if (i !in 0 until n) { c++; continue }
                val name = chordAt(i)
                var len = 1
                while (c + len < barBeats && first + c + len in 0 until n && chordAt(first + c + len) == name) len++
                if (name != "N") chords += SheetChord(i, c, len, name, soundAt(i))
                c += len
            }
            SheetBar(r, first, chords)
        }
    }

    /** Sharps (+) or flats (−) in the key signature of [key] ("D", "F#m"…). */
    fun keySignature(key: String): Int {
        val (root, q) = Music.parse(key) ?: return 0
        val major = if (q == "m") (root + 3) % 12 else root
        return intArrayOf(0, -5, 2, -3, 4, -1, 6, 1, -4, 3, -2, 5)[major]
    }

    /** Alteration of each letter (C … B) in the key signature. */
    fun keyAlters(sig: Int): IntArray {
        val a = IntArray(7)
        // order of sharps F C G D A E B, of flats B E A D G C F
        val sharps = intArrayOf(3, 0, 4, 1, 5, 2, 6)
        if (sig > 0) for (k in 0 until sig) a[sharps[k]] = 1
        if (sig < 0) for (k in 0 until -sig) a[sharps[6 - k]] = -1
        return a
    }

    /** The letter and alteration for pitch class [pc]: the key's own note if it has one, else by the key's side. */
    fun spell(pc: Int, sig: Int): Pair<Int, Int> {
        val alters = keyAlters(sig)
        for (l in 0..6) if ((LETTER_PC[l] + alters[l] + 12) % 12 == pc) return l to alters[l]
        for (l in 0..6) if (LETTER_PC[l] == pc) return l to 0
        return if (sig < 0) ((LETTER_PC.indexOfFirst { it == (pc + 1) % 12 }) to -1)
        else ((LETTER_PC.indexOfFirst { it == (pc + 11) % 12 }) to 1)
    }

    /** The chord's notes spelled as letters (the third a third above the root, and so on). */
    fun spellChord(chord: String, sig: Int): List<Pair<Int, Int>>? {
        val (root, q) = Music.parse(chord) ?: return null
        val steps = Music.intervals(chord) ?: return null
        val (rl, _) = spell(root, sig)
        return steps.map { st ->
            val off = when (st) {
                0 -> 0
                1, 2 -> 1
                3, 4 -> 2
                5 -> 3
                6 -> if (q.contains("dim") || q.contains("b5")) 4 else 3
                7, 8 -> 4
                9 -> if (q == "dim7") 6 else 5
                else -> 6
            }
            val l = (rl + off) % 7
            val pc = (root + st) % 12
            var alter = pc - LETTER_PC[l]
            while (alter > 6) alter -= 12
            while (alter < -6) alter += 12
            l to alter
        }
    }

    private fun note(letter: Int, alter: Int, octave: Int) = StaffNote(letter, alter, (octave + 1) * 12 + LETTER_PC[letter] + alter)

    /**
     * Right hand: the chord's notes in close position around middle C, the inversion closest to
     * [previous] (so the hand moves little from chord to chord).
     */
    fun rightHand(chord: String, sig: Int, previous: List<StaffNote>?): List<StaffNote> {
        val spelled = spellChord(chord, sig) ?: return emptyList()
        val target = previous?.let { pr -> pr.sumOf { it.midi }.toFloat() / pr.size } ?: 66f
        var best: List<StaffNote> = emptyList()
        var bestCost = Float.MAX_VALUE
        for (inv in spelled.indices) {
            val order = spelled.drop(inv) + spelled.take(inv)
            for (oct in 3..5) {
                val notes = ArrayList<StaffNote>()
                var o = oct
                for ((k, la) in order.withIndex()) {
                    var nt = note(la.first, la.second, o)
                    if (k > 0) while (nt.midi <= notes.last().midi) { o++; nt = note(la.first, la.second, o) }
                    notes += nt
                }
                if (notes.first().midi < 57 || notes.last().midi > 81) continue
                val mean = notes.sumOf { it.midi }.toFloat() / notes.size
                val cost = kotlin.math.abs(mean - target) + kotlin.math.abs(mean - 67f) * 0.25f
                if (cost < bestCost) { bestCost = cost; best = notes }
            }
        }
        return best
    }

    /** The notes of one chord for the piano: right hand and left hand. */
    class PianoChord(val right: List<StaffNote>, val left: StaffNote?)

    /** Piano notes for every chord of the sheet, keyed by its first beat; the right hand moves as little as it can. */
    fun voice(bars: List<SheetBar>, sig: Int): Map<Int, PianoChord> {
        val m = HashMap<Int, PianoChord>()
        var prev: List<StaffNote>? = null
        for (b in bars) for (c in b.chords) {
            val r = rightHand(c.sounding, sig, prev)
            if (r.isNotEmpty()) prev = r
            m[c.beat] = PianoChord(r, leftHand(c.sounding, sig))
        }
        return m
    }

    /** Left hand: the root, low, around the C below middle C. */
    fun leftHand(chord: String, sig: Int): StaffNote? {
        val (root, _) = Music.parse(chord) ?: return null
        val (l, a) = spell(root, sig)
        return listOf(2, 3).map { note(l, a, it) }.minByOrNull { kotlin.math.abs(it.midi - 46) }
    }
}
