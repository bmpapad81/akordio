package io.github.bmpapad81.akordio.music

/** What the song list shows of a song's chords before it is opened. */
class ChordSummary(
    /** The first chords in the order they are played, without repeats. */
    val first: List<String>,
    /** How many different chords the song has. */
    val count: Int,
    /** 1 easy, 2 medium, 3 hard, judged for guitar. */
    val difficulty: Int,
) {
    companion object {
        fun of(chords: List<String>): ChordSummary {
            val distinct = chords.filter { Music.parse(it) != null }.distinct()
            // chords with no open shape, or played as a barre, are the hard ones
            val hard = distinct.count { c -> Music.shape(c)?.barreFret() != null || Music.shape(c) == null }
            val difficulty = when {
                hard == 0 && distinct.size <= 5 -> 1
                hard >= 3 || distinct.size >= 8 -> 3
                else -> 2
            }
            return ChordSummary(distinct.take(5), distinct.size, difficulty)
        }
    }
}

/** A key on the circle of fifths: its root (0 = C) and whether it is minor. */
data class KeyId(val root: Int, val minor: Boolean) {
    val name: String get() = if (minor) MINOR[root] else MAJOR[root]

    /** The keys that sit well next to this one: its relative, and one fifth either side. */
    fun related(): List<KeyId> {
        val rel = if (minor) KeyId((root + 3) % 12, false) else KeyId((root + 9) % 12, true)
        return listOf(rel, KeyId((root + 7) % 12, minor), KeyId((root + 5) % 12, minor))
    }

    companion object {
        private val MAJOR = listOf("C", "Db", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")
        private val MINOR = listOf("Cm", "C#m", "Dm", "Ebm", "Em", "Fm", "F#m", "Gm", "G#m", "Am", "Bbm", "Bm")

        fun of(key: String): KeyId? {
            val (root, q) = Music.parse(key) ?: return null
            return KeyId(root, q == "m")
        }

        /** The major keys in circle-of-fifths order, starting at C. */
        val circle: List<KeyId> = (0 until 12).map { KeyId(it * 7 % 12, false) }
    }
}
