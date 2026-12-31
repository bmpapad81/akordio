package io.github.bmpapad81.akordio.music

/** A chord shape on a string instrument: frets per string, lowest string first; -1 = muted, 0 = open. */
class ChordShape(
    val frets: IntArray,
    /** Finger per string: 1 index, 2 middle, 3 ring, 4 little, 0 none. */
    val fingers: IntArray,
) {
    /** First fret shown in the diagram (1 for open chords). */
    val baseFret: Int
        get() {
            val pressed = frets.filter { it > 0 }
            if (pressed.isEmpty()) return 1
            return if (pressed.max() <= 4) 1 else pressed.min()
        }

    /** Where the chord is played, in Greek, e.g. "Μπαρέ στο 1ο τάστο" or "Τάστα 1–3". */
    val positionText: String
        get() {
            val pressed = frets.filter { it > 0 }
            if (pressed.isEmpty()) return "Μόνο ανοιχτές χορδές"
            val barre = barreFret()
            if (barre != null) return "Μπαρέ στο ${barre}ο τάστο"
            val lo = pressed.min(); val hi = pressed.max()
            return if (lo == hi) "Τάστο $lo" else "Τάστα $lo–$hi"
        }

    /** Fret of a barre (finger 1 on 2+ strings at the lowest pressed fret), or null. */
    fun barreFret(): Int? {
        val pressed = frets.filter { it > 0 }
        if (pressed.isEmpty()) return null
        val lo = pressed.min()
        val count = frets.indices.count { frets[it] == lo && fingers[it] == 1 }
        return if (count >= 2) lo else null
    }
}

/** Instruments the chord diagrams can be drawn for. Tunings are MIDI notes, lowest string first. */
enum class Instrument(val label: String, val short: String, val tuning: IntArray, val stringNames: List<String>) {
    Guitar("Κιθάρα", "Κιθάρα", intArrayOf(40, 45, 50, 55, 59, 64), listOf("E", "A", "D", "G", "B", "e")),
    Ukulele("Ουκουλέλε", "Ουκουλέλε", intArrayOf(67, 60, 64, 69), listOf("G", "C", "E", "A")),
    Bouzouki4("Μπουζούκι 4χορδο", "4χορδο", intArrayOf(48, 53, 57, 62), listOf("C", "F", "A", "D")),
    Bouzouki3("Μπουζούκι 3χορδο", "3χορδο", intArrayOf(50, 57, 62), listOf("D", "A", "D")),
    Piano("Πιάνο", "Πιάνο", intArrayOf(), emptyList()),
}

object Music {
    val NAMES = listOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")
    private val GREEK = listOf("Ντο", "Ντο♯", "Ρε", "Μι♭", "Μι", "Φα", "Φα♯", "Σολ", "Λα♭", "Λα", "Σι♭", "Σι")
    private val ALIASES = mapOf("Db" to 1, "D#" to 3, "Gb" to 6, "G#" to 8, "A#" to 10)

    /** Splits "F#m" into (6, "m"). Returns null for "N" or unknown names. */
    fun parse(chord: String): Pair<Int, String>? {
        if (chord.isEmpty() || chord == "N") return null
        val root = if (chord.length > 1 && (chord[1] == '#' || chord[1] == 'b')) chord.substring(0, 2) else chord.substring(0, 1)
        val idx = NAMES.indexOf(root).takeIf { it >= 0 } ?: ALIASES[root] ?: return null
        return idx to chord.substring(root.length)
    }

    fun transpose(chord: String, semitones: Int): String {
        val (root, quality) = parse(chord) ?: return chord
        return NAMES[((root + semitones) % 12 + 12) % 12] + quality
    }

    /** "Am" -> "Λα ελάσσονα", "C" -> "Ντο μείζονα". */
    fun keyNameGreek(key: String): String {
        val (root, q) = parse(key) ?: return key
        return GREEK[root] + if (q == "m") " ελάσσονα" else " μείζονα"
    }

    /** True if the chord is one of the six common diatonic triads of the key. */
    fun isDiatonic(chord: String, key: String): Boolean {
        val (kRoot, kq) = parse(key) ?: return false
        val (cRoot, cq) = parse(chord) ?: return false
        val tonic = if (kq == "m") (kRoot + 3) % 12 else kRoot // relative major
        val interval = ((cRoot - tonic) % 12 + 12) % 12
        return when (cq) {
            "" -> interval == 0 || interval == 5 || interval == 7
            "m" -> interval == 2 || interval == 4 || interval == 9
            else -> false
        }
    }

    /** Chooses between a major key and its relative minor by which tonic chord appears more. */
    fun relativeTieBreak(key: String, chords: List<String>): String {
        val (root, q) = parse(key) ?: return key
        val major = if (q == "m") NAMES[(root + 3) % 12] else NAMES[root]
        val minor = if (q == "m") NAMES[root] + "m" else NAMES[(root + 9) % 12] + "m"
        val nMaj = chords.count { it == major }
        val nMin = chords.count { it == minor }
        if (nMaj == 0 && nMin == 0) return key
        // also weigh the first and last chord, where songs usually rest on the tonic
        val first = chords.firstOrNull { it != "N" }
        val last = chords.lastOrNull { it != "N" }
        val bonusMaj = listOf(first, last).count { it == major } * 4
        val bonusMin = listOf(first, last).count { it == minor } * 4
        return if (nMin + bonusMin > nMaj + bonusMaj) minor else major
    }

    /** Capo fret that lets you play the original shapes in a key raised by [semitones], or null. */
    fun capoFor(semitones: Int): Int? {
        val s = ((semitones % 12) + 12) % 12
        return if (s in 1..7) s else null
    }

    /**
     * Guitar shape: the classic hand-made ones, then the open 7th/maj7/sus shapes, then the easiest
     * fingering found on the neck; for a chord nothing plays, its major or minor triad.
     */
    fun shape(chord: String): ChordShape? {
        val (root, q) = parse(chord) ?: return null
        val name = NAMES[root] + q
        SHAPES[name]?.let { return it }
        EXTRA_SHAPES[name]?.let { return it }
        if (q == "" || q == "m") return null
        val pcs = pitchClasses(name) ?: return null
        val key = "GuitarSearch$name"
        val hit = synchronized(found) {
            if (key in found) found[key] else {
                var best: ChordShape? = null
                var bestCost = Double.MAX_VALUE
                candidates(pcs, Instrument.Guitar.tuning, guitar = true) { sh, cost ->
                    val lo = sh.frets.filter { it > 0 }.minOrNull() ?: 0
                    val c = cost + lo * 0.5
                    if (c < bestCost) { bestCost = c; best = sh }
                }
                best.also { found[key] = it }
            }
        }
        return hit ?: SHAPES[NAMES[root] + triadOf(q)]
    }

    /** "" for the major family (7, maj7, 6, sus, aug), "m" for the minor one (m7, dim…). */
    fun triadOf(quality: String): String =
        if (quality.startsWith("m") && !quality.startsWith("maj") || quality.startsWith("dim")) "m" else ""

    /** "Am7" -> "Am", "Gsus4" -> "G": the major or minor chord the analysis works with. */
    fun simple(chord: String): String {
        val (root, q) = parse(chord) ?: return chord
        return NAMES[root] + triadOf(q)
    }

    /**
     * What to show for a beat: the detailed chord when it is wanted and belongs to the same
     * major/minor chord as [chord] (so a corrected beat shows the correction), else [chord].
     */
    fun display(chord: String, detail: String?, detailed: Boolean): String =
        if (detailed && detail != null && detail != chord && simple(detail) == chord) detail else chord

    /** Shape on [instrument], mirrored for left-handed players. Null for the piano or unknown chords. */
    fun shape(chord: String, instrument: Instrument, leftHanded: Boolean = false): ChordShape? {
        val base = when (instrument) {
            Instrument.Piano -> return null
            Instrument.Guitar -> shape(chord)
            else -> {
                val (root, q) = parse(chord) ?: return null
                val key = instrument.name + NAMES[root] + q
                val pcs = pitchClasses(chord) ?: return null
                synchronized(found) { if (key in found) found[key] else find(pcs, instrument.tuning).also { found[key] = it } }
                    ?: if (q != "" && q != "m") return shape(NAMES[root] + triadOf(q), instrument, leftHanded) else null
            }
        } ?: return null
        return if (leftHanded) ChordShape(base.frets.reversedArray(), base.fingers.reversedArray()) else base
    }

    /** The chord's notes as pitch classes (C = 0): root, third (or 2nd/4th for sus), fifth, then the rest. */
    fun pitchClasses(chord: String): IntArray? {
        val (root, q) = parse(chord) ?: return null
        val steps = INTERVALS[q] ?: if (triadOf(q) == "m") INTERVALS.getValue("m") else INTERVALS.getValue("")
        return IntArray(steps.size) { (root + steps[it]) % 12 }
    }

    /** The chord's notes as semitones above its root (0, 4, 7…), or null for "N" or unknown names. */
    fun intervals(chord: String): IntArray? {
        val (_, q) = parse(chord) ?: return null
        return INTERVALS[q] ?: if (triadOf(q) == "m") INTERVALS.getValue("m") else INTERVALS.getValue("")
    }

    private val INTERVALS = mapOf(
        "" to intArrayOf(0, 4, 7), "m" to intArrayOf(0, 3, 7),
        "7" to intArrayOf(0, 4, 7, 10), "maj7" to intArrayOf(0, 4, 7, 11), "6" to intArrayOf(0, 4, 7, 9),
        "m7" to intArrayOf(0, 3, 7, 10), "mM7" to intArrayOf(0, 3, 7, 11), "m6" to intArrayOf(0, 3, 7, 9),
        "dim" to intArrayOf(0, 3, 6), "dim7" to intArrayOf(0, 3, 6, 9), "m7b5" to intArrayOf(0, 3, 6, 10),
        "aug" to intArrayOf(0, 4, 8), "sus2" to intArrayOf(0, 2, 7), "sus4" to intArrayOf(0, 5, 7),
    )

    private val found = HashMap<String, ChordShape?>()
    private val voicingCache = HashMap<String, List<ChordShape>>()

    /**
     * Ways to play the chord, for the ‹ › arrows under the big diagrams: the usual shape first,
     * then one shape for each other place on the neck, from low to high. Empty for the piano.
     */
    fun voicings(chord: String, instrument: Instrument, leftHanded: Boolean = false): List<ChordShape> {
        if (instrument == Instrument.Piano) return emptyList()
        val (root, q) = parse(chord) ?: return emptyList()
        val key = instrument.name + NAMES[root] + q
        val list = synchronized(voicingCache) { voicingCache.getOrPut(key) { computeVoicings(chord, instrument) } }
        return if (leftHanded) list.map { ChordShape(it.frets.reversedArray(), it.fingers.reversedArray()) } else list
    }

    private fun computeVoicings(chord: String, instrument: Instrument): List<ChordShape> {
        val first = shape(chord, instrument, false) ?: return emptyList()
        val pcs = pitchClasses(chord) ?: return listOf(first)
        val firstLo = first.frets.filter { it > 0 }.minOrNull() ?: 0
        val best = HashMap<Int, Pair<Double, ChordShape>>()
        candidates(pcs, instrument.tuning, guitar = instrument == Instrument.Guitar) { shape, cost ->
            val lo = shape.frets.filter { it > 0 }.minOrNull() ?: 0
            if (lo == firstLo || shape.frets.contentEquals(first.frets)) return@candidates
            val old = best[lo]
            if (old == null || cost < old.first) best[lo] = cost to shape
        }
        val alts = best.toSortedMap().values.map { it.second }
        return (listOf(first) + alts).distinctBy { it.frets.toList() }.take(6)
    }

    /**
     * Every playable fingering within frets 0–12 (at most a 4-fret stretch, root and third present,
     * the fifth too on 4+ strings). On the guitar the two lowest strings may be left out, and the
     * lowest note must be the root.
     */
    private fun candidates(pcs: IntArray, tuning: IntArray, guitar: Boolean, emit: (ChordShape, Double) -> Unit) {
        val n = tuning.size
        val options = Array(n) { s ->
            val frets = (0..12).filter { f -> (tuning[s] + f) % 12 in pcs }
            if (guitar && s < 2) listOf(-1) + frets else frets
        }
        val cur = IntArray(n)
        fun visit(s: Int, lo: Int, hi: Int) {
            if (s == n) {
                if (guitar) {
                    // muted strings only at the bottom: no sounding string below a muted one
                    if (cur[0] >= 0 && cur[1] < 0) return
                }
                val sounding = (0 until n).filter { cur[it] >= 0 }
                if (sounding.size < if (guitar) 4 else n) return
                val notes = sounding.map { (tuning[it] + cur[it]) % 12 }.toSet()
                if (pcs[0] !in notes || pcs[1] !in notes) return
                if (n >= 4 && pcs[2] !in notes) return
                if (pcs.size > 3 && n >= 4 && pcs[3] !in notes) return
                val lowest = sounding.minBy { tuning[it] + cur[it] }
                val rootLow = (tuning[lowest] + cur[lowest]) % 12 == pcs[0]
                if (guitar && !rootLow) return
                val pressed = cur.filter { it > 0 }
                val l = pressed.minOrNull() ?: 0
                val h = pressed.maxOrNull() ?: 0
                // open strings only next to the nut, not mixed into shapes high up the neck
                if (cur.any { it == 0 } && h > 4) return
                val fingers = fingersFor(cur.map { if (it < 0) 0 else it }.toIntArray()) ?: return
                for (i in 0 until n) if (cur[i] < 0) fingers[i] = 0
                // full barre shapes beat thin ones; wide stretches cost the most
                val cost = (h - l) * 1.5 + pressed.size * 0.2 + (n - sounding.size) * 1.0 +
                    (if (rootLow) 0.0 else 1.2) + (if (fingers.count { it == 1 } > 1) 0.5 else 0.0)
                emit(ChordShape(cur.copyOf(), fingers), cost)
                return
            }
            for (f in options[s]) {
                var nlo = lo; var nhi = hi
                if (f > 0) { nlo = minOf(lo, f); nhi = maxOf(hi, f) }
                if (nhi - nlo > 3) continue
                cur[s] = f
                visit(s + 1, nlo, nhi)
            }
        }
        visit(0, Int.MAX_VALUE / 2, Int.MIN_VALUE / 2)
    }

    /**
     * Searches every fingering in the first 12 frets and keeps the easiest one that plays the chord:
     * all strings sounding a chord note, root and third present, at most a 4-fret stretch, 4 fingers
     * (finger 1 may lie across as a barre), low positions and open strings preferred.
     */
    private fun find(pcs: IntArray, tuning: IntArray): ChordShape? {
        val n = tuning.size
        val options = Array(n) { s -> (0..12).filter { f -> (tuning[s] + f) % 12 in pcs } }
        var best: ChordShape? = null
        var bestCost = Double.MAX_VALUE
        val cur = IntArray(n)
        fun visit(s: Int) {
            if (s == n) {
                val notes = (0 until n).map { (tuning[it] + cur[it]) % 12 }.toSet()
                if (pcs[0] !in notes || pcs[1] !in notes) return
                if (n >= 4 && pcs[2] !in notes) return
                if (pcs.size > 3 && n >= 4 && pcs[3] !in notes) return
                val pressed = cur.filter { it > 0 }
                val lo = pressed.minOrNull() ?: 0
                val hi = pressed.maxOrNull() ?: 0
                if (hi - lo > 3) return
                val fingers = fingersFor(cur) ?: return
                val lowest = (0 until n).minBy { tuning[it] + cur[it] }
                val rootLow = (tuning[lowest] + cur[lowest]) % 12 == pcs[0]
                val cost = (hi - lo) * 1.5 + lo * 0.7 + pressed.size * 0.4 +
                    (if (rootLow) 0.0 else if (n >= 4) 1.2 else 0.4) +
                    (if (fingers.count { it == 1 } > 1) 1.0 else 0.0)
                if (cost < bestCost) { bestCost = cost; best = ChordShape(cur.copyOf(), fingers) }
                return
            }
            for (f in options[s]) { cur[s] = f; visit(s + 1) }
        }
        visit(0)
        return best
    }

    /** Fingers for a fingering, or null if a hand cannot play it. */
    private fun fingersFor(frets: IntArray): IntArray? {
        val pressed = frets.indices.filter { frets[it] > 0 }
        val fingers = IntArray(frets.size)
        if (pressed.isEmpty()) return fingers
        val order = pressed.sortedWith(compareBy({ frets[it] }, { it }))
        if (pressed.size <= 4) {
            order.forEachIndexed { i, s -> fingers[s] = i + 1 }
            return fingers
        }
        // barre with finger 1 on the lowest fret
        val lo = frets[order.first()]
        val barre = pressed.filter { frets[it] == lo }
        if (barre.size < 2) return null
        val a = barre.min(); val b = barre.max()
        if ((a..b).any { frets[it] in 0 until lo }) return null
        val rest = order.filter { frets[it] != lo }
        if (rest.size > 3) return null
        barre.forEach { fingers[it] = 1 }
        rest.forEachIndexed { i, s -> fingers[s] = i + 2 }
        return fingers
    }

    private fun s(frets: String, fingers: String): ChordShape {
        fun parseList(t: String) = t.split(",").map { it.trim().toInt() }.toIntArray()
        return ChordShape(parseList(frets), parseList(fingers))
    }

    private val SHAPES: Map<String, ChordShape> = mapOf(
        // major
        "C" to s("-1,3,2,0,1,0", "0,3,2,0,1,0"),
        "C#" to s("-1,4,6,6,6,4", "0,1,2,3,4,1"),
        "D" to s("-1,-1,0,2,3,2", "0,0,0,1,3,2"),
        "Eb" to s("-1,6,8,8,8,6", "0,1,2,3,4,1"),
        "E" to s("0,2,2,1,0,0", "0,2,3,1,0,0"),
        "F" to s("1,3,3,2,1,1", "1,3,4,2,1,1"),
        "F#" to s("2,4,4,3,2,2", "1,3,4,2,1,1"),
        "G" to s("3,2,0,0,0,3", "2,1,0,0,0,3"),
        "Ab" to s("4,6,6,5,4,4", "1,3,4,2,1,1"),
        "A" to s("-1,0,2,2,2,0", "0,0,1,2,3,0"),
        "Bb" to s("-1,1,3,3,3,1", "0,1,2,3,4,1"),
        "B" to s("-1,2,4,4,4,2", "0,1,2,3,4,1"),
        // minor
        "Cm" to s("-1,3,5,5,4,3", "0,1,3,4,2,1"),
        "C#m" to s("-1,4,6,6,5,4", "0,1,3,4,2,1"),
        "Dm" to s("-1,-1,0,2,3,1", "0,0,0,2,3,1"),
        "Ebm" to s("-1,6,8,8,7,6", "0,1,3,4,2,1"),
        "Em" to s("0,2,2,0,0,0", "0,2,3,0,0,0"),
        "Fm" to s("1,3,3,1,1,1", "1,3,4,1,1,1"),
        "F#m" to s("2,4,4,2,2,2", "1,3,4,1,1,1"),
        "Gm" to s("3,5,5,3,3,3", "1,3,4,1,1,1"),
        "Abm" to s("4,6,6,4,4,4", "1,3,4,1,1,1"),
        "Am" to s("-1,0,2,2,1,0", "0,0,2,3,1,0"),
        "Bbm" to s("-1,1,3,3,2,1", "0,1,3,4,2,1"),
        "Bm" to s("-1,2,4,4,3,2", "0,1,3,4,2,1"),
    )

    /** The usual open shapes of 7th, maj7, m7 and sus chords. */
    private val EXTRA_SHAPES: Map<String, ChordShape> = mapOf(
        "E7" to s("0,2,0,1,0,0", "0,2,0,1,0,0"),
        "A7" to s("-1,0,2,0,2,0", "0,0,2,0,3,0"),
        "D7" to s("-1,-1,0,2,1,2", "0,0,0,2,1,3"),
        "G7" to s("3,2,0,0,0,1", "3,2,0,0,0,1"),
        "C7" to s("-1,3,2,3,1,0", "0,3,2,4,1,0"),
        "B7" to s("-1,2,1,2,0,2", "0,2,1,3,0,4"),
        "Am7" to s("-1,0,2,0,1,0", "0,0,2,0,1,0"),
        "Em7" to s("0,2,0,0,0,0", "0,2,0,0,0,0"),
        "Dm7" to s("-1,-1,0,2,1,1", "0,0,0,2,1,1"),
        "Cmaj7" to s("-1,3,2,0,0,0", "0,3,2,0,0,0"),
        "Fmaj7" to s("-1,-1,3,2,1,0", "0,0,3,2,1,0"),
        "Gmaj7" to s("3,2,0,0,0,2", "2,1,0,0,0,3"),
        "Amaj7" to s("-1,0,2,1,2,0", "0,0,2,1,3,0"),
        "Dmaj7" to s("-1,-1,0,2,2,2", "0,0,0,1,1,1"),
        "Emaj7" to s("0,2,1,1,0,0", "0,3,1,2,0,0"),
        "Dsus4" to s("-1,-1,0,2,3,3", "0,0,0,1,3,4"),
        "Dsus2" to s("-1,-1,0,2,3,0", "0,0,0,1,3,0"),
        "Asus4" to s("-1,0,2,2,3,0", "0,0,1,2,3,0"),
        "Asus2" to s("-1,0,2,2,0,0", "0,0,1,2,0,0"),
        "Esus4" to s("0,2,2,2,0,0", "0,2,3,4,0,0"),
        "Gsus4" to s("3,3,0,0,1,3", "2,3,0,0,1,4"),
        "Csus4" to s("-1,3,3,0,1,1", "0,3,4,0,1,1"),
        "Csus2" to s("-1,3,0,0,1,0", "0,3,0,0,1,0"),
    )
}

private val FLAT = Regex("(?<=[A-G0-9])b")

/** A chord or key name as people read it: "Bb7/F#" -> "B♭7/F♯". Stored names keep b and #. */
fun String.pretty(): String = FLAT.replace(this, "♭").replace("#", "♯")
