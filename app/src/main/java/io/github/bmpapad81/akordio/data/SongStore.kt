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
    /** Per beat, likeliest chords with percentages ("Bm:58,D:27,G:9"); empty for older songs. */
    val alts: List<String> = emptyList(),
    /** The chords as the analysis found them, kept once the user corrects any. */
    val original: List<String>? = null,
    /** How the chords were found: "ai" (ChordMini) or "classic". */
    val method: String = "classic",
    /** Beats in a bar (4, 3, 7…). */
    val meter: Int = 4,
    /** Per beat, the chord with its colour ("Am7", "Gsus4") from the AI; empty for older songs. */
    val detail: List<String> = emptyList(),
) {
    /** The chord to show at beat [i]: with [detailed], its colour when the analysis found one. */
    fun shown(i: Int, detailed: Boolean): String =
        io.github.bmpapad81.akordio.music.Music.display(chords[i], detail.getOrNull(i), detailed)

    /** Beats in a bar, kept to what the screens can draw. */
    val barBeats: Int get() = meter.coerceIn(2, 9)

    /** True for beats whose chord the user has corrected. */
    fun isEdited(i: Int): Boolean = original != null && i in chords.indices && i in original.indices && chords[i] != original[i]
    val editCount: Int get() = if (original == null) 0 else chords.indices.count { isEdited(it) }
}

const val ANALYZER_VERSION = 2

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

    fun delete(videoId: String) { file(videoId).delete() }

    fun all(): List<SavedSong> = recent(Int.MAX_VALUE)

    fun recent(limit: Int = 30): List<SavedSong> =
        dir.listFiles { f -> f.extension == "json" }.orEmpty()
            .sortedByDescending { it.lastModified() }
            .take(limit)
            .mapNotNull { f -> runCatching { json.decodeFromString(SavedSong.serializer(), f.readText()) }.getOrNull() }
}
