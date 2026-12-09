package io.github.bmpapad81.akordio.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Everything the user has in the app, in one file. Never any audio. */
@Serializable
data class Backup(
    val app: String = "Akordio",
    val format: Int = 1,
    val createdAt: Long,
    val songs: List<SavedSong>,
    val library: Library,
    val settings: Settings,
) {
    val editCount: Int get() = songs.sumOf { it.editCount }

    companion object {
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        fun encode(b: Backup): String = json.encodeToString(serializer(), b)

        /** Null when the text is not an Akordio backup. */
        fun decode(text: String): Backup? = runCatching { json.decodeFromString(serializer(), text) }
            .getOrNull()?.takeIf { it.app == "Akordio" }
    }
}
