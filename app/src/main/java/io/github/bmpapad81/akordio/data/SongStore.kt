package io.github.bmpapad81.akordio.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** What is kept on the phone per song: only the chords and beat times (a few KB). Never audio. */
@Serializable
data class SavedSong(
    val videoId: String,
    val url: String,
    val title: String,
    val artist: String,
    val durationSec: Long,
    val thumbnail: String? = null,
    val bpm: Float,
    val key: String,
    val downbeat: Int,
    val beats: List<Float>,
    val chords: List<String>,
    val savedAt: Long,
    val analyzerVersion: Int = ANALYZER_VERSION,
)

const val ANALYZER_VERSION = 1

class SongStore(context: Context) {
    private val dir = File(context.filesDir, "songs").apply { mkdirs() }
    private val json = Json { ignoreUnknownKeys = true }

    private fun file(id: String) = File(dir, id.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".json")

    fun get(videoId: String): SavedSong? = runCatching {
        val f = file(videoId)
        if (!f.exists()) null else json.decodeFromString(SavedSong.serializer(), f.readText())
    }.getOrNull()?.takeIf { it.analyzerVersion == ANALYZER_VERSION }

    fun save(song: SavedSong) {
        file(song.videoId).writeText(json.encodeToString(SavedSong.serializer(), song))
    }

    fun recent(limit: Int = 30): List<SavedSong> =
        dir.listFiles { f -> f.extension == "json" }.orEmpty()
            .sortedByDescending { it.lastModified() }
            .take(limit)
            .mapNotNull { f -> runCatching { json.decodeFromString(SavedSong.serializer(), f.readText()) }.getOrNull() }
}
