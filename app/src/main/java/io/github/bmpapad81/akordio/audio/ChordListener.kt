package io.github.bmpapad81.akordio.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import io.github.bmpapad81.akordio.analysis.ChordNet
import io.github.bmpapad81.akordio.analysis.Cqt
import io.github.bmpapad81.akordio.music.Music
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

data class HeardChord(
    /** The chord heard now ("Am", "C"…), or null when nothing clear is heard. */
    val chord: String? = null,
    /** 0..1: how sure the model is. */
    val confidence: Float = 0f,
    /** The last different chords, oldest first; the last one is [chord] or the one before a pause. */
    val trail: List<String> = emptyList(),
    /** The key the trail fits best ("C", "Am"…), once there are enough chords. */
    val key: String? = null,
    /** True while the AI model is loading. */
    val loading: Boolean = true,
    val error: String? = null,
)

/**
 * Listens to the microphone and names the chord being played, with the same ChordMini model as
 * the song analysis. It keeps the last few seconds in memory only; nothing is recorded or saved.
 */
class ChordListener(private val context: Context) {
    private val _heard = MutableStateFlow(HeardChord())
    val heard: StateFlow<HeardChord> = _heard
    private var job: Job? = null
    @Volatile private var resetAsked = false

    @SuppressLint("MissingPermission")
    fun start(scope: CoroutineScope) {
        if (job != null) return
        job = scope.launch(Dispatchers.Default) {
            val net = try {
                ChordNet(context)
            } catch (e: Throwable) {
                _heard.value = HeardChord(loading = false, error = "Το μοντέλο δεν ξεκίνησε σε αυτό το κινητό")
                return@launch
            }
            val sr = Cqt.SAMPLE_RATE
            // 22.05 kHz straight from the microphone, or 44.1 kHz halved where the phone can't
            val direct = AudioRecord.getMinBufferSize(sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT) > 0
            val recRate = if (direct) sr else sr * 2
            val min = AudioRecord.getMinBufferSize(recRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val rec = AudioRecord(
                MediaRecorder.AudioSource.MIC, recRate, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(min, recRate)
            )
            val window = sr * WINDOW_SEC
            val ring = FloatArray(window)
            var filled = 0
            val step = sr / 2 // a new guess every half second
            val buf = ShortArray(step * (recRate / sr))
            val trail = ArrayList<String>()
            val counts = HashMap<String, Int>()
            var last: String? = null
            _heard.value = HeardChord(loading = false)
            try {
                rec.startRecording()
                while (isActive) {
                    if (resetAsked) { trail.clear(); counts.clear(); last = null; resetAsked = false }
                    var read = 0
                    while (read < buf.size && isActive) {
                        val n = rec.read(buf, read, buf.size - read)
                        if (n <= 0) break
                        read += n
                    }
                    // slide the window and add the new half second
                    System.arraycopy(ring, step, ring, 0, window - step)
                    var rms = 0.0
                    for (i in 0 until step) {
                        val v = if (direct) buf[i] / 32768f else (buf[2 * i] + buf[2 * i + 1]) / 65536f
                        ring[window - step + i] = v
                        rms += v * v
                    }
                    filled = minOf(window, filled + step)
                    rms = sqrt(rms / step)
                    if (rms < SILENCE || filled < sr * 2) {
                        _heard.value = _heard.value.copy(chord = null, confidence = 0f)
                        continue
                    }
                    val probs = net.frameProbs(ring.copyOf()) {}
                    if (probs.isEmpty()) continue
                    // about the last second, leaving out the 4 newest frames: the model's smoothing
                    // mixes them with the silence padded after the window
                    val end = probs.size - 4
                    val take = minOf(end, (1.0 / net.cqt.frameSeconds).toInt())
                    if (take <= 0) continue
                    val mean = DoubleArray(25)
                    for (f in end - take until end) for (c in 0 until 25) mean[c] += probs[f][c] / take
                    var best = 0
                    for (c in 1 until 25) if (mean[c] > mean[best]) best = c
                    val conf = mean[best].toFloat()
                    if (best == 24 || conf < MIN_CONFIDENCE) {
                        _heard.value = _heard.value.copy(chord = null, confidence = conf)
                        continue
                    }
                    val chord = Music.NAMES[best / 2] + if (best % 2 == 1) "m" else ""
                    if (chord != last) {
                        trail.add(chord)
                        if (trail.size > TRAIL) trail.removeAt(0)
                        last = chord
                    }
                    counts[chord] = (counts[chord] ?: 0) + 1
                    _heard.value = HeardChord(chord, conf, trail.toList(), keyOf(counts), loading = false)
                }
            } catch (e: Throwable) {
                if (isActive) _heard.value = _heard.value.copy(error = "Το μικρόφωνο δεν είναι διαθέσιμο")
            } finally {
                runCatching { rec.stop() }
                rec.release()
                net.close()
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    /** Clears the chords heard so far. */
    fun clear() {
        resetAsked = true
        _heard.value = HeardChord(loading = false)
    }

    companion object {
        private const val WINDOW_SEC = 4
        private const val SILENCE = 0.006
        private const val MIN_CONFIDENCE = 0.45f
        private const val TRAIL = 8

        /** The major or minor key whose chords cover most of what was heard. */
        fun keyOf(counts: Map<String, Int>): String? {
            if (counts.size < 3) return null
            var best: String? = null
            var bestScore = 0.0
            for (root in 0 until 12) for (minor in listOf(false, true)) {
                val key = Music.NAMES[root] + if (minor) "m" else ""
                var score = 0.0
                for ((c, n) in counts) {
                    if (Music.isDiatonic(c, key)) score += n
                    if (c == key) score += n * 0.5
                }
                if (score > bestScore) { bestScore = score; best = key }
            }
            return best
        }
    }
}
