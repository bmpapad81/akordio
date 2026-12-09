package io.github.bmpapad81.akordio

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.bmpapad81.akordio.analysis.Analyzer
import io.github.bmpapad81.akordio.audio.AudioDecoder
import io.github.bmpapad81.akordio.data.Library
import io.github.bmpapad81.akordio.data.Lyrics
import io.github.bmpapad81.akordio.data.PdfOptions
import io.github.bmpapad81.akordio.data.Settings
import io.github.bmpapad81.akordio.data.SettingsStore
import io.github.bmpapad81.akordio.data.LyricsRepo
import io.github.bmpapad81.akordio.data.LibraryStore
import io.github.bmpapad81.akordio.data.SavedSong
import io.github.bmpapad81.akordio.data.SongList
import io.github.bmpapad81.akordio.data.SongItem
import io.github.bmpapad81.akordio.data.SongStore
import io.github.bmpapad81.akordio.data.YouTubeRepo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Tab { Home, Library, Tools, Settings }

sealed interface Screen {
    /** The three main tabs, chosen with the bottom bar. */
    data object Home : Screen
    data class ListDetail(val listId: String) : Screen
    data class Analyzing(val item: SongItem) : Screen
    data class Player(val song: SavedSong) : Screen
}

/** Looking for lyrics before the chord-sheet preview opens. */
sealed interface PdfState {
    data object Idle : PdfState
    data class Searching(val song: SavedSong, val transpose: Int) : PdfState
    data class NotFound(val song: SavedSong, val transpose: Int) : PdfState
    data class Paste(val song: SavedSong, val transpose: Int) : PdfState
}

/** The chord-sheet preview: what the sheet is made from and what is shown on it. */
data class PdfPreview(val song: SavedSong, val transpose: Int, val lyrics: Lyrics?, val options: PdfOptions)

data class AnalysisState(
    val title: String = "",
    val artist: String = "",
    /** 0 = reading the audio, 1 = rhythm, 2 = chords, 3 = key, 4 = done. */
    val step: Int = 0,
    val fraction: Float = 0f,
    val bpm: Float? = null,
    val error: String? = null,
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

    private val _analysis = MutableStateFlow(AnalysisState())
    val analysis: StateFlow<AnalysisState> = _analysis.asStateFlow()

    private var job: Job? = null

    init {
        refreshRecent()
    }

    private fun refreshRecent() {
        viewModelScope.launch {
            val (songs, lib) = withContext(Dispatchers.IO) { store.recent(10_000) to libStore.load() }
            allSongs = songs
            recent = songs.take(30)
            library = lib
        }
    }

    fun song(id: String): SavedSong? = allSongs.firstOrNull { it.videoId == id }

    private fun updateLibrary(change: (Library) -> Library) {
        val next = change(library)
        library = next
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

    fun removeFromList(listId: String, songId: String) = updateLibrary { lib ->
        lib.copy(lists = lib.lists.map { if (it.id == listId) it.copy(videoIds = it.videoIds - songId) else it })
    }

    fun deleteList(listId: String) {
        updateLibrary { lib -> lib.copy(lists = lib.lists.filterNot { it.id == listId }) }
        if ((screen as? Screen.ListDetail)?.listId == listId) screen = Screen.Home
    }

    fun openList(listId: String) {
        screen = Screen.ListDetail(listId)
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

    fun openSaved(song: SavedSong) {
        returnTo = screen as? Screen.ListDetail ?: Screen.Home
        screen = Screen.Player(song)
    }

    fun open(item: SongItem) {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { store.get(item.videoId) }
            if (saved != null) {
                screen = Screen.Player(saved)
            } else {
                startAnalysis(item)
            }
        }
    }

    fun reanalyze(song: SavedSong) {
        startAnalysis(SongItem(song.url, song.videoId, song.title, song.artist, song.durationSec, song.thumbnail))
    }

    private fun startAnalysis(item: SongItem) {
        job?.cancel()
        screen = Screen.Analyzing(item)
        _analysis.value = AnalysisState(title = item.title, artist = item.artist)
        job = viewModelScope.launch(Dispatchers.Default) {
            try {
                val audio = YouTubeRepo.audioFor(item.url)
                _analysis.value = _analysis.value.copy(title = audio.item.title, artist = audio.item.artist)
                val bytes = YouTubeRepo.readAudio(audio.audioUrl) { f ->
                    _analysis.value = _analysis.value.copy(step = 0, fraction = f * 0.6f)
                }
                val samples = AudioDecoder.decodeToMono(bytes, Analyzer.SAMPLE_RATE) { f ->
                    _analysis.value = _analysis.value.copy(step = 0, fraction = 0.6f + f * 0.4f)
                }
                val result = Analyzer().analyze(samples) { step, f ->
                    _analysis.value = _analysis.value.copy(step = step, fraction = f)
                }
                val song = SavedSong(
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
                )
                withContext(Dispatchers.IO) { store.save(song) }
                _analysis.value = _analysis.value.copy(step = 4, fraction = 1f, bpm = result.bpm)
                withContext(Dispatchers.Main) {
                    screen = Screen.Player(song)
                    refreshRecent()
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                _analysis.value = _analysis.value.copy(error = e.message ?: e.javaClass.simpleName)
            }
        }
    }

    fun back() {
        job?.cancel()
        screen = if (screen is Screen.Player) returnTo else Screen.Home
        returnTo = Screen.Home
        refreshRecent()
    }

    // ---------- settings ----------

    private val settingsStore = SettingsStore(app)
    var settings by mutableStateOf(settingsStore.load())
        private set

    fun updateSettings(change: (Settings) -> Settings) {
        settings = change(settings)
        settingsStore.save(settings)
    }

    // ---------- chord-sheet PDF ----------

    var pdf by mutableStateOf<PdfState>(PdfState.Idle)
        private set
    var preview by mutableStateOf<PdfPreview?>(null)
        private set
    private var pdfJob: Job? = null

    /** Looks for lyrics (LRCLIB, then the video's subtitles), then opens the preview. */
    fun requestPdf(song: SavedSong, transpose: Int) {
        if (!settings.findLyrics) { openPreview(song, transpose, null); return }
        LyricsRepo.cached(song.videoId)?.let { openPreview(song, transpose, it); return }
        pdf = PdfState.Searching(song, transpose)
        pdfJob?.cancel()
        pdfJob = viewModelScope.launch {
            val found = withContext(Dispatchers.IO) { LyricsRepo.find(song) }
            if (pdf !is PdfState.Searching) return@launch
            if (found != null) openPreview(song, transpose, found) else pdf = PdfState.NotFound(song, transpose)
        }
    }

    private fun openPreview(song: SavedSong, transpose: Int, lyrics: Lyrics?) {
        pdfJob?.cancel()
        pdf = PdfState.Idle
        val s = settings
        preview = PdfPreview(
            song, transpose, lyrics,
            PdfOptions(lyrics = lyrics != null, diagrams = s.diagrams, bars = false, paper = s.paper, textSize = s.textSize),
        )
    }

    fun pdfShowPaste() {
        when (val s = pdf) {
            is PdfState.NotFound -> pdf = PdfState.Paste(s.song, s.transpose)
            is PdfState.Searching -> { pdfJob?.cancel(); pdf = PdfState.Paste(s.song, s.transpose) }
            else -> {}
        }
    }

    fun pdfWithPasted(text: String) {
        val s = pdf as? PdfState.Paste ?: return
        val lyrics = LyricsRepo.fromPasted(text)
        if (lyrics != null) LyricsRepo.remember(s.song.videoId, lyrics)
        openPreview(s.song, s.transpose, lyrics)
    }

    fun pdfWithoutLyrics() {
        when (val s = pdf) {
            is PdfState.Searching -> openPreview(s.song, s.transpose, null)
            is PdfState.NotFound -> openPreview(s.song, s.transpose, null)
            is PdfState.Paste -> openPreview(s.song, s.transpose, null)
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
        preview = p.copy(lyrics = lyrics, options = p.options.copy(lyrics = true, bars = false))
    }

    fun closePreview() { preview = null }
}
