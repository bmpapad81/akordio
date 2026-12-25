package io.github.bmpapad81.akordio.audio

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import java.nio.ByteOrder
import kotlin.math.min

/** Serves an in-memory byte array to MediaExtractor, so nothing is written to storage. */
private class ByteArrayDataSource(private val data: ByteArray) : MediaDataSource() {
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (position >= data.size) return -1
        val n = min(size.toLong(), data.size - position).toInt()
        System.arraycopy(data, position.toInt(), buffer, offset, n)
        return n
    }

    override fun getSize(): Long = data.size.toLong()
    override fun close() {}
}

/** Growable float buffer. */
private class FloatBuilder(capacity: Int) {
    var data = FloatArray(maxOf(capacity, 1024))
    var size = 0
    fun add(v: Float) {
        if (size == data.size) data = data.copyOf(data.size * 2)
        data[size++] = v
    }
    fun toArray(): FloatArray = data.copyOf(size)
}

object AudioDecoder {

    /**
     * Decodes compressed audio (m4a/webm) held in memory to mono floats at [targetRate].
     * Downmixes channels and resamples with a box filter (which also low-passes).
     */
    fun decodeToMono(data: ByteArray, targetRate: Int, progress: (Float) -> Unit): FloatArray {
        var whole: FloatArray? = null
        decodeInParts(data, targetRate, Int.MAX_VALUE, progress) { part, _ -> whole = part }
        return whole ?: FloatArray(0)
    }

    /** Seconds of sound in each part of a long video, at most: about 50 MB at a time. */
    const val PART_SECONDS = 480

    /**
     * Like [decodeToMono], but hands the sound over in parts of at most [maxPart] samples,
     * so a mix of two hours never has to fit in memory at once. Parts are about the same
     * length, so the last one is not a few seconds alone. [sink] gets each part with the
     * sample it starts at.
     */
    fun decodeInParts(data: ByteArray, targetRate: Int, maxPart: Int, progress: (Float) -> Unit, sink: (FloatArray, Long) -> Unit) {
        val extractor = MediaExtractor()
        extractor.setDataSource(ByteArrayDataSource(data))
        var track = -1
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) { track = i; break }
        }
        require(track >= 0) { "Δεν βρέθηκε ήχος στο τραγούδι" }
        extractor.selectTrack(track)
        val format = extractor.getTrackFormat(track)
        val mime = format.getString(MediaFormat.KEY_MIME)!!
        val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L

        var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var encoding = AudioFormat.ENCODING_PCM_16BIT

        val codec = MediaCodec.createDecoderByType(mime)
        codec.configure(format, null, null, 0)
        codec.start()

        val estimatedL = if (durationUs > 0) (durationUs / 1_000_000.0 * targetRate).toLong() + targetRate else targetRate * 240L
        val parts = ((estimatedL + maxPart - 1) / maxPart).coerceAtLeast(1)
        val partLen = if (parts == 1L) Int.MAX_VALUE else ((estimatedL + parts - 1) / parts).toInt()
        var out = FloatBuilder(minOf(estimatedL, maxPart.toLong()).toInt())
        var partStart = 0L
        fun emit(v: Float) {
            out.add(v)
            if (out.size >= partLen) {
                sink(if (out.data.size == out.size) out.data else out.toArray(), partStart)
                partStart += out.size
                out = FloatBuilder(partLen)
            }
        }
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var outputDone = false

        // streaming box-filter resampler state
        var inIndex = 0L
        var acc = 0.0
        var accCount = 0
        var currentOut = 0L

        try {
            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val buf = codec.getInputBuffer(inIdx)!!
                        val size = extractor.readSampleData(buf, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val t = extractor.sampleTime
                            codec.queueInputBuffer(inIdx, 0, size, t, 0)
                            extractor.advance()
                            if (durationUs > 0 && t >= 0) progress(min(1f, t.toFloat() / durationUs))
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 10_000)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val of = codec.outputFormat
                        sampleRate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channels = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        if (of.containsKey(MediaFormat.KEY_PCM_ENCODING)) encoding = of.getInteger(MediaFormat.KEY_PCM_ENCODING)
                    }
                    outIdx >= 0 -> {
                        val buf = codec.getOutputBuffer(outIdx)!!
                        buf.position(info.offset)
                        buf.limit(info.offset + info.size)
                        buf.order(ByteOrder.nativeOrder())
                        val frameCount: Int
                        val sample: (Int) -> Float
                        if (encoding == AudioFormat.ENCODING_PCM_FLOAT) {
                            val fb = buf.asFloatBuffer()
                            frameCount = fb.remaining() / channels
                            sample = { i -> fb.get(i) }
                        } else {
                            val sb = buf.asShortBuffer()
                            frameCount = sb.remaining() / channels
                            sample = { i -> sb.get(i) / 32768f }
                        }
                        for (f in 0 until frameCount) {
                            var m = 0f
                            for (c in 0 until channels) m += sample(f * channels + c)
                            m /= channels
                            val target = inIndex * targetRate / sampleRate
                            if (target != currentOut) {
                                if (accCount > 0) emit((acc / accCount).toFloat())
                                acc = 0.0; accCount = 0
                                currentOut = target
                            }
                            acc += m; accCount++
                            inIndex++
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                }
            }
            if (accCount > 0) emit((acc / accCount).toFloat())
        } finally {
            codec.stop()
            codec.release()
            extractor.release()
        }
        if (out.size > 0) sink(out.toArray(), partStart)
        progress(1f)
    }
}
