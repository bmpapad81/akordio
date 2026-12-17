package io.github.bmpapad81.akordio

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.bmpapad81.akordio.analysis.Analyzer
import io.github.bmpapad81.akordio.analysis.ChordNet
import io.github.bmpapad81.akordio.audio.AudioDecoder
import io.github.bmpapad81.akordio.data.Backup
import io.github.bmpapad81.akordio.data.Library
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Tab { Home, Library, Tools, Settings }

/** Puts [v] back at index [i] (or the end), unless it is already there. */
private fun <T> List<T>.putBack(i: Int, v: T): List<T> =
    if (v in this) this else toMutableList().apply { add(i.coerceIn(0, size), v) }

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
    data class Searching(val song: SavedSong, val transpose: Int, val capo: Int) : PdfState
    data class NotFound(val song: SavedSong, val transpose: Int, val capo: Int) : PdfState
    data class Paste(val song: SavedSong, val transpose: Int, val capo: Int) : PdfState
}

/** The chord-sheet preview: what the sheet is made from and what is shown on it. */
data class PdfPreview(val song: SavedSong, val transpose: Int, val capo: Int, val lyrics: Lyrics?, val options: PdfOptions)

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
        allSongs = allSongs.filterNot { it.videoId == videoId }
        updateLibrary { lib ->
            lib.copy(
                favorites = lib.favorites - videoId,
                lists = lib.lists.map { it.copy(videoIds = it.videoIds - videoId) },
                hiddenRecent = lib.hiddenRecent - videoId,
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
                )
            }
        }
    }

    fun song(id: String): SavedSong? = allSongs.firstOrNull { it.videoId == id }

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
        unhide(song.videoId)
        returnTo = screen as? Screen.ListDetail ?: Screen.Home
        screen = Screen.Player(song)
    }

    fun open(item: SongItem) {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { store.get(item.videoId) }
            if (saved != null) {
                unhide(saved.videoId)
                screen = Screen.Player(saved)
            } else {
                startAnalysis(item)
            }
        }
    }

    /** Analyses the song again; with [keepEdits] the user's corrections are put back on the new beats. */
    fun reanalyze(song: SavedSong, keepEdits: Boolean = false, method: AnalysisMethod = settings.analysisMethod) {
        startAnalysis(
            SongItem(song.url, song.videoId, song.title, song.artist, song.durationSec, song.thumbnail),
            keepFrom = song.takeIf { keepEdits && it.editCount > 0 },
            method = method,
        )
    }

    private fun startAnalysis(item: SongItem, keepFrom: SavedSong? = null, method: AnalysisMethod = settings.analysisMethod) {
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
                // the AI model; if it can't start on this phone, the classic method takes over
                val net = if (method == AnalysisMethod.Ai) runCatching { ChordNet(getApplication<Application>()) }.getOrNull() else null
                val onProgress = Analyzer.Progress { step, f ->
                    _analysis.value = _analysis.value.copy(step = step, fraction = f)
                }
                var usedAi = net != null
                val result = try {
                    try {
                        Analyzer().analyze(samples, onProgress, net)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (net == null) throw e
                        usedAi = false
                        Analyzer().analyze(samples, onProgress, null)
                    }
                } finally {
                    net?.close()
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
                    alts = result.alts,
                    method = if (usedAi) "ai" else "classic",
                ).let { fresh -> if (keepFrom != null) carryEdits(keepFrom, fresh) else fresh }
                withContext(Dispatchers.IO) { store.save(song) }
                _analysis.value = _analysis.value.copy(step = 4, fraction = 1f, bpm = result.bpm)
                withContext(Dispatchers.Main) {
                    unhide(song.videoId)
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
    fun requestPdf(song: SavedSong, transpose: Int, capo: Int) {
        if (!settings.findLyrics) { openPreview(song, transpose, capo, null); return }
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
                instrument = s.instrument, leftHanded = s.leftHanded,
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
