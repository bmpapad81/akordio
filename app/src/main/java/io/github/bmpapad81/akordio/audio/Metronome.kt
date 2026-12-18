package io.github.bmpapad81.akordio.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * A metronome that writes its clicks straight into the audio stream, so the timing is
 * sample-accurate. The first beat of each bar has a higher click.
 */
class Metronome {
    private val rate = 44100
    @Volatile var bpm = 96
    /**
     * One entry per click of the bar: 2 = first beat (high click), 1 = start of a group
     * (as in 7/8 = 3+2+2), 0 = plain click.
     */
    @Volatile var pattern: IntArray = intArrayOf(2, 0, 0, 0)
    @Volatile private var running = false
    private var thread: Thread? = null
    private val _beat = MutableStateFlow(-1)
    /** The click of the bar that sounds now, -1 when stopped. */
    val beat: StateFlow<Int> = _beat

    private val accent = click(1760.0)
    private val group = click(1400.0)
    private val normal = click(1175.0)

    private fun click(freq: Double): ShortArray {
        val n = (rate * 0.03).toInt()
        return ShortArray(n) { i ->
            val t = i.toDouble() / rate
            (sin(2 * PI * freq * t) * exp(-t * 120) * 0.8 * Short.MAX_VALUE).toInt().toShort()
        }
    }

    val isRunning get() = running

    fun start() {
        if (running) return
        running = true
        thread = Thread {
            val minBuf = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val track = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setBufferSizeInBytes(maxOf(minBuf, 4096))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            track.play()
            val chunk = ShortArray(512)
            var pos = 0L
            var nextBeat = 0L
            var beatIndex = 0
            var lastSize = pattern.size
            var clickPos = -1
            var clickSrc = accent
            try {
                while (running) {
                    val period = (rate * 60.0 / bpm).toLong()
                    // a new time signature starts again from the first beat
                    if (pattern.size != lastSize) { lastSize = pattern.size; beatIndex = 0 }
                    for (i in chunk.indices) {
                        if (pos == nextBeat) {
                            val pat = pattern
                            val inBar = beatIndex % pat.size
                            clickSrc = when (pat[inBar]) { 2 -> accent; 1 -> group; else -> normal }
                            clickPos = 0
                            _beat.value = inBar
                            beatIndex++
                            nextBeat += period
                        }
                        chunk[i] = if (clickPos in clickSrc.indices) clickSrc[clickPos++] else 0
                        pos++
                    }
                    track.write(chunk, 0, chunk.size)
                }
            } finally {
                track.stop()
                track.release()
                _beat.value = -1
            }
        }.apply { name = "metronome"; start() }
    }

    fun stop() {
        running = false
        thread?.join(500)
        thread = null
    }
}
