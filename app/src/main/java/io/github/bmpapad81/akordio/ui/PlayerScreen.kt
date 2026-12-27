package io.github.bmpapad81.akordio.ui

import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.layout.onSizeChanged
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
    countdown: Int? = null,
    onNextNow: () -> Unit = {},
    onNextOther: () -> Unit = {},
    onCancelCountdown: () -> Unit = {},
    /** The list this song plays from (the queue), or null. */
    queue: PlayQueue? = null,
    onPrev: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    nextMissing: Boolean = false,
    related: List<io.github.bmpapad81.akordio.data.SongItem> = emptyList(),
    onPickNext: (io.github.bmpapad81.akordio.data.SongItem) -> Unit = {},
    onRetryNext: () -> Unit = {},
) {
    val ended by androidx.compose.runtime.rememberUpdatedState(onEnded)
    val p = LocalPalette.current
    val prefs = LocalDiagramPrefs.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val activity = LocalActivity.current

    var transpose by rememberSaveable(song.videoId) { mutableIntStateOf(0) }
    var capo by rememberSaveable(song.videoId) { mutableIntStateOf(0) }
    var stripView by rememberSaveable { mutableStateOf(true) }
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

    var barHeight by remember { mutableIntStateOf(0) }
    var queueOpen by remember { mutableStateOf(false) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    Box(Modifier.fillMaxSize()) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // top bar: back, title, favourite, quick settings, menu
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.minimumInteractiveComponentSize().clip(RoundedCornerShape(Corners.xl)).clickable(onClick = onBack).padding(6.dp), contentAlignment = Alignment.Center) { AppIcon(AppIconName.Back, p.text) }
            Spacer(Modifier.width(6.dp))
            Column(Modifier.weight(1f)) {
                Text(song.title, color = p.text, fontSize = TextSizes.body, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 19.sp)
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
        queue?.let { q ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.s)).background(p.panel2)
                    .clickable { queueOpen = true }.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("▶  ", color = p.accent, fontSize = TextSizes.small)
                Text(
                    "Από: ${q.name} · ${q.pos + 1} από ${q.songs.size}", color = p.text, fontSize = TextSizes.small, modifier = Modifier.weight(1f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text("Ουρά ›", color = p.accent, fontSize = TextSizes.small, fontWeight = FontWeight.SemiBold)
            }
        }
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
            modifier = Modifier.fillMaxWidth(0.72f).aspectRatio(16f / 9f).clip(RoundedCornerShape(Corners.m))
        )
        if (countdown != null && upNext != null) NextCountdown(upNext, countdown, onNextNow, onCancelCountdown)
        }

        // view switch + position
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.clip(RoundedCornerShape(Corners.m)).background(p.panel).border(1.dp, p.line, RoundedCornerShape(Corners.m)).padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Segment("Πλέγμα", !stripView) { stripView = false }
                Segment("Ταινία", stripView) { stripView = true }
            }
            Spacer(Modifier.weight(1f))
            val bar = if (cur >= 0) (cur + pad) / bb + 1 else 1
            val meterLabel = when (bb) { 4 -> ""; 2, 3 -> " · $bb/4"; else -> " · $bb/8" }
            Text("ΜΠΑΡΑ $bar/$rows$meterLabel" + if (mic) "" else " · ${"%.0f".format(song.bpm)} BPM", color = p.muted, fontSize = TextSizes.caption, fontWeight = FontWeight.Bold)
        }

        // big chord diagrams, as in Chordify: the chord playing now on the left, then the next ones.
        // ‹ › under a diagram picks another place on the neck for that chord, in the whole song.
        val changes = remember(song.chords, shift, detailed) { chordChanges(::chordAt, n) }
        val curChange = changes.indexOfLast { it.first <= max(cur, 0) }.coerceAtLeast(0)
        val diagState = rememberLazyListState()
        val k = prefs.scale
        var voicing by remember(song.videoId) { mutableStateOf(mapOf<String, Int>()) }
        LaunchedEffect(curChange, changes.size) { if (changes.isNotEmpty()) diagState.animateScrollToItem(curChange) }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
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
        if (stripView) {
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

        Spacer(Modifier.height(with(density) { barHeight.toDp() } + 8.dp))
    }

    // the bar at the bottom, always in sight: what plays now and next, time, and the buttons
    Column(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .onSizeChanged { barHeight = it.height }
            .clip(RoundedCornerShape(topStart = Corners.xl, topEnd = Corners.xl))
            .background(p.panel)
            .border(1.dp, p.line, RoundedCornerShape(topStart = Corners.xl, topEnd = Corners.xl))
            .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 6.dp),
    ) {
        if (!mic) NowNextRow(song, queue, upNext, settings.autoNext, nextMissing) { queueOpen = true }
            // play / pause, jump back and forward, and a bar you can drag to any point
            val total = max(1f, song.durationSec.toFloat())
            if (mic) LaunchedEffect(now >= total) {
                if (now >= total && isPlaying) { clock.sync(total); clock.playing = false; isPlaying = false }
            }
            var dragging by remember { mutableStateOf<Float?>(null) }
            Column {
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
                    modifier = Modifier.fillMaxWidth(),
                    thumb = { Box(Modifier.size(18.dp).clip(CircleShape).background(p.accent)) },
                    track = { st ->
                        val f = ((st.value - st.valueRange.start) / (st.valueRange.endInclusive - st.valueRange.start)).coerceIn(0f, 1f)
                        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(p.line)) {
                            Box(Modifier.fillMaxWidth(f).height(4.dp).background(p.accent))
                        }
                    },
                )
                Row {
                    Text(formatTime((dragging ?: (now / total)) * total), color = p.muted, fontSize = TextSizes.caption)
                    Spacer(Modifier.weight(1f))
                    Text(formatTime(total), color = p.muted, fontSize = TextSizes.caption)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SkipButton(forward = false, enabled = onPrev != null) { onPrev?.invoke() }
                RoundButton(AppIconName.Replay10) {
                    val t = max(0f, now - 10f); player?.seekTo(t); clock.sync(t)
                }
                RoundButton(if (isPlaying) AppIconName.Pause else AppIconName.Play, big = true) {
                    if (mic) {
                        // a recording plays along at its own pace, without sound
                        val at = if (now >= total) 0f else now
                        clock.sync(at); clock.playing = !isPlaying; isPlaying = clock.playing
                    } else if (isPlaying) player?.pause() else player?.play()
                }
                RoundButton(AppIconName.Forward10) {
                    val t = minOf(total, now + 10f); player?.seekTo(t); clock.sync(t)
                }
                SkipButton(forward = true, enabled = onNext != null) { onNext?.invoke() }
            }
    }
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
    if (queueOpen) {
        QueueSheet(
            song, queue, upNext, settings.autoNext, nextMissing, related,
            onAutoNext = { on -> onSettings { it.copy(autoNext = on) } },
            onPick = { onPickNext(it) }, onRetry = onRetryNext, onOther = onNextOther,
            onDismiss = { queueOpen = false },
        )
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
            .padding(horizontal = 14.dp, vertical = 7.dp)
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
            .height(if (tall) 64.dp else 52.dp)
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
        Modifier.fillMaxWidth(0.72f).aspectRatio(16f / 9f).clip(RoundedCornerShape(Corners.m)).background(Color(0xD9000000)).padding(10.dp),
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


/** The list a song plays from: its name, its songs and where this one is. */
data class PlayQueue(
    val name: String,
    val pos: Int,
    val songs: List<SavedSong>,
    val onJump: (Int) -> Unit,
    val onShuffle: () -> Unit,
)

/** What "Μετά" says: the next song of the list, or of YouTube, or why there is none. */
private fun nextText(queue: PlayQueue?, upNext: io.github.bmpapad81.akordio.MainViewModel.UpNext?, auto: Boolean, missing: Boolean): String =
    queue?.songs?.getOrNull(queue.pos + 1)?.let { "${queue.pos + 2}/${queue.songs.size} · ${it.title}" }
        ?: when {
            !auto -> if (queue != null) "τέλος της λίστας" else "κανένα"
            upNext != null -> upNext.item.title
            missing -> "δεν βρέθηκε σχετικό"
            else -> "ψάχνω σχετικό…"
        }

/** Top of the bottom bar: "ΠΑΙΖΕΙ ΤΩΡΑ · 3/5", the title, "Μετά: …" and ☰ for the queue. */
@Composable
private fun NowNextRow(
    song: SavedSong, queue: PlayQueue?, upNext: io.github.bmpapad81.akordio.MainViewModel.UpNext?,
    auto: Boolean, missing: Boolean, onOpen: () -> Unit,
) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(Corners.m)).background(p.panel2)
            .clickable(onClick = onOpen).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(width = 44.dp, height = 28.dp).clip(RoundedCornerShape(Corners.s)).background(p.line)) {
            if (song.thumbnail != null) coil.compose.AsyncImage(
                song.thumbnail, null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (queue != null) "ΠΑΙΖΕΙ ΤΩΡΑ · ${queue.pos + 1}/${queue.songs.size}" else "ΠΑΙΖΕΙ ΤΩΡΑ",
                color = p.accent, fontSize = TextSizes.caption, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp,
            )
            Text(song.title, color = p.text, fontSize = TextSizes.small, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Μετά: ", color = p.muted, fontSize = TextSizes.caption)
                val fromList = queue?.songs?.getOrNull(queue.pos + 1) != null
                val ready = !fromList && upNext?.ready != null
                Text(
                    (if (ready) "✓ " else "") + nextText(queue, upNext, auto, missing),
                    color = if (ready) p.good else if (!fromList && (missing || !auto)) p.muted else p.text,
                    fontSize = TextSizes.caption, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Text("☰", color = p.accent, fontSize = TextSizes.title, modifier = Modifier.semantics { contentDescription = "Ουρά" })
    }
}

/** ⏮ / ⏭: a triangle and a bar, drawn, with the 48 dp touch area. */
@Composable
private fun SkipButton(forward: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    val tint = if (enabled) p.text else p.line
    Box(
        Modifier.size(48.dp).semantics { contentDescription = if (forward) "Επόμενο τραγούδι" else "Προηγούμενο τραγούδι" }
            .clip(CircleShape).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.Canvas(Modifier.size(20.dp)) {
            val w = size.width; val h = size.height
            val bar = w * 0.14f
            val path = androidx.compose.ui.graphics.Path().apply {
                if (forward) { moveTo(0f, h * 0.1f); lineTo(w - bar - w * 0.06f, h / 2); lineTo(0f, h * 0.9f) }
                else { moveTo(w, h * 0.1f); lineTo(bar + w * 0.06f, h / 2); lineTo(w, h * 0.9f) }
                close()
            }
            drawPath(path, tint)
            val x = if (forward) w - bar else 0f
            drawRoundRect(tint, topLeft = androidx.compose.ui.geometry.Offset(x, h * 0.1f),
                size = androidx.compose.ui.geometry.Size(bar, h * 0.8f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(bar / 3))
        }
    }
}

/** The queue: the songs of the list, what plays after it, and the related songs of YouTube. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun QueueSheet(
    song: SavedSong, queue: PlayQueue?, upNext: io.github.bmpapad81.akordio.MainViewModel.UpNext?,
    auto: Boolean, missing: Boolean, related: List<io.github.bmpapad81.akordio.data.SongItem>,
    onAutoNext: (Boolean) -> Unit, onPick: (io.github.bmpapad81.akordio.data.SongItem) -> Unit,
    onRetry: () -> Unit, onOther: () -> Unit, onDismiss: () -> Unit,
) {
    val p = LocalPalette.current
    var tab by remember { mutableIntStateOf(0) }
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss, containerColor = p.panel,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Ουρά", "Σχετικά YouTube").forEachIndexed { i, t ->
                    Text(
                        t, color = if (tab == i) p.onAccent else p.muted, fontSize = TextSizes.small,
                        fontWeight = if (tab == i) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.minimumInteractiveComponentSize().clip(RoundedCornerShape(Corners.xl))
                            .background(if (tab == i) p.accent else p.panel2).clickable { tab = i }
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            if (tab == 0) {
                if (queue != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("ΠΑΙΖΕΙ ΑΠΟ: ${queue.name.uppercase()}", color = p.muted, fontSize = TextSizes.caption,
                            fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp, modifier = Modifier.weight(1f))
                        if (queue.pos + 2 < queue.songs.size) AppIcon(
                            AppIconName.Shuffle, p.text, 20.dp, description = "Ανακάτεψε τα επόμενα",
                            modifier = Modifier.minimumInteractiveComponentSize().clip(CircleShape).clickable(onClick = queue.onShuffle),
                        )
                    }
                    androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(queue.songs.size) { i ->
                            val s = queue.songs[i]
                            val state = when { i < queue.pos -> 0; i == queue.pos -> 1; else -> 2 }
                            QueueRow(
                                if (state == 1) "▶" else "${i + 1}", s.title,
                                when (state) { 0 -> "ακούστηκε"; 1 -> "παίζει τώρα"; else -> if (i == queue.pos + 1) "επόμενο" else s.key.pretty() },
                                s.thumbnail, state,
                            ) { if (state != 1) { queue.onJump(i); onDismiss() } }
                        }
                    }
                } else {
                    QueueRow("▶", song.title, "παίζει τώρα", song.thumbnail, 1) {}
                }
                Box(Modifier.padding(vertical = 10.dp).fillMaxWidth().height(1.dp).background(p.line))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (queue != null) "Μετά τη λίστα: σχετικά από YouTube" else "Αυτόματα το επόμενο από YouTube",
                            color = p.text, fontSize = TextSizes.small, fontWeight = FontWeight.SemiBold,
                        )
                        val tail = queue?.songs?.lastOrNull()?.title
                        Text(
                            when {
                                !auto -> if (queue != null) "Κλειστό: η λίστα σταματά στο τέλος" else "Κλειστό: στο τέλος το τραγούδι σταματά"
                                queue != null && queue.pos + 1 < queue.songs.size -> "Όταν τελειώσει το «$tail»"
                                upNext != null -> nextStatus(upNext)
                                missing -> "Δεν βρέθηκε σχετικό τραγούδι"
                                else -> "Ψάχνω σχετικό…"
                            },
                            color = if (upNext?.ready != null && auto) p.good else p.muted, fontSize = TextSizes.caption,
                        )
                    }
                    AppSwitch(auto, onAutoNext)
                }
                if (auto && (queue == null || queue.pos + 1 >= queue.songs.size)) {
                    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (upNext != null) SmallAction("↻ Άλλο σχετικό", onOther)
                        if (missing || upNext == null) SmallAction("↻ Ξαναψάξε", onRetry)
                        if (related.isNotEmpty()) SmallAction("Διάλεξε…") { tab = 1 }
                    }
                }
            } else {
                if (related.isEmpty()) {
                    Text(
                        if (missing) "Δεν βρέθηκαν σχετικά τραγούδια." else "Ψάχνω σχετικά τραγούδια…",
                        color = p.muted, fontSize = TextSizes.small, modifier = Modifier.padding(vertical = 12.dp),
                    )
                    if (missing) SmallAction("↻ Ξαναψάξε", onRetry)
                } else {
                    Text("Πάτα ένα για να παίξει μετά", color = p.muted, fontSize = TextSizes.caption)
                    androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 420.dp)) {
                        items(related.size) { i ->
                            val it = related[i]
                            val chosen = upNext?.item?.videoId == it.videoId
                            QueueRow(
                                if (chosen) "✓" else "${i + 1}", it.title,
                                (if (chosen) "επόμενο · " else "") + formatTime(it.durationSec.toFloat()) +
                                    if (it.durationSec > 600) " · μεγάλο" else "",
                                it.thumbnail, if (chosen) 1 else 2,
                            ) { onPick(it); onAutoNext(true); tab = 0 }
                        }
                    }
                }
            }
        }
    }
}

private fun nextStatus(n: io.github.bmpapad81.akordio.MainViewModel.UpNext): String = when {
    n.ready != null -> "✓ «${n.item.title}» έτοιμο"
    n.failed -> "«${n.item.title}» · θα αναλυθεί όταν έρθει"
    n.fraction != null -> "«${n.item.title}» · αναλύεται ${(n.fraction * 100).toInt()}%"
    else -> "«${n.item.title}» · θα αναλυθεί όταν έρθει (ή με Wi-Fi)"
}

@Composable
private fun SmallAction(text: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    Text(
        text, color = p.text, fontSize = TextSizes.small,
        modifier = Modifier.minimumInteractiveComponentSize().clip(RoundedCornerShape(Corners.m))
            .border(1.dp, p.line, RoundedCornerShape(Corners.m)).clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

/** One song in the queue: number or ▶, picture, title and what it is (played, now, next). */
@Composable
private fun QueueRow(mark: String, title: String, sub: String, thumbnail: String?, state: Int, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.m))
            .background(if (state == 1) p.panel2 else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (state == 1) Box(Modifier.size(width = 3.dp, height = 30.dp).clip(RoundedCornerShape(2.dp)).background(p.accent))
        Text(mark, color = if (state == 1) p.accent else p.muted, fontSize = TextSizes.small, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center, modifier = Modifier.width(26.dp))
        Box(Modifier.size(width = 48.dp, height = 30.dp).clip(RoundedCornerShape(Corners.s)).background(p.line)) {
            if (thumbnail != null) coil.compose.AsyncImage(
                thumbnail, null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                alpha = if (state == 0) 0.5f else 1f,
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = when (state) { 1 -> p.accent; 0 -> p.muted; else -> p.text }, fontSize = TextSizes.small,
                fontWeight = if (state == 1) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = p.muted, fontSize = TextSizes.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
