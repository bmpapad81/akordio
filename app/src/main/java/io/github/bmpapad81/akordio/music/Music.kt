package io.github.bmpapad81.akordio.music

/** A guitar chord shape: frets per string (E A D G B e), -1 = muted, 0 = open. */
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

    /** Fret of a barre (same finger 1 on 3+ strings at the lowest pressed fret), or null. */
    fun barreFret(): Int? {
        val pressed = frets.filter { it > 0 }
        if (pressed.isEmpty()) return null
        val lo = pressed.min()
        val count = frets.indices.count { frets[it] == lo && fingers[it] == 1 }
        return if (count >= 3) lo else null
    }
}

object Music {
    val NAMES = listOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")
    private val GREEK = listOf("Ντο", "Ντο#", "Ρε", "Μι♭", "Μι", "Φα", "Φα#", "Σολ", "Λα♭", "Λα", "Σι♭", "Σι")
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

    fun shape(chord: String): ChordShape? {
        val (root, q) = parse(chord) ?: return null
        val name = NAMES[root] + q
        return SHAPES[name]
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
}
