package io.github.bmpapad81.akordio.analysis

import io.github.bmpapad81.akordio.music.Music
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Result of analysing one song. Times are in seconds. */
class AnalysisResult(
    val bpm: Float,
    val beats: FloatArray,
    /** One chord name per beat ("N" = no chord). */
    val chords: List<String>,
    /** e.g. "Am" or "C". */
    val key: String,
    /** Index of the first beat that starts a bar (0..3). */
    val downbeat: Int,
    /** Per beat, the three likeliest chords with a percentage, e.g. "Bm:58,D:27,G:9". */
    val alts: List<String> = emptyList(),
)

/**
 * Beat tracking and chord recognition that runs on the phone, with no trained models:
 * spectral-flux onsets, autocorrelation tempo, dynamic-programming beat tracker,
 * beat-synchronous chroma matched against major/minor templates, smoothed with Viterbi.
 */
class Analyzer(private val sr: Int = SAMPLE_RATE) {

    fun interface Progress {
        fun update(step: Int, fraction: Float)
    }

    fun analyze(x: FloatArray, progress: Progress): AnalysisResult {
        // 1. Rhythm
        progress.update(STEP_RHYTHM, 0f)
        val onset = onsetEnvelope(x)
        val fps = sr.toDouble() / ONSET_HOP
        val period = tempoPeriod(onset, fps)
        progress.update(STEP_RHYTHM, 0.5f)
        val beatFrames = trackBeats(onset, period)
        val bpm = (60.0 * fps / period).toFloat()
        val beatTimes = FloatArray(beatFrames.size) {
            ((beatFrames[it] * ONSET_HOP + ONSET_N / 2).toDouble() / sr).toFloat()
        }
        progress.update(STEP_RHYTHM, 1f)

        // 2. Chords
        progress.update(STEP_CHORDS, 0f)
        val ch = chroma(x) { progress.update(STEP_CHORDS, it * 0.7f) }
        val beatLen = 60f / bpm
        val nBeats = beatTimes.size
        val sync = Array(nBeats) { DoubleArray(12) }
        val bass = Array(nBeats) { DoubleArray(12) }
        val energy = DoubleArray(nBeats)
        var globalMax = 1e-9
        for (f in ch.frames.indices) for (p in 0 until 12) globalMax = max(globalMax, ch.frames[f][p])
        for (i in 0 until nBeats) {
            val a = beatTimes[i]
            val b = if (i + 1 < nBeats) beatTimes[i + 1] else a + beatLen
            var count = 0
            for (f in ch.times.indices) {
                if (ch.times[f] >= a && ch.times[f] < b) {
                    for (p in 0 until 12) {
                        sync[i][p] += ch.frames[f][p]
                        bass[i][p] += ch.bass[f][p]
                    }
                    energy[i] += ch.energy[f]
                    count++
                }
            }
            if (count == 0) {
                var best = 0
                for (f in ch.times.indices) if (abs(ch.times[f] - a) < abs(ch.times[best] - a)) best = f
                for (p in 0 until 12) {
                    sync[i][p] = ch.frames[best][p]
                    bass[i][p] = ch.bass[best][p]
                }
                energy[i] = ch.energy[best]
                count = 1
            }
            var norm = 0.0
            for (p in 0 until 12) {
                sync[i][p] = ln(1.0 + 10.0 * (sync[i][p] / count) / globalMax)
                norm += sync[i][p] * sync[i][p]
            }
            norm = sqrt(norm) + 1e-9
            var bmax = 1e-9
            for (p in 0 until 12) {
                sync[i][p] /= norm
                bmax = max(bmax, bass[i][p])
            }
            for (p in 0 until 12) bass[i][p] /= bmax
            energy[i] /= count
        }
        progress.update(STEP_CHORDS, 0.8f)

        // 3. Key (Krumhansl–Schmuckler) on the whole song
        val total = DoubleArray(12)
        for (f in ch.frames.indices) for (p in 0 until 12) total[p] += ch.frames[f][p]
        var key = estimateKey(total)

        // 4. Chord per beat, with a small bonus for chords that belong to the key
        val emissions = Array(nBeats) { i ->
            DoubleArray(TEMPLATES.size) { j ->
                val t = TEMPLATES[j]
                var s = 0.0
                for (p in 0 until 12) s += sync[i][p] * t.weights[p]
                s + 0.15 * bass[i][t.root] + if (Music.isDiatonic(t.name, key)) 0.04 else 0.0
            }
        }
        val path = viterbi(emissions, stay = 0.0, change = -2.0, scale = 8.0)
        val maxEnergy = energy.maxOrNull() ?: 1.0
        val chords = List(nBeats) { i ->
            if (energy[i] < 0.02 * maxEnergy) "N" else TEMPLATES[path[i]].name
        }
        // the three likeliest chords per beat, for the "correct a chord" window
        val alts = List(nBeats) { i ->
            val e = emissions[i]
            val mx = e.max()
            val w = DoubleArray(e.size) { j -> kotlin.math.exp((e[j] - mx) * 20.0) }
            val sum = w.sum()
            w.indices.sortedByDescending { w[it] }.take(3)
                .joinToString(",") { j -> TEMPLATES[j].name + ":" + (100 * w[j] / sum).toInt() }
        }
        progress.update(STEP_CHORDS, 1f)

        // 5. Key tie-break between relative major/minor, from the chords themselves
        progress.update(STEP_KEY, 0f)
        key = Music.relativeTieBreak(key, chords)

        // 6. Downbeat: the phase where chord changes line up with bar starts
        var bestPhase = 0
        var bestCount = -1
        for (ph in 0 until 4) {
            var c = 0
            for (i in 1 until nBeats) if (chords[i] != chords[i - 1] && (i - ph) % 4 == 0) c++
            if (c > bestCount) { bestCount = c; bestPhase = ph }
        }
        progress.update(STEP_KEY, 1f)
        return AnalysisResult(bpm, beatTimes, chords, key, bestPhase, alts)
    }

    // ---------- rhythm ----------

    private fun onsetEnvelope(x: FloatArray): DoubleArray {
        val fft = Fft(ONSET_N)
        val bins = ONSET_N / 2 + 1
        val kMax = min(bins, (4000.0 * ONSET_N / sr).toInt())
        val frames = max(1, (x.size - ONSET_N) / ONSET_HOP)
        val mag = FloatArray(bins)
        var prev = DoubleArray(kMax)
        var cur = DoubleArray(kMax)
        val flux = DoubleArray(frames)
        for (t in 0 until frames) {
            fft.magnitude(x, t * ONSET_HOP, mag)
            var sum = 0.0
            for (k in 0 until kMax) {
                cur[k] = ln(1.0 + 1000.0 * mag[k])
                if (t > 0) sum += max(0.0, cur[k] - prev[k])
            }
            flux[t] = sum
            val tmp = prev; prev = cur; cur = tmp
        }
        // remove the slow trend, keep the peaks, normalise
        val win = 16
        val out = DoubleArray(frames)
        var acc = 0.0
        val q = ArrayDeque<Double>()
        for (t in 0 until frames + win / 2) {
            if (t < frames) { q.addLast(flux[t]); acc += flux[t] }
            if (q.size > win) acc -= q.removeFirst()
            val c = t - win / 2
            if (c in 0 until frames) out[c] = max(0.0, flux[c] - acc / q.size)
        }
        var mean = 0.0
        for (v in out) mean += v
        mean /= frames
        var sd = 0.0
        for (v in out) sd += (v - mean) * (v - mean)
        sd = sqrt(sd / frames) + 1e-9
        for (t in out.indices) out[t] /= sd
        return out
    }

    private fun tempoPeriod(o: DoubleArray, fps: Double): Double {
        val lag0 = 60.0 * fps / 110.0
        val minLag = max(2, (60.0 * fps / 200.0).toInt())
        val maxLag = min(o.size - 2, (60.0 * fps / 60.0).toInt() + 1)
        val r = DoubleArray(maxLag + 2)
        var bestLag = minLag
        var best = -1.0
        for (lag in minLag..maxLag) {
            var s = 0.0
            for (t in 0 until o.size - lag) s += o[t] * o[t + lag]
            r[lag] = s / (o.size - lag)
            val w = exp(-0.5 * (log2(lag / lag0) / 0.9).let { it * it })
            if (r[lag] * w > best) { best = r[lag] * w; bestLag = lag }
        }
        // parabolic refinement
        if (bestLag in (minLag + 1) until maxLag) {
            val a = r[bestLag - 1]; val b = r[bestLag]; val c = r[bestLag + 1]
            val d = a - 2 * b + c
            if (d < 0) return bestLag + 0.5 * (a - c) / d
        }
        return bestLag.toDouble()
    }

    private fun trackBeats(o: DoubleArray, period: Double, alpha: Double = 100.0): IntArray {
        val n = o.size
        val score = DoubleArray(n)
        val back = IntArray(n) { -1 }
        val lo = (2 * period).roundToInt()
        val hi = (period / 2).roundToInt()
        for (t in 0 until n) {
            var best = Double.NEGATIVE_INFINITY
            var bi = -1
            var p = max(0, t - lo)
            while (p <= t - hi && p < t) {
                val d = ln((t - p) / period)
                val v = score[p] - alpha * d * d
                if (v > best) { best = v; bi = p }
                p++
            }
            if (bi >= 0 && best > 0) {
                score[t] = o[t] + best
                back[t] = bi
            } else {
                score[t] = o[t]
            }
        }
        val start = max(0, n - period.toInt())
        var t = start
        for (i in start until n) if (score[i] > score[t]) t = i
        val beats = ArrayList<Int>()
        while (t >= 0) { beats.add(t); t = back[t] }
        beats.reverse()
        // extend backwards to the start of the song with the same period
        val first = beats.firstOrNull() ?: return IntArray(0)
        val extra = ArrayList<Int>()
        var b = first - period
        while (b >= 0) { extra.add(b.roundToInt()); b -= period }
        extra.reverse()
        return (extra + beats).toIntArray()
    }

    // ---------- harmony ----------

    private class Chroma(
        val frames: Array<DoubleArray>,
        val bass: Array<DoubleArray>,
        val energy: DoubleArray,
        val times: DoubleArray,
    )

    private fun chroma(x: FloatArray, progress: (Float) -> Unit): Chroma {
        val fft = Fft(CHROMA_N)
        val bins = CHROMA_N / 2 + 1
        val n = max(1, (x.size - CHROMA_N) / CHROMA_HOP)
        val pcOf = IntArray(bins) { -1 }
        val wOf = DoubleArray(bins)
        val isBass = BooleanArray(bins)
        for (k in 1 until bins) {
            val f = k.toDouble() * sr / CHROMA_N
            if (f < 55.0 || f > 2000.0) continue
            val midi = 69.0 + 12.0 * log2(f / 440.0)
            val r = midi.roundToInt()
            val c = cos(PI * (midi - r))
            wOf[k] = c * c
            pcOf[k] = ((r % 12) + 12) % 12
            isBass[k] = f < 260.0
        }
        val frames = Array(n) { DoubleArray(12) }
        val bass = Array(n) { DoubleArray(12) }
        val energy = DoubleArray(n)
        val times = DoubleArray(n) { (it * CHROMA_HOP + CHROMA_N / 2).toDouble() / sr }
        val mag = FloatArray(bins)
        for (t in 0 until n) {
            fft.magnitude(x, t * CHROMA_HOP, mag)
            var e = 0.0
            for (k in 1 until bins) {
                val pc = pcOf[k]
                if (pc < 0) continue
                val v = wOf[k] * mag[k]
                frames[t][pc] += v
                if (isBass[k]) bass[t][pc] += v
                e += mag[k].toDouble() * mag[k]
            }
            energy[t] = sqrt(e)
            if (t % 200 == 0) progress(t.toFloat() / n)
        }
        return Chroma(frames, bass, energy, times)
    }

    private fun estimateKey(total: DoubleArray): String {
        var best = Double.NEGATIVE_INFINITY
        var key = "C"
        for (r in 0 until 12) {
            for ((prof, q) in listOf(MAJOR_PROFILE to "", MINOR_PROFILE to "m")) {
                val rotated = DoubleArray(12) { prof[((it - r) % 12 + 12) % 12] }
                val c = pearson(rotated, total)
                if (c > best) { best = c; key = Music.NAMES[r] + q }
            }
        }
        return key
    }

    private fun pearson(a: DoubleArray, b: DoubleArray): Double {
        val ma = a.average(); val mb = b.average()
        var num = 0.0; var da = 0.0; var db = 0.0
        for (i in a.indices) {
            num += (a[i] - ma) * (b[i] - mb)
            da += (a[i] - ma) * (a[i] - ma)
            db += (b[i] - mb) * (b[i] - mb)
        }
        return num / (sqrt(da * db) + 1e-12)
    }

    private fun viterbi(e: Array<DoubleArray>, stay: Double, change: Double, scale: Double): IntArray {
        val k = e.size
        if (k == 0) return IntArray(0)
        val s = e[0].size
        var d = DoubleArray(s) { e[0][it] * scale }
        val bp = Array(k) { IntArray(s) }
        for (i in 1 until k) {
            // best previous state overall (for a change) vs staying
            var bestPrev = 0
            for (j in 1 until s) if (d[j] > d[bestPrev]) bestPrev = j
            val nd = DoubleArray(s)
            for (j in 0 until s) {
                val viaStay = d[j] + stay
                val viaChange = d[bestPrev] + change
                if (viaStay >= viaChange || bestPrev == j) {
                    nd[j] = viaStay; bp[i][j] = j
                } else {
                    nd[j] = viaChange; bp[i][j] = bestPrev
                }
                nd[j] += e[i][j] * scale
            }
            d = nd
        }
        val path = IntArray(k)
        var best = 0
        for (j in 1 until s) if (d[j] > d[best]) best = j
        path[k - 1] = best
        for (i in k - 1 downTo 1) path[i - 1] = bp[i][path[i]]
        return path
    }

    private class Template(val name: String, val root: Int, val weights: DoubleArray)

    companion object {
        const val SAMPLE_RATE = 11025
        const val STEP_RHYTHM = 1
        const val STEP_CHORDS = 2
        const val STEP_KEY = 3

        private const val ONSET_N = 1024
        private const val ONSET_HOP = 256
        private const val CHROMA_N = 4096
        private const val CHROMA_HOP = 1024

        private val MAJOR_PROFILE = doubleArrayOf(6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88)
        private val MINOR_PROFILE = doubleArrayOf(6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17)

        private val TEMPLATES: List<Template> = buildList {
            for (r in 0 until 12) {
                for ((q, third) in listOf("" to 4, "m" to 3)) {
                    val w = DoubleArray(12)
                    w[r] = 1.0
                    w[(r + third) % 12] = 0.85
                    w[(r + 7) % 12] = 0.9
                    val norm = sqrt(w.sumOf { it * it })
                    for (i in 0 until 12) w[i] /= norm
                    add(Template(Music.NAMES[r] + q, r, w))
                }
            }
        }
    }
}
