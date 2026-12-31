package io.github.bmpapad81.akordio.ui

import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.bmpapad81.akordio.music.pretty
import androidx.compose.material3.minimumInteractiveComponentSize
import android.view.WindowManager
import androidx.compose.material3.AlertDialog
import io.github.bmpapad81.akordio.data.AnalysisMethod
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import io.github.bmpapad81.akordio.data.SongList
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.YouTubePlayerCallback
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.toFloat
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView
import io.github.bmpapad81.akordio.data.SavedSong
import io.github.bmpapad81.akordio.data.Settings
import io.github.bmpapad81.akordio.music.Instrument
import io.github.bmpapad81.akordio.music.Music
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import kotlin.math.max

/** Keeps the video time between the player's updates, so beats light up smoothly. */
private class PlayClock {
    @Volatile var lastSec = 0f
    @Volatile var lastNanos = System.nanoTime()
    @Volatile var playing = false
    @Volatile var rate = 1f

    fun sync(sec: Float) {
        lastSec = sec
        lastNanos = System.nanoTime()
    }

    fun position(nowNanos: Long): Float =
        if (playing) lastSec + (nowNanos - lastNanos) / 1e9f * rate else lastSec
}

private val RATES = listOf(
    0.5f to PlayerConstants.PlaybackRate.RATE_0_5,
    0.75f to PlayerConstants.PlaybackRate.RATE_0_75,
    1f to PlayerConstants.PlaybackRate.RATE_1,
)

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    song: SavedSong,
    onBack: () -> Unit,
    onReanalyze: (keepEdits: Boolean, method: AnalysisMethod) -> Unit,
    isFavorite: Boolean = false,
    onToggleFavorite: () -> Unit = {},
    lists: List<SongList> = emptyList(),
    onAddToList: (String) -> Unit = {},
    onCreateListAndAdd: (String) -> Unit = {},
    onExportPdf: (transpose: Int, capo: Int) -> Unit = { _, _ -> },
    onSaveChords: (List<String>) -> Unit = {},
    onResetEdits: () -> Unit = {},
    settings: Settings = Settings(),
    onSettings: ((Settings) -> Settings) -> Unit = {},
    onOpenAllSettings: () -> Unit = {},
    keepScreenOn: Boolean = true,
    /** Start the video at once (a list is playing). */
    autoPlay: Boolean = false,
    /** The video reached its end (the next song of a list opens). */
    onEnded: () -> Unit = {},
    /** The related song that plays after this one, as on YouTube. */
    upNext: io.github.bmpapad81.akordio.MainViewModel.UpNext? = null,
    showNext: Boolean = false,
    /** The list this song plays from, if any. */
    queue: PlayQueue? = null,
    /** No related song was found for "Επόμενο". */
    nextMissing: Boolean = false,
    onRetryNext: () -> Unit = {},
    /** Every related song is over 10′. */
    onlyLong: Boolean = false,
    onPlayLong: () -> Unit = {},
    /** YouTube blocked this network for a while. */
    nextBlocked: Boolean = false,
    /** The related songs from YouTube, to choose what plays after the list. */
    related: List<io.github.bmpapad81.akordio.data.SongItem> = emptyList(),
    onPickNext: (io.github.bmpapad81.akordio.data.SongItem) -> Unit = {},
    countdown: Int? = null,
    onNextNow: () -> Unit = {},
    onNextOther: () -> Unit = {},
    onCancelCountdown: () -> Unit = {},
) {
    val ended by androidx.compose.runtime.rememberUpdatedState(onEnded)
    val p = LocalPalette.current
    val prefs = LocalDiagramPrefs.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val activity = LocalActivity.current

    var transpose by rememberSaveable(song.videoId) { mutableIntStateOf(0) }
    var capo by rememberSaveable(song.videoId) { mutableIntStateOf(0) }
    // 0 grid, 1 strip, 2 sheet music
    var view by rememberSaveable { mutableIntStateOf(1) }
    val stripView = view == 1
    var sheetPiano by rememberSaveable { mutableStateOf(prefs.instrument == io.github.bmpapad81.akordio.music.Instrument.Piano) }
    var sheetMenu by remember { mutableStateOf(false) }
    var rateIdx by rememberSaveable { mutableIntStateOf(2) }
    var loopA by remember { mutableStateOf<Float?>(null) }
    var loopB by remember { mutableStateOf<Float?>(null) }
    var player by remember { mutableStateOf<YouTubePlayer?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    val clock = remember { PlayClock() }
    var now by remember { mutableFloatStateOf(0f) }
    var menuOpen by remember { mutableStateOf(false) }
    var listDialog by remember { mutableStateOf(false) }
    var quickOpen by remember { mutableStateOf(false) }
    var keyDialog by remember { mutableStateOf(false) }
    var editBeat by remember { mutableStateOf<Int?>(null) }
    var undo by remember { mutableStateOf<List<String>?>(null) }
    var reanalyzeAsk by remember { mutableStateOf(false) }
    val mic = io.github.bmpapad81.akordio.data.MicSongs.isMic(song)

    // keep the screen on while this screen is open (and nothing covers it), if the setting says so
    DisposableEffect(keepScreenOn) {
        if (keepScreenOn) activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    LaunchedEffect(Unit) {
        while (true) withFrameNanos { t -> now = clock.position(t) }
    }
    LaunchedEffect(now >= (loopB ?: Float.MAX_VALUE)) {
        val a = loopA; val b = loopB
        if (a != null && b != null && now >= b) player?.seekTo(a)
    }
    LaunchedEffect(undo) { if (undo != null) { kotlinx.coroutines.delay(8000); undo = null } }

    val shift = transpose - capo
    val beats = song.beats
    val n = beats.size
    val cur = currentBeat(beats, now)
    val detailed = settings.detailedChords
    fun chordAt(i: Int): String = if (i in 0 until n) Music.transpose(song.shown(i, detailed), shift) else "N"
    fun isChange(i: Int): Boolean = i <= 0 || chordAt(i) != chordAt(i - 1)
    fun label(i: Int): String {
        if (i !in 0 until n) return ""
        val c = chordAt(i)
        return if (isChange(i) || i == cur) (if (c == "N") "–" else c) else "·"
    }
    val nextChange = (max(cur, 0) + 1 until n).firstOrNull { isChange(it) && chordAt(it) != "N" } ?: -1

    val bb = song.barBeats
    val pad = (bb - song.downbeat % bb) % bb
    val rows = (pad + n + bb - 1) / bb
    val curRow = if (cur >= 0) (cur + pad) / bb else 0
    val key = Music.transpose(song.key, transpose)
    // the shape chosen with ‹ › for each chord, also used by the tablature
    var voicing by remember(song.videoId) { mutableStateOf(mapOf<String, Int>()) }
    val tabInstrument = prefs.instrument.takeIf { it != io.github.bmpapad81.akordio.music.Instrument.Piano } ?: io.github.bmpapad81.akordio.music.Instrument.Guitar

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // top bar: back, title, favourite, quick settings, menu
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.minimumInteractiveComponentSize().clip(RoundedCornerShape(Corners.xl)).clickable(onClick = onBack).padding(6.dp), contentAlignment = Alignment.Center) { AppIcon(AppIconName.Back, p.text) }
            Spacer(Modifier.width(6.dp))
            Column(Modifier.weight(1f)) {
                Text(song.title, color = p.text, fontSize = TextSizes.body, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${song.artist} · ${Music.keyNameGreek(key)}" + if (capo > 0) " · capo $capo" else "",
                    color = p.muted, fontSize = TextSizes.small, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            Box(Modifier.minimumInteractiveComponentSize().clip(RoundedCornerShape(Corners.xl)).clickable { onExportPdf(transpose, capo) }.padding(7.dp), contentAlignment = Alignment.Center) {
                AppIcon(AppIconName.Pdf, p.muted, 21.dp, description = "Φύλλο συγχορδιών PDF")
            }
            Box(Modifier.minimumInteractiveComponentSize().clip(RoundedCornerShape(Corners.xl)).clickable(onClick = onToggleFavorite).padding(7.dp), contentAlignment = Alignment.Center) {
                AppIcon(AppIconName.Heart, if (isFavorite) p.accent else p.muted, 21.dp, filled = isFavorite)
            }
            Box(Modifier.minimumInteractiveComponentSize().clip(RoundedCornerShape(Corners.xl)).clickable { quickOpen = true }.padding(7.dp), contentAlignment = Alignment.Center) {
                AppIcon(AppIconName.Settings, p.muted, 20.dp)
            }
            Box {
                Box(Modifier.minimumInteractiveComponentSize().clip(RoundedCornerShape(Corners.xl)).clickable { menuOpen = true }.padding(7.dp), contentAlignment = Alignment.Center) {
                    AppIcon(AppIconName.More, p.muted, 20.dp)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text("Πρόσθεσε σε λίστα") }, onClick = { menuOpen = false; listDialog = true })
                    DropdownMenuItem(text = { Text("Φύλλο συγχορδιών (PDF)") }, onClick = { menuOpen = false; onExportPdf(transpose, capo) })
                    DropdownMenuItem(text = { Text("Αλλαγή τόνου") }, onClick = { menuOpen = false; keyDialog = true })
                    if (song.editCount > 0) {
                        DropdownMenuItem(text = { Text("Επαναφορά διορθώσεων (${song.editCount})") }, onClick = {
                            menuOpen = false; undo = song.chords; onResetEdits()
                        })
                    }
                    if (!mic) DropdownMenuItem(text = { Text("Ανάλυση ξανά") }, onClick = {
                        menuOpen = false
                        reanalyzeAsk = true
                    })
                }
            }
        }
        if (listDialog) {
            AddToListDialog(lists, onDismiss = { listDialog = false }, onPick = { onAddToList(it); listDialog = false },
                onCreate = { onCreateListAndAdd(it); listDialog = false })
        }
        if (reanalyzeAsk) {
            ReanalyzeDialog(
                song = song,
                initial = settings.analysisMethod,
                onDismiss = { reanalyzeAsk = false },
                onConfirm = { method, keep -> reanalyzeAsk = false; onReanalyze(keep, method) },
            )
        }

        // official YouTube player (with its ads), a little smaller so the chords get more room;
        // a recording from the microphone has no video
        if (mic) {
            Text(
                "🎙 Καταγραφή από το μικρόφωνο · ${formatTime(song.durationSec.toFloat())} · πάτα ένα μέτρο για διόρθωση",
                color = p.muted, fontSize = TextSizes.caption,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.m)).background(p.panel)
                    .border(1.dp, p.line, RoundedCornerShape(Corners.m)).padding(horizontal = 12.dp, vertical = 10.dp),
            )
        } else Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { ctx ->
                YouTubePlayerView(ctx).apply {
                    lifecycle.addObserver(this)
                    addYouTubePlayerListener(object : AbstractYouTubePlayerListener() {
                        override fun onCurrentSecond(youTubePlayer: YouTubePlayer, second: Float) {
                            clock.sync(second)
                        }

                        override fun onStateChange(youTubePlayer: YouTubePlayer, state: PlayerConstants.PlayerState) {
                            clock.playing = state == PlayerConstants.PlayerState.PLAYING
                            isPlaying = clock.playing
                            if (state == PlayerConstants.PlayerState.ENDED) ended()
                        }

                        override fun onPlaybackRateChange(youTubePlayer: YouTubePlayer, playbackRate: PlayerConstants.PlaybackRate) {
                            clock.rate = playbackRate.toFloat()
                        }
                    })
                    getYouTubePlayerWhenReady(object : YouTubePlayerCallback {
                        override fun onYouTubePlayer(youTubePlayer: YouTubePlayer) {
                            player = youTubePlayer
                            if (autoPlay) youTubePlayer.loadVideo(song.videoId, 0f) else youTubePlayer.cueVideo(song.videoId, 0f)
                        }
                    })
                }
            },
            onRelease = { view ->
                lifecycle.removeObserver(view)
                view.release()
            },
            modifier = Modifier.fillMaxWidth(0.6f).aspectRatio(16f / 9f).clip(RoundedCornerShape(Corners.m))
        )
        if (countdown != null && upNext != null) NextCountdown(upNext, countdown, onNextNow, onCancelCountdown)
        }
        if (showNext && !mic) NextCard(
            queue, upNext, settings.autoNext, nextMissing, onlyLong, related, nextBlocked,
            onAuto = { on -> onSettings { it.copy(autoNext = on) } },
            onNow = onNextNow, onOther = onNextOther, onRetry = onRetryNext, onPlayLong = onPlayLong, onPick = onPickNext,
        )

        // view switch + position
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.clip(RoundedCornerShape(Corners.m)).background(p.panel).border(1.dp, p.line, RoundedCornerShape(Corners.m)).padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Segment("Πλέγμα", view == 0) { view = 0 }
                Segment("Ταινία", view == 1) { view = 1 }
                Segment("Παρτιτούρα", view == 2) { view = 2 }
            }
            Spacer(Modifier.weight(1f))
            if (view == 2) Box {
                Text(
                    (if (sheetPiano) "Πλήκτρα" else tabInstrument.short) + " ▾", color = p.text, fontSize = TextSizes.small, fontWeight = FontWeight.Bold,
                    modifier = Modifier.minimumInteractiveComponentSize().clip(RoundedCornerShape(Corners.m)).border(1.dp, p.line, RoundedCornerShape(Corners.m))
                        .clickable { sheetMenu = true }.padding(horizontal = 10.dp, vertical = 7.dp)
                )
                DropdownMenu(expanded = sheetMenu, onDismissRequest = { sheetMenu = false }) {
                    DropdownMenuItem(text = { Text(tabInstrument.label + " (ταμπλατούρα)") }, onClick = { sheetPiano = false; sheetMenu = false })
                    DropdownMenuItem(text = { Text("Πλήκτρα (πεντάγραμμο)") }, onClick = { sheetPiano = true; sheetMenu = false })
                }
            } else {
                val bar = if (cur >= 0) (cur + pad) / bb + 1 else 1
                val meterLabel = when (bb) { 4 -> ""; 2, 3 -> " · $bb/4"; else -> " · $bb/8" }
                Column(horizontalAlignment = Alignment.End) {
                    Text("ΜΠΑΡΑ $bar/$rows$meterLabel", color = p.muted, fontSize = TextSizes.caption, fontWeight = FontWeight.Bold)
                    if (!mic) Text("${"%.0f".format(song.bpm)} BPM", color = p.muted, fontSize = TextSizes.caption, fontWeight = FontWeight.Bold)
                }
            }
        }

        // big chord diagrams, as in Chordify: the chord playing now on the left, then the next ones.
        // ‹ › under a diagram picks another place on the neck for that chord, in the whole song.
        val changes = remember(song.chords, shift, detailed) { chordChanges(::chordAt, n) }
        val curChange = changes.indexOfLast { it.first <= max(cur, 0) }.coerceAtLeast(0)
        val diagState = rememberLazyListState()
        val k = prefs.scale
        LaunchedEffect(curChange, changes.size) { if (changes.isNotEmpty() && view != 2) diagState.animateScrollToItem(curChange) }
        if (view == 2) {
            val sheetBars = remember(song.chords, song.detail, shift, transpose, detailed, pad, bb) {
                io.github.bmpapad81.akordio.music.Sheet.bars(n, pad, bb, ::chordAt) { i ->
                    if (i in 0 until n) Music.transpose(song.shown(i, detailed), transpose) else "N"
                }
            }
            SheetView(
                bars = sheetBars, piano = sheetPiano, key = key, barBeats = bb, cur = cur, beatCount = n,
                strings = tabInstrument.tuning.size,
                tabShape = { ch ->
                    val shapes = Music.voicings(ch, tabInstrument, false)
                    shapes.getOrNull((voicing[ch] ?: 0).coerceIn(0, max(0, shapes.size - 1)))
                },
                onSeek = { i -> val t = beats[i]; player?.seekTo(t); clock.sync(t) },
                onEdit = { i -> editBeat = i },
                modifier = Modifier.fillMaxWidth().height(SheetHeight),
            )
        } else BoxWithConstraints(Modifier.fillMaxWidth()) {
            val itemW = maxWidth * 0.47f
            LazyRow(
                state = diagState,
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                contentPadding = PaddingValues(end = maxWidth - itemW),
            ) {
                itemsIndexed(changes) { idx, change ->
                    val chord = change.second
                    val shapes = remember(chord, prefs.instrument, prefs.leftHanded) {
                        Music.voicings(chord, prefs.instrument, prefs.leftHanded)
                    }
                    val vi = (voicing[chord] ?: 0).coerceIn(0, max(0, shapes.size - 1))
                    Box(Modifier.width(itemW), contentAlignment = Alignment.TopCenter) {
                        BigChordDiagram(
                            chord = chord,
                            shape = shapes.getOrNull(vi),
                            playing = idx == curChange,
                            width = minOf(itemW * 0.82f * k, itemW),
                            canBrowse = shapes.size > 1,
                            onPrev = { voicing = voicing + (chord to (vi - 1 + shapes.size) % shapes.size) },
                            onNext = { voicing = voicing + (chord to (vi + 1) % shapes.size) },
                        )
                    }
                }
            }
        }

        // beats (hold a box to correct its chord)
        if (view == 2) Unit
        else if (stripView) {
            // one row like Chordify: a thick line where each bar starts, the name only where the
            // chord changes, the beat playing now filled dark (soft grey on dark themes)
            BoxWithConstraints(Modifier.fillMaxWidth().height(72.dp)) {
                val barW = 4.dp
                val gap = 5.dp
                val cell = (maxWidth - (barW + gap) * 2) / 8 - gap
                val stripState = rememberLazyListState()
                LaunchedEffect(cur) {
                    val target = max(0, cur - 1)
                    if (kotlin.math.abs(stripState.firstVisibleItemIndex - target) > 6) stripState.scrollToItem(target)
                    else stripState.animateScrollToItem(target)
                }
                LazyRow(
                    state = stripState,
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    userScrollEnabled = false,
                ) {
                    items(n) { i ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if ((i + pad) % bb == 0) {
                                Box(Modifier.size(barW, cell).clip(RoundedCornerShape(2.dp)).background(p.playInk))
                                Spacer(Modifier.width(gap))
                            }
                            StripCell(
                                label = if (isChange(i)) chordAt(i).let { if (it == "N") "–" else it } else "",
                                size = cell,
                                playing = i == cur,
                                next = i == nextChange,
                                edited = song.isEdited(i),
                            ) { editBeat = i }
                            Spacer(Modifier.width(gap))
                        }
                    }
                }
            }
        } else {
            Box(Modifier.fillMaxWidth().height(152.dp)) {
                val listState = rememberLazyListState()
                LaunchedEffect(curRow) { listState.animateScrollToItem(max(0, curRow - 1)) }
                LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    items(rows) { r ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("${r + 1}", color = p.dim, fontSize = TextSizes.caption, modifier = Modifier.width(22.dp))
                            for (c in 0 until bb) {
                                val i = r * bb + c - pad
                                Box(Modifier.weight(1f)) {
                                    BeatCell(label(i), i, cur, false, square = false, next = i == nextChange, edited = song.isEdited(i)) {
                                        if (i in 0 until n) editBeat = i
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        undo?.let { previous ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.m)).background(p.panel2).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Η συγχορδία άλλαξε", color = p.text, fontSize = TextSizes.small, modifier = Modifier.weight(1f))
                Text("Αναίρεση", color = p.accent, fontSize = TextSizes.small, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { onSaveChords(previous); undo = null }.padding(4.dp))
            }
        }


        // tools
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Tool("Τόνος", Modifier.weight(1.5f), tall = true) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StepButton("−", "Τόνος κάτω") { transpose = (transpose - 1).coerceAtLeast(-11) }
                    Text(if (transpose > 0) "+$transpose" else "$transpose", color = p.text, fontSize = TextSizes.body, fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(min = 26.dp).clickable { keyDialog = true })
                    StepButton("+", "Τόνος πάνω") { transpose = (transpose + 1).coerceAtMost(11) }
                }
            }
            Tool("Capo", Modifier.weight(1f).clickable { keyDialog = true }) {
                Text(if (capo > 0) "${capo}ο" else "Όχι", color = if (capo > 0) p.accent else p.text, fontSize = TextSizes.body, fontWeight = FontWeight.Bold)
            }
            Tool("Ταχύτητα", Modifier.weight(1f).clickable {
                rateIdx = (rateIdx + 1) % RATES.size
                player?.setPlaybackRate(RATES[rateIdx].second)
            }) {
                Text("${RATES[rateIdx].first}×", color = p.text, fontSize = TextSizes.body, fontWeight = FontWeight.Bold)
            }
            Tool("Επανάληψη", Modifier.weight(1.1f).clickable {
                when {
                    loopA == null -> loopA = now
                    loopB == null -> loopB = if (now > loopA!!) now else null
                    else -> { loopA = null; loopB = null }
                }
            }) {
                Text(
                    when {
                        loopA == null -> "A–B"
                        loopB == null -> "A → ?"
                        else -> "${formatTime(loopA!!)}–${formatTime(loopB!!)}"
                    },
                    color = if (loopA != null) p.accent else p.text, fontSize = TextSizes.small, fontWeight = FontWeight.Bold
                )
            }
        }

        // play / pause, jump back and forward, and a bar you can drag to any point
        val total = max(1f, song.durationSec.toFloat())
        if (mic) LaunchedEffect(now >= total) {
            if (now >= total && isPlaying) { clock.sync(total); clock.playing = false; isPlaying = false }
        }
        var dragging by remember { mutableStateOf<Float?>(null) }
        // times on both sides of the bar, one line instead of two
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(formatTime((dragging ?: (now / total)) * total), color = p.muted, fontSize = TextSizes.caption,
                textAlign = TextAlign.Start, modifier = Modifier.widthIn(min = 34.dp))
            Spacer(Modifier.width(8.dp))
            Slider(
                value = (dragging ?: (now / total)).coerceIn(0f, 1f),
                onValueChange = { dragging = it },
                onValueChangeFinished = {
                    dragging?.let { f ->
                        val t = f * total
                        player?.seekTo(t)
                        clock.sync(t)
                    }
                    dragging = null
                },
                colors = SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent, inactiveTrackColor = p.line),
                modifier = Modifier.weight(1f),
                thumb = { Box(Modifier.size(18.dp).clip(CircleShape).background(p.accent)) },
                track = { st ->
                    val f = ((st.value - st.valueRange.start) / (st.valueRange.endInclusive - st.valueRange.start)).coerceIn(0f, 1f)
                    Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(p.line)) {
                        Box(Modifier.fillMaxWidth(f).height(4.dp).background(p.accent))
                    }
                },
            )
            Spacer(Modifier.width(8.dp))
            Text(formatTime(total), color = p.muted, fontSize = TextSizes.caption, textAlign = TextAlign.End, modifier = Modifier.widthIn(min = 34.dp))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            RoundButton(AppIconName.Replay10) {
                val t = max(0f, now - 10f); player?.seekTo(t); clock.sync(t)
            }
            Spacer(Modifier.width(24.dp))
            RoundButton(if (isPlaying) AppIconName.Pause else AppIconName.Play, big = true) {
                if (mic) {
                    // a recording plays along at its own pace, without sound
                    val at = if (now >= total) 0f else now
                    clock.sync(at); clock.playing = !isPlaying; isPlaying = clock.playing
                } else if (isPlaying) player?.pause() else player?.play()
            }
            Spacer(Modifier.width(24.dp))
            RoundButton(AppIconName.Forward10) {
                val t = minOf(total, now + 10f); player?.seekTo(t); clock.sync(t)
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    editBeat?.let { b ->
        EditChordSheet(
            song = song, beat = b, shift = shift,
            onDismiss = { editBeat = null },
            onSave = { chords -> undo = song.chords; onSaveChords(chords); editBeat = null },
        )
    }
    if (keyDialog) {
        KeyDialog(
            song = song, transpose = transpose, capo = capo, instrument = prefs.instrument,
            onDismiss = { keyDialog = false },
            onApply = { t, c -> transpose = t; capo = c; keyDialog = false },
        )
    }
    if (quickOpen) {
        QuickSettingsSheet(settings, onSettings, onAll = { quickOpen = false; onOpenAllSettings() }, onDismiss = { quickOpen = false })
    }
}

/** Index of the beat playing at time t (-1 before the first beat). */
private fun currentBeat(beats: List<Float>, t: Float): Int {
    var lo = 0
    var hi = beats.size - 1
    var ans = -1
    while (lo <= hi) {
        val mid = (lo + hi) / 2
        if (beats[mid] <= t + 0.03f) { ans = mid; lo = mid + 1 } else hi = mid - 1
    }
    return ans
}

/** (first beat, chord) for every chord change in the song, skipping silence. */
private fun chordChanges(chordAt: (Int) -> String, n: Int): List<Pair<Int, String>> {
    val out = ArrayList<Pair<Int, String>>()
    for (i in 0 until n) {
        val c = chordAt(i)
        if (c != "N" && c != out.lastOrNull()?.second) out.add(i to c)
    }
    return out
}

@Composable
private fun Segment(text: String, selected: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Text(
        text,
        color = if (selected) p.text else p.muted,
        fontSize = TextSizes.body,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(Corners.s))
            .background(if (selected) p.panel2 else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 7.dp)
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BeatCell(
    label: String, i: Int, cur: Int, barStart: Boolean, square: Boolean,
    next: Boolean = false, edited: Boolean = false, onLongPress: () -> Unit = {},
) {
    val p = LocalPalette.current
    val isCur = i == cur
    val past = i < cur
    val fg = when {
        isCur -> p.onAccent
        past -> p.dim
        next && p.next != p.text -> p.next
        label == "·" -> p.string
        else -> p.text
    }
    val shape = RoundedCornerShape(6.dp)
    val borderColor = when {
        next && p.next != p.text -> p.next
        barStart -> p.dim
        else -> p.line
    }
    Box(
        Modifier
            .fillMaxWidth()
            .then(if (square) Modifier.aspectRatio(1f) else Modifier.height(34.dp))
            .then(if (isCur) Modifier.accentFill(p, shape) else Modifier.clip(shape).background(if (past) p.past else p.panel))
            .border(if (barStart || (next && p.next != p.text)) 2.dp else 1.dp, if (isCur) Color.Transparent else borderColor, shape)
            .combinedClickable(onClick = {}, onLongClick = onLongPress),
        contentAlignment = if (square) Alignment.TopStart else Alignment.Center
    ) {
        Text(
            if (square && label == "·") "" else label.pretty(),
            color = fg,
            fontSize = if (square) 14.sp else 17.sp,
            fontWeight = FontWeight.Bold,
            modifier = if (square) Modifier.padding(start = 5.dp, top = 3.dp) else Modifier
        )
        if (edited) {
            Box(
                Modifier.align(Alignment.BottomEnd).padding(4.dp).size(6.dp).clip(RoundedCornerShape(3.dp)).background(EDITED)
            )
        }
    }
}

/** One beat of the Chordify-style strip. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StripCell(label: String, size: Dp, playing: Boolean, next: Boolean, edited: Boolean, onLongPress: () -> Unit) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(Corners.s)
    val markNext = next && p.next != p.text && !playing
    Box(
        Modifier
            .size(size)
            .then(if (playing) Modifier.accentFill(p, shape) else Modifier.clip(shape).background(p.panel))
            .border(if (markNext) 2.dp else 1.dp, if (playing) Color.Transparent else if (markNext) p.next else p.line, shape)
            .combinedClickable(onClick = {}, onLongClick = onLongPress),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (label.isNotEmpty()) {
            Text(
                label.pretty(),
                color = if (playing) p.onAccent else p.text,
                fontSize = (size.value * 0.4f).sp,
                fontWeight = if (playing) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
        if (edited) {
            Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(6.dp).clip(RoundedCornerShape(3.dp)).background(EDITED))
        }
    }
}

/** Mark of a chord the user has corrected. */
val EDITED = Color(0xFFF0A84B)

@Composable
private fun RoundButton(icon: AppIconName, big: Boolean = false, onClick: () -> Unit) {
    val p = LocalPalette.current
    val size = if (big) 60.dp else 48.dp
    val shape = RoundedCornerShape(size / 2)
    Box(
        Modifier.size(size)
            .then(if (big) Modifier.accentFill(p, shape) else Modifier.clip(shape).background(p.panel).border(1.dp, p.line, shape))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        AppIcon(icon, if (big) p.onAccent else p.text, if (big) 26.dp else 24.dp)
    }
}

@Composable
private fun Tool(title: String, modifier: Modifier, tall: Boolean = false, content: @Composable () -> Unit) {
    val p = LocalPalette.current
    Column(
        modifier
            .height(64.dp)
            .clip(RoundedCornerShape(Corners.m))
            .background(p.panel)
            .border(1.dp, p.line, RoundedCornerShape(Corners.m)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(title, color = p.muted, fontSize = TextSizes.caption)
        content()
    }
}


@Composable
private fun AddToListDialog(
    lists: List<SongList>,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
    onCreate: (String) -> Unit,
) {
    val p = LocalPalette.current
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.panel,
        title = { Text("Πρόσθεσε σε λίστα", color = p.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                lists.forEach { l ->
                    Text(
                        "${l.name}  ·  ${l.videoIds.size}", color = p.text, fontSize = TextSizes.body,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.s)).clickable { onPick(l.id) }
                            .padding(vertical = 10.dp, horizontal = 6.dp)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text("Νέα λίστα", color = p.muted, fontSize = TextSizes.small)
                OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true,
                    placeholder = { Text("π.χ. Πρόβα Σαββάτου") })
            }
        },
        confirmButton = {
            TextButton(onClick = { if (name.isNotBlank()) onCreate(name.trim()) }, enabled = name.isNotBlank()) {
                Text("Δημιουργία", color = p.accent)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Άκυρο", color = p.muted) } },
    )
}


/** "Ανάλυση ξανά": with which method, and whether to keep the user's corrections. */
@Composable
private fun ReanalyzeDialog(
    song: SavedSong,
    initial: AnalysisMethod,
    onDismiss: () -> Unit,
    onConfirm: (AnalysisMethod, Boolean) -> Unit,
) {
    val p = LocalPalette.current
    var method by remember { mutableStateOf(initial) }
    var keep by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.panel,
        title = { Text("Ανάλυση ξανά", color = p.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Με ποιον τρόπο; Τώρα: " + if (song.method == "ai") AnalysisMethod.Ai.label else AnalysisMethod.Classic.label,
                    color = p.muted, fontSize = TextSizes.body
                )
                for ((m, sub) in listOf(
                    AnalysisMethod.Ai to "Πιο σωστή · λίγο πιο αργή",
                    AnalysisMethod.Classic to "Χωρίς AI",
                )) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.m)).clickable { method = m }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = method == m, onClick = { method = m },
                            colors = RadioButtonDefaults.colors(selectedColor = p.accent, unselectedColor = p.dim),
                        )
                        Column {
                            Text(m.label, color = p.text, fontSize = TextSizes.body)
                            Text(sub, color = p.muted, fontSize = TextSizes.caption)
                        }
                    }
                }
                if (song.editCount > 0) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.m)).clickable { keep = !keep }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = keep, onCheckedChange = { keep = it },
                            colors = CheckboxDefaults.colors(checkedColor = p.accent, uncheckedColor = p.dim),
                        )
                        Text("Κράτα τις διορθώσεις μου (${song.editCount})", color = p.text, fontSize = TextSizes.body)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(method, keep && song.editCount > 0) }) { Text("Ανάλυση", color = p.accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Άκυρο", color = p.muted) } },
    )
}


/** Over the video at the end of a song: "Επόμενο σε 5", with "Ακύρωση" and "Παίξε τώρα". */
@Composable
private fun NextCountdown(next: io.github.bmpapad81.akordio.MainViewModel.UpNext, seconds: Int, onNow: () -> Unit, onCancel: () -> Unit) {
    Column(
        Modifier.fillMaxWidth(0.6f).aspectRatio(16f / 9f).clip(RoundedCornerShape(Corners.m)).background(Color(0xD9000000)).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Text("Επόμενο σε", color = Color.White.copy(alpha = 0.8f), fontSize = TextSizes.caption)
        Box(contentAlignment = Alignment.Center) {
            androidx.compose.material3.CircularProgressIndicator(
                progress = { seconds / 5f }, color = Color.White, trackColor = Color.White.copy(alpha = 0.25f),
                strokeWidth = 4.dp, modifier = Modifier.size(48.dp),
            )
            Text("$seconds", color = Color.White, fontSize = TextSizes.headline, fontWeight = FontWeight.Bold)
        }
        Text(next.item.title, color = Color.White, fontSize = TextSizes.small, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Ακύρωση", color = Color.White, fontSize = TextSizes.small,
                modifier = Modifier.clip(RoundedCornerShape(Corners.m)).border(1.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(Corners.m))
                    .clickable(onClick = onCancel).padding(horizontal = 14.dp, vertical = 6.dp),
            )
            Text(
                "Παίξε τώρα", color = Color.Black, fontSize = TextSizes.small, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(Corners.m)).background(Color.White)
                    .clickable(onClick = onNow).padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
    }
}


/** A round "−" or "+" of the key control: a 34 dp circle with the 48 dp touch area Android asks for. */
@Composable
private fun StepButton(sign: String, spoken: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        Modifier.size(44.dp).semantics { contentDescription = spoken }.clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(p.panel2).border(1.dp, p.line, CircleShape), contentAlignment = Alignment.Center) {
            Text(sign, color = p.text, fontSize = TextSizes.title, fontWeight = FontWeight.Bold)
        }
    }
}

/** The list a song plays from: its name, its songs, where this one is, and a way to jump to another. */
data class PlayQueue(val name: String, val pos: Int, val songs: List<SavedSong>, val onJump: (Int) -> Unit)

/**
 * Under the video: what plays next and from where.
 * In a list: its numbers (this one filled, tap to go), "▶ YouTube" at the end when a related song follows the list,
 * and the next song with its picture. Outside a list: the related song from YouTube, or that none was found.
 */
@Composable
private fun NextCard(
    queue: PlayQueue?, next: io.github.bmpapad81.akordio.MainViewModel.UpNext?, auto: Boolean, missing: Boolean,
    onlyLong: Boolean, related: List<io.github.bmpapad81.akordio.data.SongItem>, blocked: Boolean,
    onAuto: (Boolean) -> Unit, onNow: () -> Unit, onOther: () -> Unit, onRetry: () -> Unit,
    onPlayLong: () -> Unit, onPick: (io.github.bmpapad81.akordio.data.SongItem) -> Unit,
) {
    val p = LocalPalette.current
    var afterOpen by remember { mutableStateOf(false) }
    if (afterOpen && queue != null) AfterListSheet(
        queue, next, auto, missing, onlyLong, related, onAuto, onPick, onRetry, onPlayLong,
    ) { afterOpen = false }
    val nextInList = queue?.songs?.getOrNull(queue.pos + 1)
    val lastOfList = queue != null && nextInList == null
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.l)).background(p.panel)
            .border(1.dp, p.line, RoundedCornerShape(Corners.l)).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (queue != null) {
            val scroll = rememberScrollState()
            val density = LocalDensity.current
            // keep the song that plays in sight in a long list
            LaunchedEffect(queue.pos) { with(density) { scroll.animateScrollTo(((queue.pos - 2).coerceAtLeast(0) * 36).dp.roundToPx()) } }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    queue.name.uppercase(), color = p.muted, fontSize = TextSizes.caption, fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 96.dp).semantics { contentDescription = "Λίστα ${queue.name}" },
                )
                Spacer(Modifier.width(8.dp))
                Row(
                    Modifier.weight(1f).horizontalScroll(scroll),
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (i in queue.songs.indices) {
                        val cur = i == queue.pos
                        Box(
                            Modifier.size(30.dp).semantics { contentDescription = "Τραγούδι ${i + 1} από ${queue.songs.size}" + if (cur) ", παίζει τώρα" else "" }
                                .clip(CircleShape)
                                .then(
                                    when {
                                        cur -> Modifier.background(p.accent)
                                        i < queue.pos -> Modifier.background(p.panel2)
                                        else -> Modifier.border(1.5.dp, p.line, CircleShape)
                                    }
                                )
                                .clickable(enabled = !cur) { queue.onJump(i) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "${i + 1}", fontSize = TextSizes.small,
                                color = when { cur -> p.onAccent; i < queue.pos -> p.muted; else -> p.text },
                                fontWeight = if (cur) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                    // what comes after the list: tap to switch it on or off and to choose the song
                    Row(
                        Modifier.height(30.dp).clip(RoundedCornerShape(15.dp))
                            .dashedBorder(if (auto) p.accent else p.line, 15.dp)
                            .clickable { afterOpen = true }.padding(horizontal = 10.dp)
                            .semantics { contentDescription = if (auto) "Μετά τη λίστα: σχετικό από YouTube. Πάτα για να διαλέξεις" else "Μετά τη λίστα: τίποτα. Πάτα για να το αλλάξεις" },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(if (auto) "▶ YouTube ▾" else "YouTube: όχι ▾", color = if (auto) p.accent else p.muted,
                            fontSize = TextSizes.small, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        // the next song itself
        when {
            nextInList != null -> NextSongRow(
                nextInList.thumbnail, nextInList.title, "Μετά · #${queue!!.pos + 2} της λίστας", p.accent,
                onClick = { queue.onJump(queue.pos + 1) },
            )
            !auto -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (lastOfList) "Μετά: τέλος · η λίστα σταματά εδώ" else "Μετά: τίποτα · το αυτόματο επόμενο είναι κλειστό",
                    color = p.muted, fontSize = TextSizes.small, modifier = Modifier.weight(1f),
                )
                CardButton("Άνοιξε") { onAuto(true) }
            }
            next != null -> NextSongRow(
                next.item.thumbnail, next.item.title,
                "Μετά · από YouTube · " + when {
                    next.ready != null -> "✓ έτοιμο"
                    queue != null && !lastOfList -> "στο τέλος της λίστας"
                    next.failed -> "θα αναλυθεί όταν έρθει"
                    next.fraction != null -> "αναλύεται ${(next.fraction * 100).toInt()}%"
                    else -> "θα αναλυθεί όταν έρθει"
                },
                if (next.ready != null) p.good else p.accent, onClick = onNow,
            ) { CardButton("↻ Άλλο", onOther) }
            blocked && missing -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Μετά: το YouTube σταμάτησε προσωρινά τις αιτήσεις· ξαναδοκίμασε σε λίγα λεπτά",
                    color = p.muted, fontSize = TextSizes.small, modifier = Modifier.weight(1f))
                CardButton("↻ Ξαναψάξε", onRetry)
            }
            onlyLong -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Μετά: τα σχετικά είναι όλα πάνω από 10′", color = p.muted, fontSize = TextSizes.small, modifier = Modifier.weight(1f))
                CardButton("Παίξε κι αυτά", onPlayLong)
            }
            missing -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Μετά: δεν βρέθηκε σχετικό στο YouTube", color = p.muted, fontSize = TextSizes.small, modifier = Modifier.weight(1f))
                CardButton("↻ Ξαναψάξε", onRetry)
            }
            else -> Text("Μετά: ψάχνω σχετικό στο YouTube…", color = p.muted, fontSize = TextSizes.small, modifier = Modifier.padding(vertical = 6.dp))
        }
    }
}

/** "▶ YouTube" in a list: whether a related song plays after the list, and which one. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun AfterListSheet(
    queue: PlayQueue, next: io.github.bmpapad81.akordio.MainViewModel.UpNext?, auto: Boolean, missing: Boolean,
    onlyLong: Boolean, related: List<io.github.bmpapad81.akordio.data.SongItem>,
    onAuto: (Boolean) -> Unit, onPick: (io.github.bmpapad81.akordio.data.SongItem) -> Unit,
    onRetry: () -> Unit, onPlayLong: () -> Unit, onDismiss: () -> Unit,
) {
    val p = LocalPalette.current
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss, containerColor = p.panel,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 20.dp)) {
            Text("Μετά τη λίστα «${queue.name}»", color = p.text, fontSize = TextSizes.title, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Συνέχισε με σχετικό από YouTube", color = p.text, fontSize = TextSizes.body, modifier = Modifier.weight(1f))
                AppSwitch(auto, onAuto)
            }
            if (!auto) {
                Text("Κλειστό: η λίστα σταματά στο #${queue.songs.size}.", color = p.muted, fontSize = TextSizes.small)
                return@Column
            }
            if (related.isEmpty()) {
                Text(
                    if (missing) "Δεν βρέθηκε σχετικό τραγούδι." else "Ψάχνω στα σχετικά των τραγουδιών της λίστας…",
                    color = p.muted, fontSize = TextSizes.small, modifier = Modifier.padding(vertical = 8.dp),
                )
                if (missing) CardButton("↻ Ξαναψάξε", onRetry)
                return@Column
            }
            Text(
                "ΘΑ ΠΑΙΞΕΙ ΜΕΤΑ ΤΟ #${queue.songs.size} · ΔΙΑΛΕΞΕ", color = p.muted, fontSize = TextSizes.caption,
                fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp, modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
            )
            if (onlyLong) Row(Modifier.padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Όλα είναι πάνω από 10′.", color = p.muted, fontSize = TextSizes.small, modifier = Modifier.weight(1f))
                CardButton("Παίξε κι αυτά", onPlayLong)
            }
            androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(related.size) { i ->
                    val it = related[i]
                    val sel = next?.item?.videoId == it.videoId
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.m))
                            .background(if (sel) p.panel2 else Color.Transparent)
                            .clickable { onPick(it) }.padding(horizontal = 8.dp, vertical = 7.dp)
                            .semantics { contentDescription = it.title + if (sel) ", επιλεγμένο" else "" },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(18.dp).border(2.dp, if (sel) p.accent else p.line, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { if (sel) Box(Modifier.size(8.dp).clip(CircleShape).background(p.accent)) }
                        Spacer(Modifier.width(10.dp))
                        Box(Modifier.size(width = 52.dp, height = 30.dp).clip(RoundedCornerShape(Corners.s)).background(p.line)) {
                            if (it.thumbnail != null) coil.compose.AsyncImage(
                                it.thumbnail, null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(it.title, color = p.text, fontSize = TextSizes.small, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val st = when {
                                !sel -> formatTime(it.durationSec.toFloat()) + if (it.durationSec > 600) " · μεγάλο" else ""
                                next?.ready != null -> "✓ έτοιμο"
                                next?.fraction != null -> "αναλύεται ${(next.fraction * 100).toInt()}%"
                                else -> "θα αναλυθεί όταν παίξει το #${queue.songs.size}"
                            }
                            Text(st, color = if (sel && next?.ready != null) p.good else p.muted, fontSize = TextSizes.caption, maxLines = 1)
                        }
                    }
                }
            }
            Text("Από τα σχετικά των τραγουδιών της λίστας", color = p.muted, fontSize = TextSizes.caption, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

/** The next song: picture, title (2 lines, so "#3" is not cut away) and its state; tap to play it now. */
@Composable
private fun NextSongRow(
    thumbnail: String?, title: String, status: String, statusColor: Color,
    onClick: () -> Unit, end: @Composable () -> Unit = {},
) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.m))
            .semantics { contentDescription = "Επόμενο: $title. Πάτα για να παίξει τώρα" }
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(width = 52.dp, height = 30.dp).clip(RoundedCornerShape(Corners.s)).background(p.line)) {
            if (thumbnail != null) coil.compose.AsyncImage(
                thumbnail, null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(status, color = statusColor, fontSize = TextSizes.caption, fontWeight = FontWeight.SemiBold, maxLines = 1)
            // the middle gives way, so "… Medley #3 …" keeps its number
            Text(title, color = p.text, fontSize = TextSizes.small, fontWeight = FontWeight.SemiBold, maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis)
        }
        Spacer(Modifier.width(6.dp))
        end()
    }
}

@Composable
private fun CardButton(text: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        Modifier.heightIn(min = 36.dp).clip(RoundedCornerShape(Corners.m)).border(1.dp, p.line, RoundedCornerShape(Corners.m))
            .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = p.text, fontSize = TextSizes.small) }
}

/** A dashed outline: "▶ YouTube" is what comes after the list, not yet its turn. */
private fun Modifier.dashedBorder(color: Color, radius: androidx.compose.ui.unit.Dp) = drawBehind {
    val w = 1.5.dp.toPx()
    drawRoundRect(
        color, topLeft = androidx.compose.ui.geometry.Offset(w / 2, w / 2),
        size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius.toPx()),
        style = androidx.compose.ui.graphics.drawscope.Stroke(
            w, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
        ),
    )
}
