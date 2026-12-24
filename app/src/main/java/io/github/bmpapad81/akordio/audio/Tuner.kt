package io.github.bmpapad81.akordio.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class TunerReading(
    /** Detected frequency in Hz, or null when nothing clear is heard. */
    val hz: Float? = null,
    /** Index of the closest string of the chosen tuning (0 = the lowest). */
    val string: Int = 1,
    /** Distance from that string's note, in cents (−50..+50). */
    val cents: Float = 0f,
    /** Loud sound without a clear note for a while: noise around, or several notes at once. */
    val noisy: Boolean = false,
)

/** Listens to the microphone and finds the pitch with the YIN method. Nothing is recorded or saved. */
class Tuner {
    /** MIDI notes of the open strings to tune to, lowest first. */
    @Volatile var targets: IntArray = STRINGS
    /** A string the user picked: only that one is shown. Null finds the string by itself. */
    @Volatile var locked: Int? = null
    private val rate = 44100
    private val size = 4096
    private val _reading = MutableStateFlow(TunerReading())
    val reading: StateFlow<TunerReading> = _reading
    private var job: Job? = null

    @SuppressLint("MissingPermission")
    fun start(scope: CoroutineScope) {
        if (job != null) return
        job = scope.launch(Dispatchers.Default) {
            val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val rec = AudioRecord(
                MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(min, size * 2)
            )
            val buf = ShortArray(size)
            val x = FloatArray(size)
            var unclear = 0
            try {
                rec.startRecording()
                while (isActive) {
                    var read = 0
                    while (read < size && isActive) {
                        val n = rec.read(buf, read, size - read)
                        if (n <= 0) break
                        read += n
                    }
                    var rms = 0.0
                    for (i in 0 until size) { x[i] = buf[i] / 32768f; rms += x[i] * x[i] }
                    rms = sqrt(rms / size)
                    val hz = if (rms > 0.01) yin(x) else null
                    // about a second of loud sound with no clear note counts as noise
                    unclear = if (hz == null && rms > 0.02) unclear + 1 else if (hz != null || rms < 0.005) 0 else unclear
                    val noisy = unclear >= 10
                    if (hz == null) {
                        _reading.value = _reading.value.copy(hz = null, noisy = noisy)
                    } else {
                        val midi = 69 + 12 * log2(hz / 440.0)
                        val t = targets
                        var best = 0
                        for (s in t.indices) if (abs(midi - t[s]) < abs(midi - t[best])) best = s
                        locked?.let { if (it in t.indices) best = it }
                        val cents = ((midi - t[best]) * 100).toFloat().coerceIn(-50f, 50f)
                        _reading.value = TunerReading(hz.toFloat(), best, cents, false)
                    }
                }
            } finally {
                runCatching { rec.stop() }
                rec.release()
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    private fun yin(x: FloatArray): Double? {
        val half = x.size / 2
        val tauMin = rate / 1000
        val tauMax = minOf(half - 1, rate / 60)
        val d = FloatArray(tauMax + 1)
        for (tau in 1..tauMax) {
            var s = 0f
            for (i in 0 until half) {
                val v = x[i] - x[i + tau]
                s += v * v
            }
            d[tau] = s
        }
        // cumulative mean normalised difference
        var running = 0f
        d[0] = 1f
        for (tau in 1..tauMax) {
            running += d[tau]
            d[tau] = if (running == 0f) 1f else d[tau] * tau / running
        }
        var tau = tauMin
        while (tau <= tauMax) {
            if (d[tau] < 0.15f) {
                while (tau + 1 <= tauMax && d[tau + 1] < d[tau]) tau++
                break
            }
            tau++
        }
        if (tau > tauMax) return null
        // parabolic interpolation
        val better = if (tau in 1 until tauMax) {
            val a = d[tau - 1]; val b = d[tau]; val c = d[tau + 1]
            val den = a - 2 * b + c
            if (den != 0f) tau + 0.5 * (a - c) / den else tau.toDouble()
        } else tau.toDouble()
        return rate / better
    }

    companion object {
        /** MIDI notes of the open strings E2 A2 D3 G3 B3 E4. */
        val STRINGS = intArrayOf(40, 45, 50, 55, 59, 64)
        val STRING_NAMES = listOf("E", "A", "D", "G", "B", "e")
        fun noteName(midi: Int): String = listOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")[((midi % 12) + 12) % 12]
        fun nearestMidi(hz: Float): Int = (69 + 12 * log2(hz / 440.0)).roundToInt()
    }
}
