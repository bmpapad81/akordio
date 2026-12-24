package io.github.bmpapad81.akordio.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
data class SongList(
    val id: String,
    val name: String,
    val videoIds: List<String> = emptyList(),
)

@Serializable
data class Library(
    val favorites: List<String> = emptyList(),
    val lists: List<SongList> = emptyList(),
    /** Songs taken off the Home "Πρόσφατα" list; they stay in the Library history. */
    val hiddenRecent: List<String> = emptyList(),
    /** Songs kept out of "Όλα τα τραγούδια"; they stay in favourites and lists. */
    val hiddenAll: List<String> = emptyList(),
    /** Songs opened lately, newest first, for "Συνέχισε". */
    val opened: List<String> = emptyList(),
)

/** Favourites and song lists, kept in one small file on the phone. */
class LibraryStore(context: Context) {
    private val file = File(context.filesDir, "library.json")
    private val json = Json { ignoreUnknownKeys = true }

    fun load(): Library = runCatching {
        if (file.exists()) json.decodeFromString(Library.serializer(), file.readText()) else Library()
    }.getOrElse { Library() }

    fun save(lib: Library) {
        file.writeText(json.encodeToString(Library.serializer(), lib))
    }

    companion object {
        fun newId(): String = UUID.randomUUID().toString().take(8)
    }
}
