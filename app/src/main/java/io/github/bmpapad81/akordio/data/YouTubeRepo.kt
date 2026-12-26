package io.github.bmpapad81.akordio.data

import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.MediaFormat as NpFormat
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

data class SongItem(
    val url: String,
    val videoId: String,
    val title: String,
    val artist: String,
    val durationSec: Long,
    val thumbnail: String?,
)

class SongAudio(val item: SongItem, val audioUrl: String)

/** Search and audio reading through NewPipeExtractor (no YouTube API key, no account). */
object YouTubeRepo {
    private val client = OkHttpClient.Builder()
        .readTimeout(30, TimeUnit.SECONDS)
        .connectTimeout(20, TimeUnit.SECONDS)
        .build()

    @Volatile private var initialised = false

    fun init() {
        if (initialised) return
        NewPipe.init(OkDownloader(client), Localization("el", "GR"))
        initialised = true
    }

    private val yt get() = ServiceList.YouTube

    fun isLink(text: String): Boolean {
        val t = text.trim()
        return t.startsWith("http") && (t.contains("youtube.com") || t.contains("youtu.be"))
    }

    fun search(query: String): List<SongItem> {
        init()
        val handler = yt.searchQHFactory.fromQuery(
            query, listOf(YoutubeSearchQueryHandlerFactory.VIDEOS), ""
        )
        val info = SearchInfo.getInfo(yt, handler)
        return info.relatedItems.filterIsInstance<StreamInfoItem>().map { it.toSong() }
    }

    private fun StreamInfoItem.toSong(): SongItem = SongItem(
        url = url,
        videoId = idOf(url),
        title = name,
        artist = uploaderName ?: "",
        durationSec = duration,
        thumbnail = thumbnails.maxByOrNull { it.width }?.url,
    )

    /** The videos YouTube suggests next to this one ("up next"), in its order. */
    fun related(url: String): List<SongItem> {
        init()
        val info = StreamInfo.getInfo(yt, url)
        return info.relatedItems.filterIsInstance<StreamInfoItem>().map { it.toSong() }
    }

    fun idOf(url: String): String = yt.streamLHFactory.fromUrl(url).id

    /** Finds the song and its best audio-only stream. */
    fun audioFor(url: String): SongAudio {
        init()
        val info = StreamInfo.getInfo(yt, url)
        val candidates = info.audioStreams.filter {
            it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP
        }
        val original = candidates.filter {
            it.audioTrackType == null || it.audioTrackType == AudioTrackType.ORIGINAL
        }.ifEmpty { candidates }
        val m4a = original.filter { it.format == NpFormat.M4A }
        val pool = m4a.ifEmpty { original }
        // the smallest stream that still sounds clear enough for analysis
        val stream = pool.filter { it.averageBitrate in 1..200 }.minByOrNull { it.averageBitrate }
            ?: pool.firstOrNull()
            ?: throw IOException("Δεν βρέθηκε ήχος για αυτό το βίντεο")
        val item = SongItem(
            url = url,
            videoId = info.id,
            title = info.name,
            artist = info.uploaderName ?: "",
            durationSec = info.duration,
            thumbnail = info.thumbnails.maxByOrNull { it.width }?.url,
        )
        return SongAudio(item, stream.content)
    }

    /**
     * Reads the whole audio stream into memory, in ranges, the way YouTube's own players do.
     * Nothing is written to storage.
     */
    fun readAudio(audioUrl: String, progress: (Float) -> Unit): ByteArray {
        val total = Regex("[?&]clen=(\\d+)").find(audioUrl)?.groupValues?.get(1)?.toLongOrNull()
        // with the size known, one array is filled in place: a long mix is not held twice
        val exact = total?.takeIf { it in 1..Int.MAX_VALUE }?.let { ByteArray(it.toInt()) }
        var filled = 0
        val out = ByteArrayOutputStream(if (exact != null) 32 else 4 shl 20)
        val chunk = 1L shl 20
        var start = 0L
        var requestNumber = 0
        val web = YoutubeParsingHelper.isWebStreamingUrl(audioUrl)
        val visionOs = YoutubeParsingHelper.isVisionOsStreamingUrl(audioUrl)
        while (true) {
            val end = if (total != null) minOf(start + chunk, total) - 1 else start + chunk - 1
            if (total != null && start >= total) break
            val url = audioUrl + "&rn=$requestNumber&range=$start-$end"
            requestNumber++
            val builder = okhttp3.Request.Builder()
                .url(url)
                .post(byteArrayOf(0x78, 0).toRequestBody(null))
                .header(
                    "User-Agent",
                    if (visionOs) YoutubeParsingHelper.getVisionOsUserAgent(null) else OkDownloader.USER_AGENT
                )
                .header("Accept-Encoding", "identity")
            if (web) {
                builder.header("Origin", "https://www.youtube.com")
                builder.header("Referer", "https://www.youtube.com")
                builder.header("Sec-Fetch-Dest", "empty")
                builder.header("Sec-Fetch-Mode", "cors")
                builder.header("Sec-Fetch-Site", "cross-site")
            }
            client.newCall(builder.build()).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("Το YouTube απάντησε ${resp.code}")
                val bytes = resp.body?.bytes() ?: ByteArray(0)
                if (exact != null) {
                    val n = minOf(bytes.size, exact.size - filled)
                    System.arraycopy(bytes, 0, exact, filled, n)
                    filled += n
                } else out.write(bytes)
                if (total != null) progress(minOf(1f, (if (exact != null) filled else out.size()).toFloat() / total))
                if (bytes.isEmpty() || (total == null && bytes.size < chunk)) {
                    return exact?.let { if (filled == it.size) it else it.copyOf(filled) } ?: out.toByteArray()
                }
            }
            start = end + 1
        }
        return exact?.let { if (filled == it.size) it else it.copyOf(filled) } ?: out.toByteArray()
    }
}
