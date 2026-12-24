package io.github.bmpapad81.akordio.analysis

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import java.nio.FloatBuffer
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * The beats and the first beat of each bar, with the "Beat This!" model (CPJKU, MIT licence,
 * github.com/CPJKU/beat_this; small model in ONNX form). It reads a log-mel spectrogram at
 * 50 frames a second in 30-second pieces and gives, per frame, how likely a beat and a downbeat are.
 */
class BeatThis(context: Context) : AutoCloseable {
    private val env = OrtEnvironment.getEnvironment()
    private val mel: OrtSession
    private val net: OrtSession

    init {
        val opts = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(maxOf(1, minOf(4, Runtime.getRuntime().availableProcessors())))
        }
        mel = env.createSession(context.assets.open("beat_mel.onnx").use { it.readBytes() }, opts)
        net = env.createSession(context.assets.open("beat_this.onnx").use { it.readBytes() }, opts)
    }

    class Result(
        /** Beat times in seconds. */
        val beats: FloatArray,
        /** Downbeat times in seconds, each on one of [beats]. */
        val downbeats: FloatArray,
        /** Per frame (1/50 s), how sure the model is that a bar starts there (logit). */
        val downLogits: FloatArray,
    ) {
        /** 0..1: how likely a bar starts at [t] seconds (the best frame within 40 ms). */
        fun downbeatAt(t: Float): Double {
            val f = (t * FPS).roundToInt()
            var m = Float.NEGATIVE_INFINITY
            for (i in maxOf(0, f - 2)..minOf(downLogits.size - 1, f + 2)) m = maxOf(m, downLogits[i])
            return if (m == Float.NEGATIVE_INFINITY) 0.0 else 1.0 / (1.0 + exp(-m.toDouble()))
        }
    }

    /** [x]: mono samples at 22 050 Hz. */
    fun track(x: FloatArray, progress: (Float) -> Unit = {}): Result {
        val spec: Array<FloatArray> = OnnxTensor.createTensor(env, FloatBuffer.wrap(x), longArrayOf(1, x.size.toLong())).use { input ->
            mel.run(mapOf("audio_pcm" to input)).use { r ->
                @Suppress("UNCHECKED_CAST")
                (r[0].value as Array<Array<FloatArray>>)[0]
            }
        }
        progress(0.2f)
        val t = spec.size
        val beat = FloatArray(t) { -1000f }
        val down = FloatArray(t) { -1000f }
        val starts = starts(t)
        // later pieces first, so the earlier ones win where they overlap
        for ((k, s) in starts.reversed().withIndex()) {
            val from = maxOf(s, 0)
            val to = minOf(s + CHUNK, t)
            val padL = maxOf(-s, 0)
            val padR = maxOf(0, minOf(s + CHUNK - t, BORDER))
            val len = padL + (to - from) + padR
            val buf = FloatBuffer.allocate(len * BANDS)
            repeat(padL * BANDS) { buf.put(0f) }
            for (i in from until to) buf.put(spec[i])
            repeat(padR * BANDS) { buf.put(0f) }
            buf.rewind()
            OnnxTensor.createTensor(env, buf, longArrayOf(1, len.toLong(), BANDS.toLong())).use { input ->
                net.run(mapOf("spectrogram" to input)).use { r ->
                    @Suppress("UNCHECKED_CAST")
                    val b = (r[0].value as Array<FloatArray>)[0]
                    @Suppress("UNCHECKED_CAST")
                    val d = (r[1].value as Array<FloatArray>)[0]
                    for (i in BORDER until len - BORDER) {
                        val dest = s + i
                        if (dest in 0 until t) { beat[dest] = b[i]; down[dest] = d[i] }
                    }
                }
            }
            progress(0.2f + 0.8f * (k + 1) / starts.size)
        }
        val beats = peaks(beat).map { (it / FPS).toFloat() }.toFloatArray()
        val downs = peaks(down).map { d ->
            // on the nearest beat
            val at = (d / FPS).toFloat()
            var best = at
            var dist = Float.MAX_VALUE
            for (b in beats) { val e = kotlin.math.abs(b - at); if (e < dist) { dist = e; best = b } }
            best
        }.distinct().toFloatArray()
        return Result(beats, downs, down)
    }

    private fun starts(t: Int): List<Int> {
        val out = ArrayList<Int>()
        var p = -BORDER
        while (p < t - BORDER) { out.add(p); p += CHUNK - 2 * BORDER }
        if (t > CHUNK - 2 * BORDER && out.isNotEmpty()) out[out.lastIndex] = t - (CHUNK - BORDER)
        return out
    }

    /** Frames that are the highest within ±3 frames and above 0, with neighbouring ones merged. */
    private fun peaks(l: FloatArray): List<Double> {
        val pk = ArrayList<Int>()
        for (i in l.indices) {
            if (l[i] <= 0f) continue
            var top = true
            for (j in maxOf(0, i - 3)..minOf(l.size - 1, i + 3)) if (l[j] > l[i]) { top = false; break }
            if (top) pk.add(i)
        }
        val out = ArrayList<Double>()
        if (pk.isEmpty()) return out
        var p = pk[0].toDouble()
        var c = 1.0
        for (q in pk.drop(1)) {
            if (q - p <= 1) { c += 1; p += (q - p) / c } else { out.add(p); p = q.toDouble(); c = 1.0 }
        }
        out.add(p)
        return out
    }

    override fun close() {
        mel.close()
        net.close()
    }

    companion object {
        const val FPS = 50.0
        private const val CHUNK = 1500
        private const val BORDER = 6
        private const val BANDS = 128
    }
}
