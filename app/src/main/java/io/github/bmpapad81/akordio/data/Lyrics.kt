package io.github.bmpapad81.akordio.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.StreamInfo
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/** One line of lyrics. [time] is in seconds from the start of the song, or null when the source has no timing. */
class LyricLine(val time: Float?, val text: String)

class Lyrics(val lines: List<LyricLine>, val source: String) {
    val synced: Boolean get() = lines.count { it.time != null } >= lines.size / 2 && lines.any { it.time != null }
}

/**
 * Finds lyrics for the chord-sheet PDF. Nothing is written to the phone: what is found is kept in memory
 * only while the app is open.
 */
object LyricsRepo {
    private val client = OkHttpClient.Builder()
        .readTimeout(20, TimeUnit.SECONDS)
        .connectTimeout(15, TimeUnit.SECONDS)
        .build()
    private val json = Json { ignoreUnknownKeys = true }
    private val memory = HashMap<String, Lyrics>()

    const val SOURCE_LRCLIB = "LRCLIB (lrclib.net)"
    const val SOURCE_YOUTUBE = "υπότιτλοι YouTube"
    const val SOURCE_PASTED = "επικόλληση"

    fun cached(videoId: String): Lyrics? = synchronized(memory) { memory[videoId] }
    fun remember(videoId: String, lyrics: Lyrics) = synchronized(memory) { memory[videoId] = lyrics }

    /** LRCLIB first, then the video's own subtitles. Null when neither has anything. Runs on a background thread. */
    fun find(song: SavedSong): Lyrics? {
        cached(song.videoId)?.let { return it }
        val found = runCatching { fromLrclib(song) }.getOrNull()
            ?: runCatching { fromYouTube(song) }.getOrNull()
        if (found != null) remember(song.videoId, found)
        return found
    }

    // ---------- LRCLIB ----------

    private fun fromLrclib(song: SavedSong): Lyrics? {
        val (artist, track) = guessArtistAndTrack(song.title, song.artist)
        val tries = buildList {
            if (artist.isNotBlank()) add(mapOf("track_name" to track, "artist_name" to artist))
            add(mapOf("q" to listOf(artist, track).filter { it.isNotBlank() }.joinToString(" ")))
            add(mapOf("q" to cleanTitle(song.title)))
            add(mapOf("track_name" to track))
        }.distinct()
        for (params in tries) {
            val records = search(params)
            val best = pick(records, song.durationSec) ?: continue
            val synced = best.str("syncedLyrics")
            val plain = best.str("plainLyrics")
            val lines = when {
                !synced.isNullOrBlank() -> parseLrc(synced)
                !plain.isNullOrBlank() -> plainLines(plain)
                else -> emptyList()
            }
            if (lines.any { it.text.isNotBlank() }) return Lyrics(lines, SOURCE_LRCLIB)
        }
        return null
    }

    private fun search(params: Map<String, String>): List<JsonObject> {
        val url = "https://lrclib.net/api/search".toHttpUrl().newBuilder().apply {
            params.forEach { (k, v) -> addQueryParameter(k, v) }
        }.build()
        val req = okhttp3.Request.Builder().url(url)
            .header("User-Agent", "Akordio (https://github.com/bmpapad81/akordio)")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string() ?: return emptyList()
            val arr = json.parseToJsonElement(body) as? JsonArray ?: return emptyList()
            return arr.mapNotNull { it as? JsonObject }
        }
    }

    /** The record whose length matches the video, preferring one with timed lines. */
    private fun pick(records: List<JsonObject>, durationSec: Long): JsonObject? {
        val usable = records.filter {
            it["instrumental"]?.jsonPrimitive?.booleanOrNull != true &&
                (!it.str("syncedLyrics").isNullOrBlank() || !it.str("plainLyrics").isNullOrBlank())
        }
        fun diff(o: JsonObject): Double {
            val d = o["duration"]?.jsonPrimitive?.doubleOrNull ?: return 999.0
            return if (durationSec > 0) abs(d - durationSec) else 0.0
        }
        val close = usable.filter { diff(it) <= 12.0 }
        return close.sortedWith(
            compareBy<JsonObject> { if (it.str("syncedLyrics").isNullOrBlank()) 1 else 0 }.thenBy { diff(it) }
        ).firstOrNull()
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { it.isString }?.content

    // ---------- YouTube subtitles ----------

    private fun fromYouTube(song: SavedSong): Lyrics? {
        YouTubeRepo.init()
        val info = StreamInfo.getInfo(ServiceList.YouTube, song.url)
        val subs = info.subtitles
        if (subs.isEmpty()) return null
        val chosen = subs.sortedWith(
            compareBy({ if (it.isAutoGenerated) 1 else 0 }, { if (it.languageTag.startsWith("el")) 0 else 1 })
        ).first()
        val url = chosen.content.replace(Regex("&fmt=[^&]*"), "") + "&fmt=srv1"
        val xml = NewPipe.getDownloader().get(url).responseBody()
        val lines = parseSrv1(xml)
        if (lines.count { it.text.isNotBlank() } < 3) return null
        return Lyrics(lines, SOURCE_YOUTUBE + if (chosen.isAutoGenerated) " (αυτόματοι)" else "")
    }

    private fun parseSrv1(xml: String): List<LyricLine> {
        val out = ArrayList<LyricLine>()
        Regex("<text start=\"([\\d.]+)\"[^>]*>(.*?)</text>", RegexOption.DOT_MATCHES_ALL).findAll(xml).forEach { m ->
            val t = m.groupValues[1].toFloatOrNull() ?: return@forEach
            unescape(unescape(m.groupValues[2])).replace(Regex("<[^>]+>"), "").split('\n').forEach { raw ->
                val text = cleanCaption(raw)
                if (text.isNotEmpty() && out.lastOrNull()?.text != text) out.add(LyricLine(t, text))
            }
        }
        return out
    }

    private fun cleanCaption(s: String): String = s
        .replace(Regex("\\[[^\\]]*\\]|\\([^)]*(μουσική|music|Μουσική|Music)[^)]*\\)"), " ")
        .replace(Regex("[♪♫♬]"), " ")
        .replace(Regex("^\\s*[-–]\\s*"), "")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun unescape(s: String): String = s
        .replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")
        .replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ")
        .replace(Regex("&#(\\d+);")) { it.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: "" }
        .replace("&amp;", "&")

    // ---------- text helpers ----------

    /** Lyrics typed or pasted by the user. LRC text with [mm:ss] times keeps its timing. */
    fun fromPasted(text: String): Lyrics? {
        val lrc = parseLrc(text)
        val lines = if (lrc.count { it.text.isNotBlank() } >= 3) lrc else plainLines(text)
        return if (lines.any { it.text.isNotBlank() }) Lyrics(lines, SOURCE_PASTED) else null
    }

    private val stamp = Regex("\\[(\\d{1,2}):(\\d{1,2}(?:[.:]\\d{1,3})?)]")

    fun parseLrc(text: String): List<LyricLine> {
        val out = ArrayList<LyricLine>()
        for (raw in text.lines()) {
            var rest = raw.trim()
            val times = ArrayList<Float>()
            while (true) {
                val m = stamp.find(rest)?.takeIf { it.range.first == 0 } ?: break
                val sec = m.groupValues[2].replace(':', '.').toFloatOrNull() ?: break
                times.add(m.groupValues[1].toInt() * 60f + sec)
                rest = rest.substring(m.range.last + 1).trimStart()
            }
            // drop word-level <mm:ss.xx> tags of "enhanced" LRC
            val words = rest.replace(Regex("<\\d{1,2}:\\d{2}(?:\\.\\d{1,3})?>"), "").replace(Regex("\\s+"), " ").trim()
            times.forEach { out.add(LyricLine(it, words)) }
        }
        return out.sortedBy { it.time }
    }

    fun plainLines(text: String): List<LyricLine> {
        val out = ArrayList<LyricLine>()
        for (raw in text.lines()) {
            val t = raw.replace(Regex("\\s+"), " ").trim()
            if (t.isEmpty() && (out.isEmpty() || out.last().text.isEmpty())) continue
            out.add(LyricLine(null, t))
        }
        while (out.isNotEmpty() && out.last().text.isEmpty()) out.removeAt(out.size - 1)
        return out
    }

    fun cleanTitle(t: String): String = t
        .replace(Regex("\\([^)]*\\)|\\[[^\\]]*]|【[^】]*】"), " ")
        .replace(Regex("(?i)\\b(official|video|videoclip|clip|lyrics?|lyric video|audio|hd|hq|4k|remastered|music video)\\b"), " ")
        .replace(Regex("(?i)\\b(στίχοι|επίσημο|βίντεο)\\b"), " ")
        .replace(Regex("(?i)\\s(ft\\.?|feat\\.?|featuring)\\s.*$"), " ")
        .replace(Regex("[\"“”«»|/]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim(' ', '-', '–', '—')

    private fun guessArtistAndTrack(title: String, uploader: String): Pair<String, String> {
        val clean = cleanTitle(title)
        val parts = clean.split(Regex("\\s+[-–—]\\s+"), limit = 2)
        if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) return parts[0].trim() to parts[1].trim()
        val artist = uploader
            .replace(Regex("(?i)\\s*-\\s*topic$"), "")
            .replace(Regex("(?i)vevo$"), "")
            .replace(Regex("(?i)\\s*(official|music)$"), "")
            .trim()
        return artist to clean
    }
}
