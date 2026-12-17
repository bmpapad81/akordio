package io.github.bmpapad81.akordio.analysis

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Constant-Q transform for the ChordMini model, the same as librosa.cqt(sr=22050, hop_length=2048,
 * n_bins=144, bins_per_octave=24, fmin=C1): halve the sample rate, then for each octave (top first)
 * a rectangular-window FFT of 512 samples times librosa's own filters (precomputed in
 * assets/cqt_basis.bin with all of librosa's scale factors), and halve again for the next octave.
 * Checked against librosa: mean difference of log values 0.0006.
 */
class Cqt(basis: ByteArray) {
    private val octaves: Int
    private val bpo: Int
    private val nFft: Int
    private val hops: IntArray
    // per octave and bin: the non-zero filter coefficients (FFT index, real, imaginary)
    private val kIdx: Array<Array<IntArray>>
    private val kRe: Array<Array<FloatArray>>
    private val kIm: Array<Array<FloatArray>>

    init {
        val b = ByteBuffer.wrap(basis).order(ByteOrder.LITTLE_ENDIAN)
        val magic = ByteArray(4).also { b.get(it) }
        require(String(magic) == "AKCQ") { "cqt_basis.bin" }
        octaves = b.int
        bpo = b.int
        nFft = b.int
        val nk = nFft / 2 + 1
        hops = IntArray(octaves)
        kIdx = Array(octaves) { emptyArray() }
        kRe = Array(octaves) { emptyArray() }
        kIm = Array(octaves) { emptyArray() }
        for (o in 0 until octaves) {
            hops[o] = b.int
            val re = FloatArray(bpo * nk) { b.float }
            val im = FloatArray(bpo * nk) { b.float }
            kIdx[o] = Array(bpo) { r -> (0 until nk).filter { re[r * nk + it] != 0f || im[r * nk + it] != 0f }.toIntArray() }
            kRe[o] = Array(bpo) { r -> FloatArray(kIdx[o][r].size) { re[r * nk + kIdx[o][r][it]] } }
            kIm[o] = Array(bpo) { r -> FloatArray(kIdx[o][r].size) { im[r * nk + kIdx[o][r][it]] } }
        }
    }

    val bins: Int get() = octaves * bpo

    /** Seconds between frames (hop 2048 at 22050 Hz). */
    val frameSeconds: Double get() = HOP.toDouble() / SAMPLE_RATE

    /** log(|CQT| + 1e-6), one row of [bins] values per frame. [x] is mono at 22050 Hz. */
    fun logFrames(x: FloatArray, progress: (Float) -> Unit): Array<FloatArray> {
        var y = decimate(x)
        val resp = ArrayList<Array<FloatArray>>(octaves)
        val fft = ComplexFft(nFft)
        val re = DoubleArray(nFft)
        val im = DoubleArray(nFft)
        for (o in 0 until octaves) {
            val hop = hops[o]
            val frames = 1 + y.size / hop
            val half = nFft / 2
            val out = Array(frames) { FloatArray(bpo) }
            for (f in 0 until frames) {
                val start = f * hop - half      // centred frames with zero padding
                for (i in 0 until nFft) {
                    val idx = start + i
                    re[i] = if (idx >= 0 && idx < y.size) y[idx].toDouble() else 0.0
                    im[i] = 0.0
                }
                fft.transform(re, im)
                val row = out[f]
                for (r in 0 until bpo) {
                    val ks = kIdx[o][r]
                    val br = kRe[o][r]
                    val bi = kIm[o][r]
                    var sr = 0.0
                    var si = 0.0
                    for (j in ks.indices) {
                        val k = ks[j]
                        sr += re[k] * br[j] - im[k] * bi[j]
                        si += re[k] * bi[j] + im[k] * br[j]
                    }
                    row[r] = sqrt(sr * sr + si * si).toFloat()
                }
            }
            resp.add(out)
            if (o < octaves - 1) y = decimate(y)
            progress((o + 1f) / octaves)
        }
        val n = resp.minOf { it.size }
        // octave 0 is the top one: it fills the last bpo bins
        return Array(n) { f ->
            FloatArray(bins).also { row ->
                for (o in 0 until octaves) {
                    val base = bins - bpo * (o + 1)
                    val src = resp[o][f]
                    for (r in 0 until bpo) row[base + r] = ln(src[r] + 1e-6f)
                }
            }
        }
    }

    /** Low-pass (Kaiser-windowed sinc, 127 taps) and keep every second sample, times √2 like librosa. */
    private fun decimate(y: FloatArray): FloatArray {
        val n = y.size
        val outN = (n + 1) / 2
        val half = TAPS.size / 2
        val out = FloatArray(outN)
        for (o in 0 until outN) {
            val c = 2 * o
            var acc = 0.0
            val t0 = maxOf(0, half - c)
            val t1 = minOf(TAPS.size - 1, n - 1 - c + half)
            for (t in t0..t1) acc += TAPS[t] * y[c + t - half]
            out[o] = (acc * SQRT2).toFloat()
        }
        return out
    }

    /** In-place radix-2 complex FFT. */
    private class ComplexFft(private val n: Int) {
        private val levels = Integer.numberOfTrailingZeros(n)
        private val cosT = DoubleArray(n / 2) { cos(2 * PI * it / n) }
        private val sinT = DoubleArray(n / 2) { sin(2 * PI * it / n) }
        private val rev = IntArray(n) { Integer.reverse(it) ushr (32 - levels) }

        fun transform(re: DoubleArray, im: DoubleArray) {
            for (i in 0 until n) {
                val j = rev[i]
                if (j > i) {
                    var t = re[i]; re[i] = re[j]; re[j] = t
                    t = im[i]; im[i] = im[j]; im[j] = t
                }
            }
            var size = 2
            while (size <= n) {
                val half = size / 2
                val step = n / size
                var i = 0
                while (i < n) {
                    var k = 0
                    for (j in i until i + half) {
                        val l = j + half
                        val tre = re[l] * cosT[k] + im[l] * sinT[k]
                        val tim = -re[l] * sinT[k] + im[l] * cosT[k]
                        re[l] = re[j] - tre
                        im[l] = im[j] - tim
                        re[j] += tre
                        im[j] += tim
                        k += step
                    }
                    i += size
                }
                size *= 2
            }
        }
    }

    companion object {
        const val SAMPLE_RATE = 22050
        const val HOP = 2048
        private val SQRT2 = sqrt(2.0)

        private val TAPS: DoubleArray = run {
            val n = 127
            val cutoff = 0.23
            val beta = 9.0
            val h = DoubleArray(n) { t ->
                val m = t - (n - 1) / 2.0
                val x = 2 * cutoff * m
                val sinc = if (x == 0.0) 1.0 else sin(PI * x) / (PI * x)
                val r = 2.0 * t / (n - 1) - 1.0
                2 * cutoff * sinc * besselI0(beta * sqrt(1 - r * r)) / besselI0(beta)
            }
            val s = h.sum()
            DoubleArray(n) { h[it] / s }
        }

        private fun besselI0(x: Double): Double {
            var sum = 1.0
            var term = 1.0
            var k = 1
            while (k < 60) {
                term *= (x / (2 * k)) * (x / (2 * k))
                sum += term
                if (term < 1e-16 * sum) break
                k++
            }
            return sum
        }
    }
}
