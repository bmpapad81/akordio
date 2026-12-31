package io.github.bmpapad81.akordio

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.bmpapad81.akordio.analysis.AnalysisResult
import io.github.bmpapad81.akordio.analysis.Analyzer
import io.github.bmpapad81.akordio.analysis.BeatThis
import io.github.bmpapad81.akordio.analysis.ChordNet
import io.github.bmpapad81.akordio.audio.AudioDecoder
import io.github.bmpapad81.akordio.data.Backup
import io.github.bmpapad81.akordio.data.Library
import io.github.bmpapad81.akordio.data.MicSongs
import io.github.bmpapad81.akordio.data.UpdateInfo
import io.github.bmpapad81.akordio.data.Updates
import io.github.bmpapad81.akordio.data.Lyrics
import io.github.bmpapad81.akordio.data.PdfOptions
import io.github.bmpapad81.akordio.data.Settings
import io.github.bmpapad81.akordio.data.SettingsStore
import io.github.bmpapad81.akordio.data.LyricsRepo
import io.github.bmpapad81.akordio.data.LibraryStore
import io.github.bmpapad81.akordio.data.AnalysisMethod
import io.github.bmpapad81.akordio.data.SavedSong
import io.github.bmpapad81.akordio.data.SongList
import io.github.bmpapad81.akordio.data.SongItem
import io.github.bmpapad81.akordio.data.SongStore
import io.github.bmpapad81.akordio.data.YouTubeRepo
import io.github.bmpapad81.akordio.music.ChordSummary
import io.github.bmpapad81.akordio.music.KeyId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The three bottom tabs. */
enum class Tab { Home, Tools, Settings }

/** What the song list on the Songs tab shows. */
sealed interface SongFilter {
    data object All : SongFilter
    data object Favorites : SongFilter
    data class InList(val listId: String) : SongFilter
    /** Songs kept out of "Όλα". */
    data object Hidden : SongFilter
}

enum class SongSort(val label: String) {
    Recent("Πρόσφατα"),
    Title("Τίτλος"),
    Artist("Καλλιτέχνης"),
    Key("Τονικότητα"),
}

/** Puts [v] back at index [i] (or the end), unless it is already there. */
private fun <T> List<T>.putBack(i: Int, v: T): List<T> =
    if (v in this) this else toMutableList().apply { add(i.coerceIn(0, size), v) }

sealed interface Screen {
    /** The main tabs, chosen with the bottom bar. */
    data object Home : Screen
    data class Analyzing(val item: SongItem) : Screen
    data class Player(val song: SavedSong) : Screen
}

/** Looking for lyrics before the chord-sheet preview opens. */
sealed interface PdfState {
    data object Idle : PdfState
    data class Searching(val song: SavedSong, val transpose: Int, val capo: Int) : PdfState
    data class NotFound(val song: SavedSong, val transpose: Int, val capo: Int) : PdfState
    data class Paste(val song: SavedSong, val transpose: Int, val capo: Int) : PdfState
}

/** The chord-sheet preview: what the sheet is made from and what is shown on it. */
data class PdfPreview(val song: SavedSong, val transpose: Int, val capo: Int, val lyrics: Lyrics?, val options: PdfOptions)

const val BLOCKED_TEXT = "Το YouTube σταμάτησε προσωρινά τις αιτήσεις από αυτό το δίκτυο. Δοκίμασε σε λίγα λεπτά ή με δεδομένα κινητού."

data class AnalysisState(
    val title: String = "",
    val artist: String = "",
    /** 0 = reading the audio, 1 = rhythm, 2 = chords, 3 = key, 4 = done. */
    val step: Int = 0,
    val fraction: Float = 0f,
    val bpm: Float? = null,
    val error: String? = null,
    /** The song being analysed, or null when nothing runs. */
    val item: SongItem? = null,
    /** The finished song, until it is opened or the card is closed. */
    val done: SavedSong? = null,
    /** YouTube blocked this network for a while: seconds until the next try, by itself. */
    val retryIn: Int? = null,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val store = SongStore(app)
    private val libStore = LibraryStore(app)

    var tab by mutableStateOf(Tab.Home)
    var library by mutableStateOf(Library())
        private set
    /** Every analysed song on the phone, newest first. */
    var allSongs by mutableStateOf<List<SavedSong>>(emptyList())
        private set
    private var returnTo: Screen = Screen.Home

    var screen by mutableStateOf<Screen>(Screen.Home)
        private set
    var query by mutableStateOf("")
    var results by mutableStateOf<List<SongItem>>(emptyList())
        private set
    var searching by mutableStateOf(false)
        private set
    var searchError by mutableStateOf<String?>(null)
        private set
    var recent by mutableStateOf<List<SavedSong>>(emptyList())
        private set

    private val ui = app.getSharedPreferences("ui", android.content.Context.MODE_PRIVATE)

    /** Songs tab: all songs, favourites, or one list. */
    var filter by mutableStateOf<SongFilter>(SongFilter.All)
    var sort by mutableStateOf(runCatching { SongSort.valueOf(ui.getString("sort", null) ?: "") }.getOrDefault(SongSort.Recent))
        private set

    fun changeSort(s: SongSort) {
        sort = s
        ui.edit().putString("sort", s.name).apply()
    }

    /** The last searches, newest first. */
    var recentSearches by mutableStateOf(ui.getString("searches", "")!!.split('\n').filter { it.isNotBlank() })
        private set

    private fun rememberSearch(q: String) {
        recentSearches = (listOf(q) + recentSearches.filterNot { it.equals(q, ignoreCase = true) }).take(8)
        ui.edit().putString("searches", recentSearches.joinToString("\n")).apply()
    }

    fun forgetSearch(q: String) {
        recentSearches = recentSearches - q
        ui.edit().putString("searches", recentSearches.joinToString("\n")).apply()
    }

    /** True while the search is open; the bottom bar steps aside for it. */
    var searchOpen by mutableStateOf(false)

    fun clearSearch() {
        query = ""
        results = emptyList()
        searchError = null
    }

    /** A YouTube link the user copied and closed with ✕; it is not offered again. */
    var dismissedLink by mutableStateOf(ui.getString("dismissedLink", null))
        private set

    fun dismissLink(link: String) {
        dismissedLink = link
        ui.edit().putString("dismissedLink", link).apply()
    }

    /** The songs of the page that is open: a list and favourites keep their own order. */
    fun visibleSongs(): List<SavedSong> = when (val f = filter) {
        SongFilter.All -> shownInAll()
        SongFilter.Favorites -> library.favorites.mapNotNull { song(it) }
        is SongFilter.InList -> library.lists.firstOrNull { it.id == f.listId }?.videoIds?.mapNotNull { song(it) } ?: emptyList()
        SongFilter.Hidden -> library.hiddenAll.mapNotNull { song(it) }
    }

    /** "Μόνο εύκολα" under "Όλα τα τραγούδια". */
    var easyOnly by mutableStateOf(ui.getBoolean("easyOnly", false))
        private set

    fun toggleEasy() {
        easyOnly = !easyOnly
        ui.edit().putBoolean("easyOnly", easyOnly).apply()
    }

    /** The key picked on the circle of keys (order "Τονικότητα"), or null for all keys. */
    var keyPick by mutableStateOf<KeyId?>(null)

    /** "Όλα τα τραγούδια": every song but the hidden ones, in the chosen order. */
    fun shownInAll(): List<SavedSong> {
        val hidden = library.hiddenAll.toSet()
        var songs = allSongs.filter { it.videoId !in hidden }
        if (easyOnly) songs = songs.filter { summary(it).difficulty == 1 }
        return when (sort) {
            SongSort.Recent -> songs.sortedByDescending { it.savedAt }
            SongSort.Title -> songs.sortedBy { it.title.lowercase() }
            SongSort.Artist -> songs.sortedBy { it.artist.lowercase() }
            SongSort.Key -> {
                val pick = keyPick
                if (pick == null) {
                    // round the circle of fifths from C; a minor key right after its relative major
                    songs.sortedBy { s ->
                        KeyId.of(s.key)?.let { k -> (if (k.minor) (k.root + 3) % 12 else k.root) * 7 % 12 * 2 + if (k.minor) 1 else 0 } ?: 99
                    }
                } else {
                    // the picked key first, then the keys that sit well next to it
                    val related = pick.related()
                    songs.mapNotNull { s ->
                        val k = KeyId.of(s.key)
                        val rank = if (k == pick) 0 else related.indexOf(k).takeIf { it >= 0 }?.plus(1)
                        rank?.let { s to it }
                    }.sortedBy { it.second }.map { it.first }
                }
            }
        }
    }

    /** How many songs there are in each key, for the circle of keys. */
    fun keyCounts(): Map<KeyId, Int> {
        val hidden = library.hiddenAll.toSet()
        return allSongs.filter { it.videoId !in hidden }.mapNotNull { KeyId.of(it.key) }.groupingBy { it }.eachCount()
    }

    private val summaries = HashMap<String, Pair<List<String>, ChordSummary>>()

    /** The first chords, their count and how hard the song is; worked out once per song. */
    fun summary(song: SavedSong): ChordSummary {
        summaries[song.videoId]?.let { (chords, sum) -> if (chords === song.chords) return sum }
        val sum = ChordSummary.of(song.chords)
        summaries[song.videoId] = song.chords to sum
        return sum
    }

    /** "Συνέχισε": the songs opened lately, or the newest ones before anything was opened. */
    fun continueSongs(): List<SavedSong> {
        val hidden = library.hiddenAll.toSet()
        val opened = library.opened.mapNotNull { song(it) }.filter { it.videoId !in hidden }
        val more = allSongs.filter { it.videoId !in hidden && opened.none { o -> o.videoId == it.videoId } }
        return (opened + more).take(10)
    }

    fun isHidden(id: String) = id in library.hiddenAll

    /** True when the song is in favourites or in a list, so hiding it from "Όλα" loses nothing. */
    fun isKept(id: String) = id in library.favorites || library.lists.any { id in it.videoIds }

    /** Keeps a song out of "Όλα"; it stays in favourites and lists, and on the phone. */
    fun hideFromAll(id: String) {
        if (id in library.hiddenAll) return
        updateLibrary { it.copy(hiddenAll = listOf(id) + it.hiddenAll) }
        homeUndo = HomeUndo("Κρύφτηκε από τα «Όλα»") { updateLibrary { it.copy(hiddenAll = it.hiddenAll - id) } }
    }

    fun showInAll(id: String) {
        val index = library.hiddenAll.indexOf(id)
        if (index < 0) return
        updateLibrary { it.copy(hiddenAll = it.hiddenAll - id) }
        homeUndo = HomeUndo("Φαίνεται ξανά στα «Όλα»") { updateLibrary { it.copy(hiddenAll = it.hiddenAll.putBack(index, id)) } }
    }

    fun removeFromFavorites(id: String) {
        val index = library.favorites.indexOf(id)
        if (index < 0) return
        updateLibrary { it.copy(favorites = it.favorites - id) }
        homeUndo = HomeUndo("Βγήκε από τα Αγαπημένα") { updateLibrary { it.copy(favorites = it.favorites.putBack(index, id)) } }
    }

    /** Moves a list one place earlier (-1) or later (+1) among the tiles. */
    fun moveList(listId: String, delta: Int) = updateLibrary { lib ->
        val i = lib.lists.indexOfFirst { it.id == listId }
        val j = i + delta
        if (i < 0 || j !in lib.lists.indices) lib
        else lib.copy(lists = lib.lists.toMutableList().apply { add(j, removeAt(i)) })
    }

    /** Songs on the phone whose title or artist match the search text. */
    fun libraryMatches(q: String): List<SavedSong> {
        val t = q.trim().lowercase()
        if (t.length < 2) return emptyList()
        val plain = strip(t)
        return allSongs.filter { strip(it.title.lowercase()).contains(plain) || strip(it.artist.lowercase()).contains(plain) }.take(5)
    }

    private fun strip(s: String): String =
        java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

    // the analysis belongs to the app, not to this screen: it goes on after "back" closes the app
    private val _analysis = AnalysisRunner.state
    val analysis: StateFlow<AnalysisState> = _analysis.asStateFlow()

    private var job: Job?
        get() = AnalysisRunner.job
        set(v) { AnalysisRunner.job = v }

    private val doneHere: (SavedSong) -> Unit = { song -> finished(song) }
    private val cancelHere: () -> Unit = { cancelAnalysis() }

    init {
        refreshRecent()
        AnalysisRunner.onDone = doneHere
        AnalysisRunner.onCancel = cancelHere
    }

    override fun onCleared() {
        if (AnalysisRunner.onDone === doneHere) AnalysisRunner.onDone = null
        if (AnalysisRunner.onCancel === cancelHere) AnalysisRunner.onCancel = null
        super.onCleared()
    }

    /** A song is analysed and saved: open it if its screen is still open, else show the card on Home. */
    private fun finished(song: SavedSong) {
        unhide(song.videoId)
        refreshRecent()
        if ((screen as? Screen.Analyzing)?.item?.videoId == song.videoId) {
            _analysis.value = AnalysisState()
            openSaved(song)
            if (playWhenAnalysed == song.videoId) autoPlay = true
            playWhenAnalysed = null
        } else {
            _analysis.value = _analysis.value.copy(step = 4, fraction = 1f, bpm = song.bpm, done = song)
        }
    }

    private fun refreshRecent() {
        viewModelScope.launch {
            val (songs, lib) = withContext(Dispatchers.IO) { store.recent(10_000) to libStore.load() }
            allSongs = songs
            library = lib
            recomputeRecent()
        }
    }

    /** Home "Πρόσφατα": newest songs, without the ones the user took off the list. */
    private fun recomputeRecent() {
        val hidden = library.hiddenRecent.toSet()
        recent = allSongs.filter { it.videoId !in hidden }.take(30)
    }

    /** A song opened again comes back to "Πρόσφατα". */
    private fun unhide(videoId: String) {
        if (videoId in library.hiddenRecent) updateLibrary { it.copy(hiddenRecent = it.hiddenRecent - videoId) }
    }

    // ---------- removing from Home ----------

    /** The "Αναίρεση" bar on Home after a removal. */
    class HomeUndo(val message: String, val undo: () -> Unit)

    var homeUndo by mutableStateOf<HomeUndo?>(null)
        private set

    fun dismissHomeUndo() { homeUndo = null }

    fun undoHome() {
        homeUndo?.undo?.invoke()
        homeUndo = null
    }

    /** Takes a song off "Πρόσφατα" only; it stays on the phone, in favourites, lists and history. */
    fun hideFromRecent(videoId: String) {
        updateLibrary { it.copy(hiddenRecent = (it.hiddenRecent + videoId).distinct()) }
        homeUndo = HomeUndo("Αφαιρέθηκε από τα Πρόσφατα") {
            updateLibrary { it.copy(hiddenRecent = it.hiddenRecent - videoId) }
        }
    }

    /** Empties "Πρόσφατα"; the songs stay in the Library history. */
    fun clearRecent() {
        val ids = recent.map { it.videoId }
        if (ids.isEmpty()) return
        updateLibrary { it.copy(hiddenRecent = (it.hiddenRecent + ids).distinct()) }
        homeUndo = HomeUndo("Τα Πρόσφατα άδειασαν") {
            updateLibrary { it.copy(hiddenRecent = it.hiddenRecent - ids.toSet()) }
        }
    }

    /** Deletes a song from the phone: chords, corrections, and its place in favourites and lists. */
    fun deleteSong(videoId: String) {
        val song = allSongs.firstOrNull { it.videoId == videoId } ?: return
        val before = library
        val favIndex = before.favorites.indexOf(videoId)
        val listIndex = before.lists.associate { it.id to it.videoIds.indexOf(videoId) }.filterValues { it >= 0 }
        val hiddenIndex = before.hiddenAll.indexOf(videoId)
        allSongs = allSongs.filterNot { it.videoId == videoId }
        updateLibrary { lib ->
            lib.copy(
                favorites = lib.favorites - videoId,
                lists = lib.lists.map { it.copy(videoIds = it.videoIds - videoId) },
                hiddenRecent = lib.hiddenRecent - videoId,
                hiddenAll = lib.hiddenAll - videoId,
                opened = lib.opened - videoId,
            )
        }
        viewModelScope.launch(Dispatchers.IO) { store.delete(videoId) }
        homeUndo = HomeUndo("Το τραγούδι διαγράφηκε") {
            viewModelScope.launch(Dispatchers.IO) { store.save(song) }
            allSongs = (allSongs + song).sortedByDescending { it.savedAt }
            updateLibrary { lib ->
                lib.copy(
                    favorites = if (favIndex >= 0) lib.favorites.putBack(favIndex, videoId) else lib.favorites,
                    lists = lib.lists.map { l -> listIndex[l.id]?.let { l.copy(videoIds = l.videoIds.putBack(it, videoId)) } ?: l },
                    hiddenAll = if (hiddenIndex >= 0) lib.hiddenAll.putBack(hiddenIndex, videoId) else lib.hiddenAll,
                )
            }
        }
    }

    fun song(id: String): SavedSong? = allSongs.firstOrNull { it.videoId == id }

    /** Keeps a recording of the microphone in Τραγούδια, like any song. */
    fun saveMicSong(song: SavedSong) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.save(song) }
            refreshRecent()
        }
    }

    /** A song shared from a recognition app: its YouTube link opens, anything else becomes a search. */
    fun openShared(text: String) {
        val link = Regex("https?://\\S+").findAll(text).map { it.value }.firstOrNull { YouTubeRepo.isLink(it) }
        if (link != null) { openLink(link); return }
        var q = text.replace(Regex("https?://\\S+"), " ")
        q = q.substringAfter("discover ", q).substringAfter("ανακάλυψα ", q)
        q = q.replace(Regex("(?i)\\b(shazam|with|using|με το)\\b"), " ").replace(Regex("[\\s.:!]+"), " ").trim()
        if (q.isEmpty()) return
        screen = Screen.Home
        tab = Tab.Home
        query = q
        searchOpen = true
        search()
    }

    private fun updateLibrary(change: (Library) -> Library) {
        val next = change(library)
        library = next
        recomputeRecent()
        viewModelScope.launch(Dispatchers.IO) { libStore.save(next) }
    }

    fun isFavorite(id: String) = id in library.favorites

    fun toggleFavorite(id: String) = updateLibrary { lib ->
        lib.copy(favorites = if (id in lib.favorites) lib.favorites - id else listOf(id) + lib.favorites)
    }

    fun createList(name: String, firstSong: String? = null) = updateLibrary { lib ->
        lib.copy(lists = lib.lists + SongList(LibraryStore.newId(), name, listOfNotNull(firstSong)))
    }

    fun addToList(listId: String, songId: String) = updateLibrary { lib ->
        lib.copy(lists = lib.lists.map { if (it.id == listId && songId !in it.videoIds) it.copy(videoIds = it.videoIds + songId) else it })
    }

    fun removeFromList(listId: String, songId: String) {
        val index = library.lists.firstOrNull { it.id == listId }?.videoIds?.indexOf(songId) ?: -1
        if (index < 0) return
        updateLibrary { lib ->
            lib.copy(lists = lib.lists.map { if (it.id == listId) it.copy(videoIds = it.videoIds - songId) else it })
        }
        homeUndo = HomeUndo("Βγήκε από τη λίστα") {
            updateLibrary { lib ->
                lib.copy(lists = lib.lists.map { if (it.id == listId) it.copy(videoIds = it.videoIds.putBack(index, songId)) else it })
            }
        }
    }

    /** Moves a song inside a list, for the order of a rehearsal or a gig. */
    fun moveInList(listId: String, from: Int, to: Int) = updateLibrary { lib ->
        lib.copy(lists = lib.lists.map { l ->
            if (l.id != listId || from !in l.videoIds.indices || to !in l.videoIds.indices) l
            else l.copy(videoIds = l.videoIds.toMutableList().apply { add(to, removeAt(from)) })
        })
    }

    fun renameList(listId: String, name: String) = updateLibrary { lib ->
        lib.copy(lists = lib.lists.map { if (it.id == listId) it.copy(name = name) else it })
    }

    fun deleteList(listId: String) {
        val before = library
        val list = before.lists.firstOrNull { it.id == listId } ?: return
        val index = before.lists.indexOf(list)
        updateLibrary { lib -> lib.copy(lists = lib.lists.filterNot { it.id == listId }) }
        if ((filter as? SongFilter.InList)?.listId == listId) filter = SongFilter.All
        homeUndo = HomeUndo("Η λίστα «${list.name}» διαγράφηκε") {
            updateLibrary { lib -> lib.copy(lists = lib.lists.toMutableList().apply { add(index.coerceIn(0, size), list) }) }
        }
    }

    // ---------- playing a list in order ----------

    /** Songs of the list being played (the queue), and where we are in it. */
    var queue by mutableStateOf<List<String>>(emptyList())
        private set
    var queuePos by mutableStateOf(0)
        private set
    /** Name of the list the queue came from: "Αγαπημένα" or the list's own name. */
    var queueName by mutableStateOf<String?>(null)
        private set

    /** Opens a list from its first song (or from [start]); the next one opens when a video ends. */
    fun playList(listId: String, shuffle: Boolean = false, start: String? = null) {
        val list = library.lists.firstOrNull { it.id == listId } ?: return
        playIds(list.videoIds, shuffle, list.name, start)
    }

    fun playFavorites(shuffle: Boolean = false, start: String? = null) = playIds(library.favorites, shuffle, "Αγαπημένα", start)

    private fun playIds(all: List<String>, shuffle: Boolean, name: String, start: String? = null) {
        val ids = all.filter { song(it) != null }
        if (ids.isEmpty()) return
        queue = if (shuffle) ids.shuffled() else ids
        queueName = name
        queuePos = start?.let { queue.indexOf(it) }?.takeIf { it >= 0 } ?: 0
        song(queue[queuePos])?.let { openSaved(it, keepQueue = true) }
        // "Παίξε" on a list starts at once; a song tapped in the list waits for ▶
        autoPlay = start == null
    }

    /** A song tapped inside Αγαπημένα or a list: it plays as part of that list. */
    fun openInContext(song: SavedSong) {
        when (val f = filter) {
            SongFilter.Favorites -> playFavorites(start = song.videoId)
            is SongFilter.InList -> playList(f.listId, start = song.videoId)
            else -> openSaved(song)
        }
    }

    /** True while the songs of a list play one after the other. */
    val playingList: Boolean get() = queue.isNotEmpty()

    val hasPrev: Boolean get() = queue.isNotEmpty() && queuePos > 0
    val hasNextInQueue: Boolean get() = queue.isNotEmpty() && queuePos + 1 < queue.size

    /** The song after this one in the queue, if any. */
    val queueNext: SavedSong? get() = if (hasNextInQueue) song(queue[queuePos + 1]) else null

    fun songAt(i: Int): SavedSong? = queue.getOrNull(i)?.let { song(it) }

    /** ⏮ / ⏭ and a tap in the queue: that song of the list opens and plays. */
    fun jumpTo(i: Int) {
        if (i !in queue.indices) return
        countJob?.cancel(); countdown = null
        queuePos = i
        song(queue[i])?.let { openSaved(it, keepQueue = true); autoPlay = true }
    }

    fun prevSong() { if (hasPrev) jumpTo(queuePos - 1) }

    /** ⏭: the next song of the list, or the related one from YouTube when there is no list left. */
    fun nextSong() {
        if (hasNextInQueue) jumpTo(queuePos + 1) else if (upNext != null) playNext()
    }

    /** ⇄ in the queue: the songs still to come in a new order. */
    fun shuffleRest() {
        if (queuePos + 2 > queue.size) return
        queue = queue.take(queuePos + 1) + queue.drop(queuePos + 1).shuffled()
        song(queue[queuePos])?.let { nextFor = null; prepareNext(it) }
    }

    /** The video of the song screen ended: on to the next song of the list, else the related one. */
    fun songEnded() {
        if (hasNextInQueue) { jumpTo(queuePos + 1); return }
        if (settings.autoNext && upNext != null && countdown == null) {
            countJob = viewModelScope.launch {
                for (i in 5 downTo 1) { countdown = i; kotlinx.coroutines.delay(1000) }
                countdown = null
                playNext()
            }
        }
    }

    fun search() {
        val q = query.trim()
        if (q.isEmpty()) return
        if (YouTubeRepo.isLink(q)) {
            openLink(q)
            return
        }
        searching = true
        searchError = null
        viewModelScope.launch {
            try {
                rememberSearch(q)
                results = withContext(Dispatchers.IO) { YouTubeRepo.search(q) }
                if (results.isEmpty()) searchError = "Δεν βρέθηκε κάτι. Δοκίμασε άλλες λέξεις."
            } catch (e: Exception) {
                searchError = "Η αναζήτηση απέτυχε: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                searching = false
            }
        }
    }

    fun openLink(url: String) {
        viewModelScope.launch {
            val id = try {
                withContext(Dispatchers.IO) { YouTubeRepo.init(); YouTubeRepo.idOf(url.trim()) }
            } catch (e: Exception) {
                searchError = "Αυτό δεν μοιάζει με link τραγουδιού του YouTube"
                return@launch
            }
            open(SongItem(url.trim(), id, "", "", 0, null))
        }
    }

    fun openSaved(song: SavedSong, keepQueue: Boolean = false) {
        if (!keepQueue) { queue = emptyList(); queueName = null }
        unhide(song.videoId)
        if (library.opened.firstOrNull() != song.videoId) {
            updateLibrary { it.copy(opened = (listOf(song.videoId) + (it.opened - song.videoId)).take(20)) }
        }
        returnTo = Screen.Home
        screen = Screen.Player(song)
        autoPlay = false
        prepareNext(song)
    }

    fun open(item: SongItem) {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { store.get(item.videoId) }
            if (saved != null) {
                openSaved(saved)
            } else if (_analysis.value.item?.videoId == item.videoId && _analysis.value.error == null) {
                // already being analysed: show its progress
                screen = Screen.Analyzing(item)
            } else {
                startAnalysis(item)
            }
        }
    }

    /** Analyses the song again; with [keepEdits] the user's corrections are put back on the new beats. */
    fun reanalyze(song: SavedSong, keepEdits: Boolean = false, method: AnalysisMethod = settings.analysisMethod, show: Boolean = true) {
        startAnalysis(
            SongItem(song.url, song.videoId, song.title, song.artist, song.durationSec, song.thumbnail),
            keepFrom = song.takeIf { keepEdits && it.editCount > 0 },
            method = method,
            show = show,
        )
    }

    /**
     * Reads the song from YouTube and finds its beats and chords; nothing is saved here.
     * [report] gets the step (0 reading, 1 rhythm, 2 chords, 3 key) and how far it is.
     */
    private fun analyzeSong(
        item: SongItem, method: AnalysisMethod,
        onInfo: (String, String) -> Unit = { _, _ -> },
        report: (Int, Float) -> Unit = { _, _ -> },
    ): SavedSong {
            val audio = YouTubeRepo.audioFor(item.url)
            onInfo(audio.item.title, audio.item.artist)
            val bytes = YouTubeRepo.readAudio(audio.audioUrl) { f ->
                report(0, f * 0.6f)
            }
            // the AI model; if it can't start on this phone, the classic method takes over
            val net = if (method == AnalysisMethod.Ai) runCatching { ChordNet(getApplication<Application>()) }.getOrNull() else null
            // the AI for the beats and bars goes with the AI for the chords
            val beat = if (net != null) runCatching { BeatThis(getApplication<Application>()) }.getOrNull() else null
            var usedAi = net != null
            // a long video (a mix of an hour or two) is decoded and analysed a part at a time
            val maxPart = AudioDecoder.PART_SECONDS * Analyzer.SAMPLE_RATE
            val partsGuess = maxOf(1, kotlin.math.ceil(audio.item.durationSec.toDouble() / AudioDecoder.PART_SECONDS).toInt())
            val parts = ArrayList<Pair<AnalysisResult, Float>>()
            val result = try {
                AudioDecoder.decodeInParts(bytes, Analyzer.SAMPLE_RATE, maxPart, { f ->
                    if (parts.isEmpty()) report(0, 0.6f + f * 0.4f / partsGuess)
                }) { samples, start ->
                    val k = parts.size
                    val onProgress = Analyzer.Progress { step, f ->
                        report(step, ((k + f) / maxOf(partsGuess, k + 1)).coerceAtMost(1f))
                    }
                    val part = try {
                        try {
                            Analyzer().analyze(samples, onProgress, net, beat)
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            if (net == null) throw e
                            usedAi = false
                            Analyzer().analyze(samples, onProgress, null)
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // a few seconds at the very end of a long mix may be too short to analyse
                        if (k == 0) throw e else null
                    }
                    if (part != null) parts.add(part to start.toFloat() / Analyzer.SAMPLE_RATE)
                }
                if (parts.isEmpty()) throw IllegalStateException("Δεν βρέθηκε ήχος στο τραγούδι")
                Analyzer.join(parts)
            } finally {
                net?.close()
                beat?.close()
            }
            return SavedSong(
                videoId = audio.item.videoId,
                url = audio.item.url,
                title = audio.item.title,
                artist = audio.item.artist,
                durationSec = audio.item.durationSec,
                thumbnail = audio.item.thumbnail ?: item.thumbnail,
                bpm = result.bpm,
                key = result.key,
                downbeat = result.downbeat,
                beats = result.beats.toList(),
                chords = result.chords,
                savedAt = System.currentTimeMillis(),
                alts = result.alts,
                method = if (usedAi) "ai" else "classic",
                meter = result.meter,
                detail = result.detail,
            )
    }

    /**
     * Analyses a song. It goes on in the background when the user leaves the analysis screen;
     * Home shows its progress, and the song opens by itself only if its screen is still open.
     */
    private fun startAnalysis(item: SongItem, keepFrom: SavedSong? = null, method: AnalysisMethod = settings.analysisMethod, show: Boolean = true) {
        job?.cancel()
        queue = emptyList()
        if (screen is Screen.Player) clearNext()
        if (show) screen = Screen.Analyzing(item)
        _analysis.value = AnalysisState(title = item.title, artist = item.artist, item = item)
        AnalysisService.start(getApplication())
        // one analysis at a time: the next song's, in the background, makes way
        nextJob?.cancel()
        upNext?.let { if (it.ready == null) upNext = UpNext(it.item) }
        job = AnalysisRunner.scope.launch {
            try {
                // YouTube may block this network for a while: try again by itself, after 40″, 2′ and 5′
                val waits = listOf(40, 120, 300)
                var attempt = 0
                var fresh: SavedSong
                while (true) {
                    try {
                        fresh = analyzeSong(
                            item, method,
                            onInfo = { t, a -> _analysis.value = _analysis.value.copy(title = t, artist = a) },
                            report = { st, f -> _analysis.value = _analysis.value.copy(step = st, fraction = f, retryIn = null) },
                        )
                        break
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        if (!YouTubeRepo.isBlock(e) || attempt >= waits.size) throw e
                        var left = waits[attempt++]
                        retryNow.tryReceive()
                        while (left > 0) {
                            _analysis.value = _analysis.value.copy(retryIn = left, step = 0, fraction = 0f)
                            if (kotlinx.coroutines.withTimeoutOrNull(1000) { retryNow.receive() } != null) break
                            left--
                        }
                        _analysis.value = _analysis.value.copy(retryIn = null)
                    }
                }
                val song = fresh.let { if (keepFrom != null) carryEdits(keepFrom, it) else it }
                withContext(Dispatchers.IO) { store.save(song) }
                withContext(Dispatchers.Main) {
                    val live = AnalysisRunner.onDone
                    if (live != null) live(song)
                    else _analysis.value = _analysis.value.copy(step = 4, fraction = 1f, bpm = song.bpm, done = song)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: OutOfMemoryError) {
                _analysis.value = _analysis.value.copy(error = "Δεν χωράει στη μνήμη του κινητού. Κλείσε άλλες εφαρμογές και δοκίμασε ξανά.")
            } catch (e: Throwable) {
                _analysis.value = _analysis.value.copy(
                    retryIn = null,
                    error = if (YouTubeRepo.isBlock(e)) BLOCKED_TEXT else e.message ?: e.javaClass.simpleName,
                )
            } finally {
                // the next song's analysis, paused for this one, goes on
                val me = coroutineContext[Job]
                withContext(kotlinx.coroutines.NonCancellable + Dispatchers.Main) { resumeNext(me) }
            }
        }
    }

    /** "Δοκίμασε τώρα" while the analysis waits for YouTube. */
    private val retryNow = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)
    fun retryAnalysisNow() { retryNow.trySend(Unit) }

    private fun resumeNext(finished: Job?) {
        // a newer analysis of the user is still running: the next song waits for it
        if (job !== finished && job?.isActive == true) return
        val n = upNext ?: return
        if (n.ready != null || n.fraction != null || nextJob?.isActive == true) return
        nextJob = viewModelScope.launch { choose(n.item) }
    }

    /** Leaves the song or analysis screen; an analysis goes on in the background. */
    fun back() {
        if (screen is Screen.Player) { queue = emptyList(); queueName = null; clearNext() }
        screen = if (screen is Screen.Player) returnTo else Screen.Home
        returnTo = Screen.Home
        refreshRecent()
    }

    /** "Ακύρωση" on the analysis screen or card. */
    fun cancelAnalysis() {
        job?.cancel()
        job = null
        _analysis.value = AnalysisState()
        if (screen is Screen.Analyzing) screen = Screen.Home
    }

    /** Opens the analysis screen from the card on Home, or the finished song. */
    fun openAnalysis() {
        val st = _analysis.value
        st.done?.let { _analysis.value = AnalysisState(); openSaved(it); return }
        st.item?.let { screen = Screen.Analyzing(it) }
    }

    /** Closes the card of a finished (or failed) analysis. */
    fun dismissAnalysis() {
        if (_analysis.value.done != null || _analysis.value.error != null) _analysis.value = AnalysisState()
    }

    // ---------- settings ----------

    private val settingsStore = SettingsStore(app)
    var settings by mutableStateOf(settingsStore.load())
        private set

    fun updateSettings(change: (Settings) -> Settings) {
        val before = settings
        settings = change(settings)
        settingsStore.save(settings)
        if (before.autoNext != settings.autoNext || before.skipLong != settings.skipLong) {
            clearNext()
            (screen as? Screen.Player)?.song?.let { if (settings.autoNext) prepareNext(it) }
        }
    }

    // ---------- the next song, as on YouTube ----------

    /** The song that plays after this one: [ready] once its chords are found, [fraction] while they are being found. */
    data class UpNext(val item: SongItem, val ready: SavedSong? = null, val fraction: Float? = null, val failed: Boolean = false)

    var upNext by mutableStateOf<UpNext?>(null)
        private set

    /** Seconds left before the next song starts, at the end of a song. */
    var countdown by mutableStateOf<Int?>(null)
        private set

    /** Start the video of the song that opens now (it came on its own after another one). */
    var autoPlay by mutableStateOf(false)
        private set

    private var nextFor: String? = null
    private var candidates: List<SongItem> = emptyList()

    /** The related songs were looked for and none fits (or the search failed). */
    var nextMissing by mutableStateOf(false)
        private set
    /** YouTube blocked this network for a while, so no related song could be looked for. */
    var nextBlocked by mutableStateOf(false)
        private set
    /** Related songs were found, but all of them are longer than 10′ ("Παράλειψη μεγάλων"). */
    var onlyLong by mutableStateOf(false)
        private set
    /** "Παίξε κι αυτά": long songs may come next, until the next search. */
    private var allowLong = false
    /** The related songs from YouTube, for "Σχετικά YouTube" in the queue. */
    var related by mutableStateOf<List<SongItem>>(emptyList())
        private set
    private val skipped = HashSet<String>()
    /** Songs played since the app opened: never suggested again, so it does not go round in circles. */
    private val played = LinkedHashSet<String>()
    private var nextJob: Job? = null
    private var countJob: Job? = null
    private var playWhenAnalysed: String? = null

    private fun clearNext() {
        nextJob?.cancel()
        nextJob = null
        countJob?.cancel()
        countJob = null
        countdown = null
        upNext = null
        nextFor = null
        candidates = emptyList()
        related = emptyList()
        nextMissing = false
        onlyLong = false
        nextBlocked = false
        allowLong = false
        skipped.clear()
    }

    /** Finds the next song for [song] and, if allowed, analyses it while [song] plays. */
    private fun prepareNext(song: SavedSong) {
        played += song.videoId
        // a list looks once, from its first song, for what plays after it
        val key = if (playingList) "list:${queueName}:${queue.joinToString(",")}" else song.videoId
        if (nextFor == key) {
            // the last song of the list: the chosen one is analysed now
            val n = upNext
            if (playingList && !hasNextInQueue && n != null && n.ready == null && n.fraction == null && !n.failed) {
                nextJob?.cancel()
                nextJob = viewModelScope.launch { choose(n.item) }
            }
            return
        }
        clearNext()
        if (!settings.autoNext || MicSongs.isMic(song)) return
        nextFor = key
        val sources = if (playingList) queue.mapNotNull { song(it) }.takeLast(4).reversed() else listOf(song)
        val own = queue.toSet() + song.videoId
        nextJob = viewModelScope.launch {
            // the related songs of every song of the list, taken in turn, so no one song fills the choice
            // one at a time, so YouTube does not see a burst of requests
            var blockedNow = false
            val lists = withContext(Dispatchers.IO) {
                sources.map { s ->
                    if (blockedNow) emptyList() else runCatching { YouTubeRepo.related(s.url) }
                        .onFailure { if (YouTubeRepo.isBlock(it)) blockedNow = true }.getOrDefault(emptyList())
                }
            }
            nextBlocked = blockedNow && lists.all { it.isEmpty() }
            if (nextFor != key) return@launch
            val mixed = ArrayList<SongItem>()
            for (i in 0 until (lists.maxOfOrNull { it.size } ?: 0)) for (l in lists) l.getOrNull(i)?.let { mixed += it }
            val all = mixed.distinctBy { it.videoId }.filter { it.videoId !in own }
            candidates = all
            related = all.filter { it.durationSec >= 60 }
            choose()
        }
    }

    /** "Παίξε κι αυτά": every related song was over 10′; one of them comes next all the same. */
    fun playLongToo() {
        allowLong = true
        nextJob?.cancel()
        nextJob = viewModelScope.launch { choose() }
    }

    private fun suitable(it: SongItem): Boolean =
        it.videoId !in played && it.videoId !in skipped && it.durationSec >= 60 &&
            (allowLong || !settings.skipLong || it.durationSec <= 600)

    /** Takes the first suggestion not played or skipped and gets its chords ready. */
    private suspend fun choose() {
        choose(candidates.firstOrNull(::suitable))
    }

    /** "↻ Ξαναψάξε": looks for the related songs again. */
    fun retryNext() {
        val cur = (screen as? Screen.Player)?.song ?: return
        // asked by hand: one more try, even during the pause after a block
        YouTubeRepo.forgetBlock()
        nextFor = null
        prepareNext(cur)
    }

    /** A song chosen in "Σχετικά YouTube": it becomes the next one. */
    fun pickNext(item: SongItem) {
        nextJob?.cancel()
        countJob?.cancel(); countdown = null
        upNext?.let { if (it.item.videoId != item.videoId) skipped += it.item.videoId }
        nextJob = viewModelScope.launch { choose(item) }
    }

    private suspend fun choose(item: SongItem?) {
        nextMissing = item == null
        onlyLong = item == null && settings.skipLong && !allowLong && candidates.any {
            it.videoId !in played && it.videoId !in skipped && it.durationSec > 600
        }
        if (item == null) { upNext = null; return }
        upNext = UpNext(item)
        val saved = withContext(Dispatchers.IO) { store.get(item.videoId) }
        if (saved != null) { upNext = UpNext(item, ready = saved); return }
        // in a list, the song after it is analysed only once its last song plays
        if (hasNextInQueue) return
        if (!prefetchAllowed()) return
        // after a block YouTube is left alone: the song is analysed when it plays
        if (YouTubeRepo.blocked) return
        // one analysis at a time: the one the user asked for goes first
        while (_analysis.value.item != null && _analysis.value.done == null && _analysis.value.error == null) kotlinx.coroutines.delay(3000)
        upNext = UpNext(item, fraction = 0f)
        val me = kotlin.coroutines.coroutineContext[Job]
        var shown = 0
        val fresh = try {
            withContext(Dispatchers.Default) {
                analyzeSong(item, settings.analysisMethod, report = { st, f ->
                    if (me?.isActive == false) throw kotlinx.coroutines.CancellationException()
                    val v = ((st.coerceIn(0, 3) + f.coerceIn(0f, 1f)) / 4f)
                    if ((v * 100).toInt() != shown) {
                        shown = (v * 100).toInt()
                        viewModelScope.launch { if (upNext?.item?.videoId == item.videoId && upNext?.ready == null) upNext = upNext?.copy(fraction = v) }
                    }
                })
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            if (upNext?.item?.videoId == item.videoId) upNext = UpNext(item, failed = true)
            return
        }
        // kept in memory only: saved when it plays, gone if it does not
        if (upNext?.item?.videoId == item.videoId) upNext = UpNext(item, ready = fresh.copy(savedAt = System.currentTimeMillis()))
    }

    private fun prefetchAllowed(): Boolean = when (settings.prefetch) {
        io.github.bmpapad81.akordio.data.Prefetch.Never -> false
        io.github.bmpapad81.akordio.data.Prefetch.Always -> true
        io.github.bmpapad81.akordio.data.Prefetch.WifiOnly -> {
            val cm = getApplication<Application>().getSystemService(android.net.ConnectivityManager::class.java)
            val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
            caps != null && caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        }
    }

    /** "↻": another of the suggestions. */
    fun otherNext() {
        val cur = upNext ?: return
        skipped += cur.item.videoId
        nextJob?.cancel()
        countJob?.cancel(); countdown = null
        nextJob = viewModelScope.launch { choose(candidates.firstOrNull(::suitable)) }
    }

    /** "▶▶", or the end of the countdown: the next song opens and plays. */
    fun playNext() {
        val next = upNext ?: return
        countJob?.cancel(); countdown = null
        nextJob?.cancel()
        val ready = next.ready
        if (ready != null) {
            viewModelScope.launch {
                withContext(Dispatchers.IO) { if (store.get(ready.videoId) == null) store.save(ready) }
                refreshRecent()
                openSaved(ready)
                autoPlay = true
            }
        } else {
            playWhenAnalysed = next.item.videoId
            upNext = null
            nextFor = null
            startAnalysis(next.item)
        }
    }

    fun cancelCountdown() {
        countJob?.cancel()
        countJob = null
        countdown = null
    }

    // ---------- chord-sheet PDF ----------

    var pdf by mutableStateOf<PdfState>(PdfState.Idle)
        private set
    var preview by mutableStateOf<PdfPreview?>(null)
        private set
    private var pdfJob: Job? = null

    /** Looks for lyrics (LRCLIB, then the video's subtitles), then opens the preview. */
    fun requestPdf(song: SavedSong, transpose: Int, capo: Int) {
        if (!settings.findLyrics || MicSongs.isMic(song)) { openPreview(song, transpose, capo, null); return }
        LyricsRepo.cached(song.videoId)?.let { openPreview(song, transpose, capo, it); return }
        pdf = PdfState.Searching(song, transpose, capo)
        pdfJob?.cancel()
        pdfJob = viewModelScope.launch {
            val found = withContext(Dispatchers.IO) { LyricsRepo.find(song) }
            if (pdf !is PdfState.Searching) return@launch
            if (found != null) openPreview(song, transpose, capo, found) else pdf = PdfState.NotFound(song, transpose, capo)
        }
    }

    private fun openPreview(song: SavedSong, transpose: Int, capo: Int, lyrics: Lyrics?) {
        pdfJob?.cancel()
        pdf = PdfState.Idle
        val s = settings
        preview = PdfPreview(
            song, transpose, capo, lyrics,
            PdfOptions(
                lyrics = lyrics != null, diagrams = s.diagrams, bars = lyrics == null, paper = s.paper, textSize = s.textSize,
                instrument = s.instrument, leftHanded = s.leftHanded, detailed = s.detailedChords,
            ),
        )
    }

    fun pdfShowPaste() {
        when (val s = pdf) {
            is PdfState.NotFound -> pdf = PdfState.Paste(s.song, s.transpose, s.capo)
            is PdfState.Searching -> { pdfJob?.cancel(); pdf = PdfState.Paste(s.song, s.transpose, s.capo) }
            else -> {}
        }
    }

    fun pdfWithPasted(text: String) {
        val s = pdf as? PdfState.Paste ?: return
        val lyrics = LyricsRepo.fromPasted(text)
        if (lyrics != null) LyricsRepo.remember(s.song.videoId, lyrics)
        openPreview(s.song, s.transpose, s.capo, lyrics)
    }

    fun pdfWithoutLyrics() {
        when (val s = pdf) {
            is PdfState.Searching -> openPreview(s.song, s.transpose, s.capo, null)
            is PdfState.NotFound -> openPreview(s.song, s.transpose, s.capo, null)
            is PdfState.Paste -> openPreview(s.song, s.transpose, s.capo, null)
            else -> pdf = PdfState.Idle
        }
    }

    fun pdfDone() { pdfJob?.cancel(); pdf = PdfState.Idle }

    fun setPreviewOptions(change: (PdfOptions) -> PdfOptions) {
        preview = preview?.let { it.copy(options = change(it.options)) }
    }

    /** "Άλλαξε στίχους" in the preview. */
    fun replaceLyrics(text: String) {
        val p = preview ?: return
        val lyrics = LyricsRepo.fromPasted(text) ?: return
        LyricsRepo.remember(p.song.videoId, lyrics)
        preview = p.copy(lyrics = lyrics, options = p.options.copy(lyrics = true))
    }

    fun closePreview() { preview = null }

    // ---------- chord corrections ----------

    /** Saves corrected chords; the analysis result is kept in [SavedSong.original] so it can be restored. */
    fun saveChords(song: SavedSong, chords: List<String>) {
        val original = song.original ?: song.chords
        val next = song.copy(chords = chords, original = original.takeIf { it != chords })
        screen = Screen.Player(next)
        allSongs = allSongs.map { if (it.videoId == next.videoId) next else it }
        recent = recent.map { if (it.videoId == next.videoId) next else it }
        viewModelScope.launch(Dispatchers.IO) { store.save(next) }
    }

    fun resetEdits(song: SavedSong) {
        val original = song.original ?: return
        saveChords(song, original)
    }

    /** Puts the corrections of [old] on the nearest beats of a new analysis. */
    private fun carryEdits(old: SavedSong, fresh: SavedSong): SavedSong {
        val chords = fresh.chords.toMutableList()
        for (i in old.chords.indices) {
            if (!old.isEdited(i)) continue
            val t = old.beats.getOrNull(i) ?: continue
            var best = -1
            var bestD = 0.25f
            for (j in fresh.beats.indices) {
                val d = kotlin.math.abs(fresh.beats[j] - t)
                if (d < bestD) { bestD = d; best = j }
            }
            if (best >= 0) chords[best] = old.chords[i]
        }
        return fresh.copy(chords = chords, original = fresh.chords.takeIf { it != chords })
    }

    // ---------- settings overlay (from the song screen) ----------

    var settingsOverlay by mutableStateOf(false)

    // ---------- updates ----------

    val versionName: String = runCatching {
        app.packageManager.getPackageInfo(app.packageName, 0).versionName
    }.getOrNull() ?: "0"

    var update by mutableStateOf<UpdateInfo?>(null)
        private set
    var updateDialog by mutableStateOf(false)
    var updateProgress by mutableStateOf<Float?>(null)
        private set
    var updateMessage by mutableStateOf<String?>(null)
        private set

    /** Once a day (or now, when [manual]) asks GitHub for a newer version. */
    fun checkForUpdates(manual: Boolean = false) {
        val app = getApplication<Application>()
        if (!manual) {
            if (!settings.autoUpdate) return
            if (System.currentTimeMillis() - settingsStore.lastUpdateCheck < 20L * 3600_000L) {
                return
            }
        }
        if (manual) updateMessage = "Έλεγχος…"
        viewModelScope.launch {
            val found = try {
                withContext(Dispatchers.IO) { Updates.check(versionName) }
            } catch (e: Exception) {
                if (manual) updateMessage = "Δεν έγινε έλεγχος. Έλεγξε τη σύνδεση."
                return@launch
            }
            settingsStore.lastUpdateCheck = System.currentTimeMillis()
            update = found
            if (found == null) {
                if (manual) updateMessage = "Έχεις την τελευταία έκδοση ($versionName)."
                return@launch
            }
            if (manual) { updateMessage = null; updateDialog = true }
            if (settingsStore.notifiedVersion != found.version) {
                Notify.update(app, found.version)
                settingsStore.notifiedVersion = found.version
            }
        }
    }

    fun clearUpdateMessage() { updateMessage = null }

    /** Downloads the new APK and opens the Android installer. */
    fun downloadUpdate() {
        val info = update ?: return
        val app = getApplication<Application>()
        if (updateProgress != null) return
        updateProgress = 0f
        viewModelScope.launch {
            try {
                val file = withContext(Dispatchers.IO) {
                    Updates.download(info, java.io.File(app.cacheDir, "updates")) { f -> updateProgress = f }
                }
                updateProgress = null
                install(file)
            } catch (e: Exception) {
                updateProgress = null
                updateMessage = "Η λήψη απέτυχε: ${e.message ?: e.javaClass.simpleName}"
            }
        }
    }

    /** True when Android still has to allow Akordio to install updates. */
    fun needsInstallPermission(): Boolean {
        val app = getApplication<Application>()
        return android.os.Build.VERSION.SDK_INT >= 26 && !app.packageManager.canRequestPackageInstalls()
    }

    private fun install(file: java.io.File) {
        val app = getApplication<Application>()
        if (needsInstallPermission()) {
            updateMessage = "Επίτρεψε στο Akordio να εγκαθιστά ενημερώσεις και πάτα ξανά «Ενημέρωση τώρα»."
            app.startActivity(
                android.content.Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, android.net.Uri.parse("package:" + app.packageName))
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return
        }
        // first try Android's installer session (no second window on Android 12+ when it allows it)
        try {
            UpdateInstaller.install(app, file)
            return
        } catch (e: Exception) {
            // fall back to the classic install window
        }
        val uri = androidx.core.content.FileProvider.getUriForFile(app, app.packageName + ".files", file)
        app.startActivity(
            android.content.Intent(android.content.Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    // ---------- backup ----------

    var lastBackup by mutableStateOf(settingsStore.lastBackup)
        private set
    var pendingRestore by mutableStateOf<Backup?>(null)
    var backupMessage by mutableStateOf<String?>(null)

    fun backupFileName(): String =
        "Akordio-backup-" + java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date()) + ".json"

    fun exportBackup(uri: android.net.Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val b = Backup(createdAt = System.currentTimeMillis(), songs = store.all(), library = library, settings = settings)
                    app.contentResolver.openOutputStream(uri)?.use { it.write(Backup.encode(b).toByteArray()) }
                        ?: throw IllegalStateException("δεν ανοίγει το αρχείο")
                }
                settingsStore.lastBackup = System.currentTimeMillis()
                lastBackup = settingsStore.lastBackup
                backupMessage = "Το αντίγραφο αποθηκεύτηκε"
            } catch (e: Exception) {
                backupMessage = "Δεν αποθηκεύτηκε: ${e.message ?: e.javaClass.simpleName}"
            }
        }
    }

    fun readBackup(uri: android.net.Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val b = withContext(Dispatchers.IO) {
                runCatching { app.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } }.getOrNull()
                    ?.let { Backup.decode(it) }
            }
            if (b == null) backupMessage = "Αυτό δεν είναι αντίγραφο του Akordio" else pendingRestore = b
        }
    }

    /** Applies the backup read with [readBackup]: adds to what is here, or replaces everything. */
    fun applyRestore(replace: Boolean) {
        val b = pendingRestore ?: return
        pendingRestore = null
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                if (replace) store.all().forEach { store.delete(it.videoId) }
                for (song in b.songs) {
                    val here = if (replace) null else store.get(song.videoId)
                    if (here == null || song.savedAt >= here.savedAt) store.save(song)
                }
            }
            val lib = if (replace) b.library else Library(
                favorites = (library.favorites + b.library.favorites).distinct(),
                lists = library.lists + b.library.lists.filter { l -> library.lists.none { it.id == l.id } },
                hiddenRecent = library.hiddenRecent,
                hiddenAll = (library.hiddenAll + b.library.hiddenAll).distinct(),
                opened = library.opened,
            )
            updateLibrary { lib }
            if (replace) updateSettings { b.settings }
            refreshRecent()
            backupMessage = "Η επαναφορά έγινε: ${b.songs.size} τραγούδια, ${b.library.lists.size} λίστες"
        }
    }

    /** Monthly reminder, sent when the app opens. */
    fun checkBackupReminder() {
        if (!settings.backupReminder) return
        val month = 30L * 24 * 3600_000L
        val now = System.currentTimeMillis()
        if (now - maxOf(settingsStore.lastBackup, settingsStore.lastBackupReminder) < month) return
        settingsStore.lastBackupReminder = now
        Notify.backup(getApplication())
    }
}
