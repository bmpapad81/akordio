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
import kotlin.math.pow
import kotlin.math.sqrt

/** Result of analysing one song. Times are in seconds. */
class AnalysisResult(
    val bpm: Float,
    val beats: FloatArray,
    /** One chord name per beat ("N" = no chord). */
    val chords: List<String>,
    /** e.g. "Am" or "C". */
    val key: String,
    /** Index of the first beat that starts a bar (0 until [meter]). */
    val downbeat: Int,
    /** Per beat, the three likeliest chords with a percentage, e.g. "Bm:58,D:27,G:9". */
    val alts: List<String> = emptyList(),
    /** Beats in a bar: 4, 3 for a waltz, 7 for a 7/8 counted in eighths… */
    val meter: Int = 4,
    /** Per beat, the chord with its colour ("Am7", "Gsus4"); empty without the AI model. */
    val detail: List<String> = emptyList(),
)

/**
 * Beat tracking and chord recognition that runs on the phone, with no trained models:
 * spectral-flux onsets, autocorrelation tempo, dynamic-programming beat tracker; for the chords,
 * tuning detection, drums taken out (harmonic/percussive median filtering), harmonics taken out
 * (a non-negative fit of note profiles, the idea of NNLS-Chroma/Chordino), beat-synchronous
 * chroma matched against major/minor templates, smoothed with a bar-aware Viterbi.
 */
class Analyzer(private val sr: Int = SAMPLE_RATE) {

    fun interface Progress {
        fun update(step: Int, fraction: Float)
    }

    /** With [ai] the chords come from the ChordMini model; without it, from the classic method below. */
    /** Set by [analyze] when the Beat This! model found the beats: it also says where bars start. */
    private var bt: BeatThis.Result? = null

    fun analyze(x: FloatArray, progress: Progress, ai: ChordNet? = null, beat: BeatThis? = null): AnalysisResult {
        // 1. Rhythm: the Beat This! model when it gives a steady beat, else the classic tracker
        progress.update(STEP_RHYTHM, 0f)
        val found = beat?.let { m -> runCatching { m.track(x) { progress.update(STEP_RHYTHM, it * 0.9f) } }.getOrNull() }
        val steady = found?.let { regularBeats(it.beats) }
        bt = if (steady != null) found else null
        val beatTimes: FloatArray
        val bpm: Float
        if (steady != null) {
            beatTimes = steady
            bpm = 60f / medianGap(steady)
        } else {
            val onset = onsetEnvelope(x)
            val fps = sr.toDouble() / ONSET_HOP
            val period = tempoPeriod(onset, fps)
            progress.update(STEP_RHYTHM, 0.5f)
            val beatFrames = trackBeats(onset, period)
            bpm = (60.0 * fps / period).toFloat()
            beatTimes = FloatArray(beatFrames.size) {
                ((beatFrames[it] * ONSET_HOP + ONSET_N / 2).toDouble() / sr).toFloat()
            }
        }
        progress.update(STEP_RHYTHM, 1f)

        // 2. Chords
        progress.update(STEP_CHORDS, 0f)
        val beatLen = 60f / bpm
        val nBeats = beatTimes.size
        if (ai != null) return aiChords(x, bpm, beatTimes, beatLen, ai, progress)
        val ch = chroma(x) { progress.update(STEP_CHORDS, it * 0.7f) }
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
                s + 0.2 * bass[i][t.root] + if (Music.isDiatonic(t.name, key)) 0.05 else 0.0
            }
        }
        // pass 1 with one change cost finds where bars start; pass 2 makes changes cheap at the
        // start of a bar, dearer at the half bar and dearest on the other beats
        val first = viterbi(emissions, DoubleArray(nBeats) { -2.0 }, scale = 8.0)
        val (meter, phase0) = chooseBars(first, beatTimes)
        val changeCost = changeCosts(nBeats, meter, phase0, -1.4, -2.2, -3.0)
        val path = viterbi(emissions, changeCost, scale = 8.0)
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
        val bestPhase = chooseBars(IntArray(nBeats) { i -> chords[i].hashCode() }, beatTimes, meter).second
        progress.update(STEP_KEY, 1f)
        return AnalysisResult(bpm, beatTimes, chords, key, bestPhase, alts, meter)
    }

    /**
     * Chords from the ChordMini model: its frame probabilities averaged over each beat, the key
     * from those, then the same bar-aware Viterbi as the classic method, on log probabilities.
     */
    private fun aiChords(x: FloatArray, bpm: Float, beatTimes: FloatArray, beatLen: Float, ai: ChordNet, progress: Progress): AnalysisResult {
        // a song tuned away from A = 440 Hz is played back at the pitch the model knows:
        // frame f of the retuned audio is at f · dt seconds of the song
        val tune = tuning(x)
        val rate = 2.0.pow(-tune / 12)
        val y = if (kotlin.math.abs(tune) < 0.05) x else resample(x, rate)
        val probs = ai.frameProbs(y, keepFull = true) { progress.update(STEP_CHORDS, it * 0.85f) }
        val full = ai.full
        val dt = ai.cqt.frameSeconds * (if (y === x) 1.0 else rate)
        val nBeats = beatTimes.size
        val q = Array(nBeats) { DoubleArray(25) }
        for (i in 0 until nBeats) {
            if (probs.isEmpty()) { q[i][24] = 1.0; continue }
            val a = beatTimes[i]
            val b = if (i + 1 < nBeats) beatTimes[i + 1] else a + beatLen
            val f0 = kotlin.math.ceil(a / dt).toInt().coerceIn(0, probs.size - 1)
            val f1 = (kotlin.math.ceil(b / dt).toInt() - 1).coerceIn(f0, probs.size - 1)
            for (f in f0..f1) for (c in 0 until 25) q[i][c] += probs[f][c]
            val cnt = (f1 - f0 + 1).toDouble()
            for (c in 0 until 25) q[i][c] /= cnt
        }
        // key from the chords' notes, weighted by how likely each chord is
        val total = DoubleArray(12)
        for (i in 0 until nBeats) for (j in 0 until 24) {
            val r = j / 2
            val third = if (j % 2 == 1) 3 else 4
            total[r] += q[i][j]
            total[(r + third) % 12] += q[i][j]
            total[(r + 7) % 12] += q[i][j]
        }
        var key = estimateKey(total)
        val emissions = Array(nBeats) { i ->
            DoubleArray(24) { j -> ln(q[i][j] + 1e-4) + if (Music.isDiatonic(TEMPLATES[j].name, key)) 0.1 else 0.0 }
        }
        val first = viterbi(emissions, DoubleArray(nBeats) { -1.5 }, scale = 1.0)
        val (meter, phase0) = chooseBars(first, beatTimes)
        val changeCost = changeCosts(nBeats, meter, phase0, -1.0, -1.6, -2.5)
        val path = viterbi(emissions, changeCost, scale = 1.0)
        val chords = List(nBeats) { i -> if (q[i][24] > 0.5) "N" else TEMPLATES[path[i]].name }
        val detail = details(chords, path, beatTimes, beatLen, full, dt)
        val alts = List(nBeats) { i ->
            val s = (0 until 24).sumOf { q[i][it] } + 1e-12
            (0 until 24).sortedByDescending { q[i][it] }.take(3)
                .joinToString(",") { j -> TEMPLATES[j].name + ":" + (100 * q[i][j] / s).toInt() }
        }
        progress.update(STEP_CHORDS, 1f)
        progress.update(STEP_KEY, 0f)
        key = Music.relativeTieBreak(key, chords)
        val bestPhase = chooseBars(IntArray(nBeats) { i -> chords[i].hashCode() }, beatTimes, meter).second
        progress.update(STEP_KEY, 1f)
        return AnalysisResult(bpm, beatTimes, chords, key, bestPhase, alts, meter, detail)
    }

    /**
     * The colour of each chord (7, maj7, m7, sus…): for every run of beats on the same chord, the
     * likeliest of the model's 14 chords on that root that belong to the same major/minor family.
     */
    private fun details(chords: List<String>, path: IntArray, beats: FloatArray, beatLen: Float, full: Array<FloatArray>, dt: Double): List<String> {
        if (full.isEmpty()) return emptyList()
        val out = ArrayList<String>(chords.size)
        var i = 0
        while (i < chords.size) {
            var j = i
            while (j + 1 < chords.size && chords[j + 1] == chords[i]) j++
            if (chords[i] == "N") { repeat(j - i + 1) { out.add("N") }; i = j + 1; continue }
            val root = path[i] / 2
            val minor = path[i] % 2 == 1
            val a = beats[i]
            val b = if (j + 1 < beats.size) beats[j + 1] else beats[j] + beatLen
            val f0 = kotlin.math.ceil(a / dt).toInt().coerceIn(0, full.size - 1)
            val f1 = (kotlin.math.ceil(b / dt).toInt() - 1).coerceIn(f0, full.size - 1)
            var best = -1
            var bestP = -1.0
            for (qi in 0 until 14) {
                if (ChordNet.isMinorQuality(qi) != minor) continue
                var sum = 0.0
                for (f in f0..f1) sum += full[f][root * 14 + qi]
                if (sum > bestP) { bestP = sum; best = qi }
            }
            val name = Music.NAMES[root] + ChordNet.QUALITY_NAMES[best]
            repeat(j - i + 1) { out.add(name) }
            i = j + 1
        }
        return out
    }

    // ---------- bars ----------

    /**
     * Beats in a bar and the first bar start. With the Beat This! model: the meter from the gaps
     * between its downbeats, the start where it is surest a bar begins (chord changes help a
     * little). Without it: 4 beats, starting where most chord changes fall.
     */
    private fun chooseBars(states: IntArray, beats: FloatArray, fixed: Int? = null): Pair<Int, Int> {
        val res = bt ?: return 4 to barPhase(states)
        var meter = fixed ?: run {
            val idx = res.downbeats.map { d -> beats.indices.minByOrNull { kotlin.math.abs(beats[it] - d) } ?: 0 }
            val gaps = idx.zipWithNext { a, b -> b - a }.filter { it > 0 }.sorted()
            if (gaps.size < 3) 4 else gaps[gaps.size / 2].coerceIn(2, 9)
        }
        if (meter == 2) meter = 4
        val changes = (1 until states.size).filter { states[it] != states[it - 1] }
        var bestPhase = 0
        var bestScore = Double.NEGATIVE_INFINITY
        for (p in 0 until meter) {
            var on = 0.0
            var n = 0
            var i = p
            while (i < beats.size) { on += res.downbeatAt(beats[i]); n++; i += meter }
            val c = changes.count { (it - p) % meter == 0 }.toDouble() / maxOf(1, changes.size)
            val score = on / maxOf(1, n) + 0.3 * c
            if (score > bestScore) { bestScore = score; bestPhase = p }
        }
        return meter to bestPhase
    }

    /** Cost of a chord change per beat: cheapest at a bar start, then at the half bar. */
    private fun changeCosts(n: Int, meter: Int, phase: Int, bar: Double, half: Double, other: Double) = DoubleArray(n) { i ->
        val k = ((i - phase) % meter + meter) % meter
        when {
            k == 0 -> bar
            meter % 2 == 0 && k == meter / 2 -> half
            else -> other
        }
    }

    /**
     * The model's beats made steady: a very slow beat is split in two (it counted half notes),
     * beats much too close are dropped and missing ones put back. Null if there are too few.
     */
    private fun regularBeats(raw: FloatArray): FloatArray? {
        if (raw.size < 8) return null
        var b = raw.toMutableList()
        var gap = medianGap(raw)
        while (60f / gap < 55f) {
            b = (b + b.zipWithNext { u, v -> (u + v) / 2 }).sorted().toMutableList()
            gap /= 2
        }
        val out = ArrayList<Float>()
        out.add(b[0])
        for (t in b.drop(1)) {
            val g = t - out.last()
            if (g < 0.55f * gap) continue
            val k = (g / gap).roundToInt()
            val base = out.last()
            for (j in 1 until k) out.add(base + g / k * j)
            out.add(t)
        }
        return out.toFloatArray()
    }

    private fun medianGap(b: FloatArray): Float {
        val g = FloatArray(b.size - 1) { b[it + 1] - b[it] }.sorted()
        return g[g.size / 2]
    }

    /** Linear resampling: plays [x] at [rate] times the speed (pitch × rate). */
    private fun resample(x: FloatArray, rate: Double): FloatArray {
        val n = (x.size / rate).toInt()
        return FloatArray(n) { i ->
            val s = i * rate
            val k = s.toInt()
            if (k + 1 < x.size) (x[k] + (x[k + 1] - x[k]) * (s - k)).toFloat() else 0f
        }
    }

    /** How far the music sits from A = 440 Hz, in semitones (−0.5..0.5). */
    fun tuning(x: FloatArray): Double {
        val n = max(1, (x.size - CHROMA_N) / CHROMA_HOP)
        return estimateTuning(x, Fft(CHROMA_N), FloatArray(CHROMA_N / 2 + 1), n)
    }

    /** The beat (0..3) where bars start: the phase with the most chord changes on it. */
    private fun barPhase(states: IntArray): Int {
        var bestPhase = 0
        var bestCount = -1
        for (ph in 0 until 4) {
            var c = 0
            for (i in 1 until states.size) if (states[i] != states[i - 1] && (i - ph) % 4 == 0) c++
            if (c > bestCount) { bestCount = c; bestPhase = ph }
        }
        return bestPhase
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
        val top = min(bins, (MAX_FREQ * CHROMA_N / sr).toInt() + 1)
        val n = max(1, (x.size - CHROMA_N) / CHROMA_HOP)
        val mag = FloatArray(bins)

        // a. tuning: how far the song sits from A = 440 Hz, from the peaks of every 4th frame
        val tune = estimateTuning(x, fft, mag, n)
        progress(0.1f)

        // b. FFT bin -> semitone (with the tuning), weighted by closeness to the semitone centre
        val ref = 440.0 * Math.pow(2.0, tune / 12.0)
        val semiOf = IntArray(top) { -1 }
        val wOf = DoubleArray(top)
        for (k in 1 until top) {
            val m = 69.0 + 12.0 * log2(k.toDouble() * sr / CHROMA_N / ref)
            val r = m.roundToInt()
            if (r < LO_MIDI || r > HI_MIDI) continue
            val c = cos(PI * (m - r))
            semiOf[k] = r - LO_MIDI
            wOf[k] = c * c
        }

        // c. one pass over the song: drums out (harmonic = median over 9 frames in time,
        //    percussive = median over 11 bins, soft mask), then the semitone spectrum
        val nSemi = HI_MIDI - LO_MIDI + 1
        val semis = Array(n) { DoubleArray(nSemi) }
        val energy = DoubleArray(n)
        val ring = Array(HPSS_T) { FloatArray(top) }
        val col = FloatArray(HPSS_T)
        val row = FloatArray(HPSS_F)
        fun process(t: Int) {
            val cur = ring[t % HPSS_T]
            val s = semis[t]
            var e = 0.0
            for (k in 1 until top) {
                val v = cur[k]
                e += v.toDouble() * v
                val si = semiOf[k]
                if (si < 0) continue
                for (d in 0 until HPSS_T) col[d] = ring[(t + d - HPSS_T / 2).coerceIn(0, n - 1) % HPSS_T][k]
                val h = median(col, HPSS_T).toDouble()
                for (d in 0 until HPSS_F) row[d] = cur[(k + d - HPSS_F / 2).coerceIn(1, top - 1)]
                val p = median(row, HPSS_F).toDouble()
                val mask = h * h / (h * h + p * p + 1e-12)
                s[si] += wOf[k] * v * mask
            }
            energy[t] = sqrt(e)
        }
        for (j in 0 until n) {
            fft.magnitude(x, j * CHROMA_HOP, mag)
            System.arraycopy(mag, 0, ring[j % HPSS_T], 0, top)
            val t = j - HPSS_T / 2
            if (t >= 0) process(t)
            if (j % 100 == 0) progress(0.1f + 0.6f * j / n)
        }
        for (t in max(0, n - HPSS_T / 2) until n) process(t)

        // d. whitening (take off the broadband floor) and e. harmonics out: fit note profiles
        //    with non-negative weights, so a note's overtones don't count as other notes
        val nNotes = NOTE_HI - NOTE_LO + 1
        val wtw = Array(nNotes) { a -> DoubleArray(nNotes) { b -> var v = 0.0; for (i in 0 until nSemi) v += NOTE_DICT[i][a] * NOTE_DICT[i][b]; v } }
        val frames = Array(n) { DoubleArray(12) }
        val bass = Array(n) { DoubleArray(12) }
        val white = DoubleArray(nSemi)
        val wtx = DoubleArray(nNotes)
        val act = DoubleArray(nNotes)
        val den0 = DoubleArray(nNotes)
        for (t in 0 until n) {
            val s = semis[t]
            for (i in 0 until nSemi) {
                var acc = 0.0
                for (d in -WHITEN_HALF..WHITEN_HALF) acc += s[(i + d).coerceIn(0, nSemi - 1)]
                white[i] = max(0.0, s[i] - acc / (2 * WHITEN_HALF + 1))
            }
            for (a in 0 until nNotes) {
                var v = 0.0
                for (i in 0 until nSemi) v += white[i] * NOTE_DICT[i][a]
                wtx[a] = v
                act[a] = 0.1
            }
            repeat(NNLS_ITER) {
                for (a in 0 until nNotes) {
                    var den = 0.0
                    val w = wtw[a]
                    for (b in 0 until nNotes) den += act[b] * w[b]
                    den0[a] = den
                }
                for (a in 0 until nNotes) act[a] *= wtx[a] / (den0[a] + 1e-9)
            }
            for (a in 0 until nNotes) {
                val note = NOTE_LO + a
                val pc = note % 12
                frames[t][pc] += act[a] * (if (note >= 48) 1.0 else 0.5)
                if (note < 57) bass[t][pc] += act[a] * (if (note < 52) 1.0 else (57 - note) / 5.0)
            }
            if (t % 200 == 0) progress(0.7f + 0.3f * t / n)
        }
        val times = DoubleArray(n) { (it * CHROMA_HOP + CHROMA_N / 2).toDouble() / sr }
        return Chroma(frames, bass, energy, times)
    }

    /** Tuning offset in semitones (−0.5..0.5): magnitude-weighted circular mean of peak offsets. */
    private fun estimateTuning(x: FloatArray, fft: Fft, mag: FloatArray, n: Int): Double {
        val lo = max(2, (100.0 * CHROMA_N / sr).toInt())
        val hi = min(mag.size - 2, (2000.0 * CHROMA_N / sr).toInt())
        var cs = 0.0
        var sn = 0.0
        var t = 0
        while (t < n) {
            fft.magnitude(x, t * CHROMA_HOP, mag)
            for (k in lo..hi) {
                val b = mag[k].toDouble()
                val a = mag[k - 1].toDouble()
                val c = mag[k + 1].toDouble()
                if (b <= a || b < c) continue
                val den = a - 2 * b + c
                val off = if (den < 0) 0.5 * (a - c) / den else 0.0
                val f = (k + off) * sr / CHROMA_N
                val m = 69.0 + 12.0 * log2(f / 440.0)
                val ang = 2 * PI * (m - m.roundToInt())
                cs += b * cos(ang)
                sn += b * kotlin.math.sin(ang)
            }
            t += 4
        }
        return kotlin.math.atan2(sn, cs) / (2 * PI)
    }

    /** Median of the first [len] values (small arrays; insertion sort on a copy). */
    private val medianBuf = FloatArray(32)
    private fun median(v: FloatArray, len: Int): Float {
        val b = medianBuf
        for (i in 0 until len) {
            val x = v[i]
            var j = i - 1
            while (j >= 0 && b[j] > x) { b[j + 1] = b[j]; j-- }
            b[j + 1] = x
        }
        return b[len / 2]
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

    /** [change] is the (negative) cost of changing chord into each beat; staying costs nothing. */
    private fun viterbi(e: Array<DoubleArray>, change: DoubleArray, scale: Double): IntArray {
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
                val viaStay = d[j]
                val viaChange = d[bestPrev] + change[i]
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
        /**
         * Puts together the parts of a long video, each analysed alone and starting at the
         * given second. The bars keep one count across the joins: a part starts a beat or two
         * later if that is what keeps its first bar on the bar line.
         */
        fun join(parts: List<Pair<AnalysisResult, Float>>): AnalysisResult {
            if (parts.size == 1 && parts[0].second == 0f) return parts[0].first
            val meter = parts.groupingBy { it.first.meter }.eachCount().maxByOrNull { it.value }!!.key
            val downbeat = parts[0].first.downbeat % meter
            val beats = ArrayList<Float>()
            val chords = ArrayList<String>()
            val alts = ArrayList<String>()
            val detail = ArrayList<String>()
            val keys = HashMap<String, Int>()
            for ((r, offset) in parts) {
                val n = r.beats.size
                val skip = if (beats.isEmpty()) 0 else Math.floorMod(beats.size + r.downbeat - downbeat, meter)
                for (i in skip until n) {
                    val t = r.beats[i] + offset
                    if (beats.isNotEmpty() && t <= beats.last() + 0.05f) continue
                    beats.add(t)
                    chords.add(r.chords.getOrElse(i) { "N" })
                    alts.add(r.alts.getOrElse(i) { "" })
                    detail.add(r.detail.getOrElse(i) { r.chords.getOrElse(i) { "N" } })
                }
                keys[r.key] = (keys[r.key] ?: 0) + n
            }
            val gaps = (1 until beats.size).map { beats[it] - beats[it - 1] }.filter { it > 0.1f }.sorted()
            val bpm = if (gaps.isEmpty()) parts[0].first.bpm else 60f / gaps[gaps.size / 2]
            return AnalysisResult(
                bpm = bpm,
                beats = beats.toFloatArray(),
                chords = chords,
                key = keys.maxByOrNull { it.value }!!.key,
                downbeat = downbeat,
                alts = alts,
                meter = meter,
                detail = if (parts.all { it.first.detail.isEmpty() }) emptyList() else detail,
            )
        }

        const val SAMPLE_RATE = 22050
        const val STEP_RHYTHM = 1
        const val STEP_CHORDS = 2
        const val STEP_KEY = 3

        // at 22050 Hz: the same time steps as before (about 43 onset frames and 11 chord frames a second)
        private const val ONSET_N = 2048
        private const val ONSET_HOP = 512
        private const val CHROMA_N = 8192
        private const val CHROMA_HOP = 2048
        private const val MAX_FREQ = 4500.0

        // semitone spectrum C2..C8, notes C2..C7, 8 harmonics each, decaying by 0.6
        private const val LO_MIDI = 36
        private const val HI_MIDI = 108
        private const val NOTE_LO = 36
        private const val NOTE_HI = 96
        private const val HARMONICS = 8
        private const val HARM_DECAY = 0.6
        private const val NNLS_ITER = 40
        private const val WHITEN_HALF = 12
        private const val HPSS_T = 9
        private const val HPSS_F = 11

        /** Note profiles over the semitone spectrum, one column per note, unit length. */
        private val NOTE_DICT: Array<DoubleArray> = run {
            val nb = HI_MIDI - LO_MIDI + 1
            val nn = NOTE_HI - NOTE_LO + 1
            val w = Array(nb) { DoubleArray(nn) }
            for (j in 0 until nn) {
                val note = NOTE_LO + j
                for (h in 1..HARMONICS) {
                    val pos = note + 12.0 * log2(h.toDouble()) - LO_MIDI
                    val i0 = kotlin.math.floor(pos).toInt()
                    val fr = pos - i0
                    val amp = Math.pow(HARM_DECAY, (h - 1).toDouble())
                    if (i0 in 0 until nb) w[i0][j] += amp * (1 - fr)
                    if (i0 + 1 in 0 until nb) w[i0 + 1][j] += amp * fr
                }
                var norm = 0.0
                for (i in 0 until nb) norm += w[i][j] * w[i][j]
                norm = sqrt(norm)
                for (i in 0 until nb) w[i][j] /= norm
            }
            w
        }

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
