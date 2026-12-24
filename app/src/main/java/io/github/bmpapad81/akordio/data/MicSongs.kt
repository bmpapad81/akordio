package io.github.bmpapad81.akordio.data

import io.github.bmpapad81.akordio.audio.ChordListener
import io.github.bmpapad81.akordio.music.Music
import kotlin.math.sqrt

/** Songs made from the chords the microphone heard, and finding which saved song is playing. */
object MicSongs {
    const val METHOD = "mic"
    const val ARTIST = "Από το μικρόφωνο"
    /** The microphone names a chord every half second. */
    const val STEP_SEC = 0.5f
    /** Half seconds in one bar of the sheet (2 seconds). */
    const val PER_BAR = 4

    fun isMic(song: SavedSong): Boolean = song.method == METHOD

    /** Cleans the recorded steps: drops the silence at both ends and one-step flickers. */
    fun clean(steps: List<String>): List<String> {
        val first = steps.indexOfFirst { it != "N" }
        if (first < 0) return emptyList()
        val last = steps.indexOfLast { it != "N" }
        val out = steps.subList(first, last + 1).toMutableList()
        for (i in 1 until out.size - 1) {
            if (out[i] != out[i - 1] && out[i - 1] == out[i + 1]) out[i] = out[i - 1]
        }
        return out
    }

    fun keyOf(chords: List<String>): String {
        val counts = chords.filter { it != "N" }.groupingBy { it }.eachCount()
        return ChordListener.keyOf(counts) ?: chords.firstOrNull { it != "N" } ?: "C"
    }

    fun song(title: String, chords: List<String>): SavedSong {
        val now = System.currentTimeMillis()
        return SavedSong(
            videoId = "mic-$now",
            url = "",
            title = title.trim().ifEmpty { "Καταγραφή" },
            artist = ARTIST,
            durationSec = (chords.size * STEP_SEC).toLong(),
            bpm = 60f / STEP_SEC,
            key = keyOf(chords),
            downbeat = 0,
            beats = List(chords.size) { it * STEP_SEC },
            chords = chords,
            savedAt = now,
            method = METHOD,
        )
    }

    /** The bars as text: "Am", "C G", "–" for a bar with nothing heard. */
    fun bars(chords: List<String>): List<String> =
        chords.chunked(PER_BAR).map { bar ->
            val changes = ArrayList<String>()
            for (c in bar) if (c != "N" && changes.lastOrNull() != c) changes.add(c)
            if (changes.isEmpty()) "–" else changes.joinToString(" ")
        }

    /** The chords as plain text to share: four bars a line. */
    fun shareText(title: String, chords: List<String>): String {
        val key = keyOf(chords)
        val lines = bars(chords).chunked(4).joinToString("\n") { row -> "| " + row.joinToString(" | ") { it.padEnd(5) } + " |" }
        return "$title\nΤόνος: ${Music.keyNameGreek(key)}\n\n$lines\n\n— Akordio"
    }

    fun time(steps: Int): String {
        val s = (steps * STEP_SEC).toInt()
        return "%d:%02d".format(s / 60, s % 60)
    }

    // ---------- which saved song is playing ----------

    /** A song's chords as major/minor chord indices (0..23), and the changes between them. */
    class Profile(val song: SavedSong?, val hist: DoubleArray, val pairs: DoubleArray)

    private fun index(chord: String): Int? {
        val (root, q) = Music.parse(chord) ?: return null
        val minor = q.startsWith("m") && !q.startsWith("maj")
        return root * 2 + if (minor) 1 else 0
    }

    fun profile(chords: List<String>, song: SavedSong? = null): Profile {
        val hist = DoubleArray(24)
        val pairs = DoubleArray(24 * 24)
        var prev: Int? = null
        for (c in chords) {
            val i = index(c) ?: continue
            hist[i] += 1.0
            if (prev != null && prev != i) pairs[prev * 24 + i] += 1.0
            prev = i
        }
        return Profile(song, hist, pairs)
    }

    private fun shift(i: Int, s: Int): Int = ((i / 2 + s) % 12) * 2 + i % 2

    private fun cosine(a: DoubleArray, b: DoubleArray, map: (Int) -> Int): Double {
        var dot = 0.0; var na = 0.0; var nb = 0.0
        for (i in a.indices) { na += a[i] * a[i]; nb += b[i] * b[i] }
        if (na == 0.0 || nb == 0.0) return 0.0
        for (i in a.indices) if (a[i] != 0.0) dot += a[i] * b[map(i)]
        return dot / sqrt(na * nb)
    }

    class Match(val song: SavedSong, val score: Float, val semitones: Int)

    /**
     * The saved songs whose chords look most like what was heard, in any key. Needs at least
     * three different chords and four changes, so that one strummed chord matches nothing.
     */
    fun match(heard: List<String>, songs: List<Profile>, max: Int = 2): List<Match> {
        val h = profile(heard)
        if (h.hist.count { it > 0 } < 3 || h.pairs.sum() < 4) return emptyList()
        val out = ArrayList<Match>()
        for (p in songs) {
            val song = p.song ?: continue
            var best = 0.0; var bestShift = 0
            for (s in 0 until 12) {
                // heard chord i is the song's chord shift(i, -s): the song played s semitones higher
                val a = cosine(h.hist, p.hist) { shift(it, -s) }
                val b = cosine(h.pairs, p.pairs) { k -> shift(k / 24, -s) * 24 + shift(k % 24, -s) }
                val score = 0.4 * a + 0.6 * b
                if (score > best) { best = score; bestShift = s }
            }
            if (best >= 0.6) out.add(Match(song, best.toFloat(), if (bestShift > 6) bestShift - 12 else bestShift))
        }
        return out.sortedByDescending { it.score }.take(max)
    }
}
