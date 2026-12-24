package io.github.bmpapad81.akordio.analysis

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import java.nio.FloatBuffer
import kotlin.math.exp

/**
 * The "Νέα (AI)" chord recogniser: the ChordMini BTC model (MIT licence,
 * github.com/ptnghia-j/ChordMini), run on the phone with ONNX Runtime. It reads the song's
 * constant-Q spectrum in windows of 108 frames (about 10 s) and gives, for every frame, how
 * likely each of 170 chords is. We keep major and minor only: each chord's probability goes to
 * its major or minor triad (7, maj7, sus… to major; m7, dim… to minor), plus one "no chord".
 */
class ChordNet(context: Context) : AutoCloseable {
    private val env = OrtEnvironment.getEnvironment()
    private val session: OrtSession
    val cqt: Cqt

    init {
        val assets = context.assets
        cqt = Cqt(assets.open("cqt_basis.bin").use { it.readBytes() })
        val model = assets.open("btc.onnx").use { it.readBytes() }
        val opts = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(maxOf(1, minOf(4, Runtime.getRuntime().availableProcessors())))
        }
        session = env.createSession(model, opts)
    }

    /**
     * Per frame ([Cqt.frameSeconds] apart), 25 probabilities: index 2·root for major,
     * 2·root+1 for minor (root 0 = C), 24 for no chord.
     */
    /** With keepFull, every frame's 170 chord probabilities from the last [frameProbs], else empty. */
    var full: Array<FloatArray> = emptyArray()
        private set

    fun frameProbs(x: FloatArray, keepFull: Boolean = false, progress: (Float) -> Unit): Array<DoubleArray> {
        val feats = cqt.logFrames(x) { progress(it * 0.4f) }
        val n = feats.size
        if (n == 0) return emptyArray()
        val bins = cqt.bins
        val windows = (n + SEQ - 1) / SEQ
        val out = Array(n) { DoubleArray(25) }
        full = if (keepFull) Array(n) { FloatArray(CLASSES) } else emptyArray()
        val smooth = Array(SEQ) { DoubleArray(CLASSES) }
        var w = 0
        while (w < windows) {
            val batch = minOf(BATCH, windows - w)
            val buf = FloatBuffer.allocate(batch * SEQ * bins)
            for (b in 0 until batch) {
                for (t in 0 until SEQ) {
                    val f = (w + b) * SEQ + t
                    for (k in 0 until bins) {
                        // frames past the end are zero padded before normalising, like ChordMini
                        val v = if (f < n) feats[f][k] else 0f
                        buf.put((v - MEAN) / (STD + 1e-8f))
                    }
                }
            }
            buf.rewind()
            OnnxTensor.createTensor(env, buf, longArrayOf(batch.toLong(), SEQ.toLong(), bins.toLong())).use { input ->
                session.run(mapOf("cqt" to input)).use { result ->
                    @Suppress("UNCHECKED_CAST")
                    val logits = result[0].value as Array<Array<FloatArray>>
                    for (b in 0 until batch) {
                        val lg = logits[b]
                        // mean over 9 frames (zeros past the window's edges), as in ChordNet.predict
                        for (t in 0 until SEQ) {
                            val row = smooth[t]
                            java.util.Arrays.fill(row, 0.0)
                            for (d in -4..4) {
                                val s = t + d
                                if (s < 0 || s >= SEQ) continue
                                val src = lg[s]
                                for (c in 0 until CLASSES) row[c] += src[c].toDouble()
                            }
                            for (c in 0 until CLASSES) row[c] /= 9.0
                        }
                        for (t in 0 until SEQ) {
                            val f = (w + b) * SEQ + t
                            if (f >= n) break
                            val row = smooth[t]
                            var mx = Double.NEGATIVE_INFINITY
                            for (c in 0 until CLASSES) if (row[c] > mx) mx = row[c]
                            var sum = 0.0
                            for (c in 0 until CLASSES) { row[c] = exp(row[c] - mx); sum += row[c] }
                            if (keepFull) { val fr = full[f]; for (c in 0 until CLASSES) fr[c] = (row[c] / sum).toFloat() }
                            val q = out[f]
                            for (r in 0 until 12) {
                                for (qi in 0 until 14) {
                                    q[2 * r + (if (qi in MINOR_QUALITIES) 1 else 0)] += row[r * 14 + qi] / sum
                                }
                            }
                            q[24] = (row[168] + row[169]) / sum
                        }
                    }
                }
            }
            w += batch
            progress(0.4f + 0.6f * w / windows)
        }
        return out
    }

    override fun close() {
        session.close()
    }

    companion object {
        private const val SEQ = 108
        private const val CLASSES = 170
        private const val BATCH = 4
        // normalisation stored in the checkpoint
        private const val MEAN = -2.3698f
        private const val STD = 1.9627f
        // qualities per root, in the model's order: min maj dim aug min6 maj6 min7 minmaj7 maj7 7 dim7 hdim7 sus2 sus4
        private val MINOR_QUALITIES = setOf(0, 2, 4, 6, 7, 10, 11)
        /** The qualities in our chord names, in the model's order. */
        val QUALITY_NAMES = listOf("m", "", "dim", "aug", "m6", "6", "m7", "mM7", "maj7", "7", "dim7", "m7b5", "sus2", "sus4")
        fun isMinorQuality(i: Int) = i in MINOR_QUALITIES
    }
}
