package io.github.bmpapad81.akordio.analysis

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Magnitude spectrum of real frames, with a Hann window. n must be a power of two. */
class Fft(private val n: Int) {
    private val levels = Integer.numberOfTrailingZeros(n)
    private val cosT = DoubleArray(n / 2) { cos(2 * PI * it / n) }
    private val sinT = DoubleArray(n / 2) { sin(2 * PI * it / n) }
    private val window = DoubleArray(n) { 0.5 - 0.5 * cos(2 * PI * it / n) }
    private val re = DoubleArray(n)
    private val im = DoubleArray(n)
    private val rev = IntArray(n) { Integer.reverse(it) ushr (32 - levels) }

    init {
        require(n > 1 && (n and (n - 1)) == 0) { "n must be a power of two" }
    }

    /** Writes |X[k]| for k in 0..n/2 into out (size n/2 + 1). */
    fun magnitude(x: FloatArray, start: Int, out: FloatArray) {
        for (i in 0 until n) {
            val j = rev[i]
            val idx = start + i
            re[j] = if (idx < x.size) x[idx] * window[i] else 0.0
            im[j] = 0.0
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
        for (k in 0..n / 2) out[k] = sqrt(re[k] * re[k] + im[k] * im[k]).toFloat()
    }
}
