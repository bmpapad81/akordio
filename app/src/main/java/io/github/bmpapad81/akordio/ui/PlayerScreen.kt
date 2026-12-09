package io.github.bmpapad81.akordio.ui

import android.view.WindowManager
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import io.github.bmpapad81.akordio.music.Music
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

@Composable
fun PlayerScreen(
    song: SavedSong,
    onBack: () -> Unit,
    onReanalyze: () -> Unit,
    isFavorite: Boolean = false,
    onToggleFavorite: () -> Unit = {},
    lists: List<SongList> = emptyList(),
    onAddToList: (String) -> Unit = {},
    onCreateListAndAdd: (String) -> Unit = {},
    onExportPdf: (Int) -> Unit = {},
    onExportPdfOwnLyrics: (Int) -> Unit = {},
) {
    val p = LocalPalette.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val activity = LocalActivity.current

    var transpose by rememberSaveable(song.videoId) { mutableIntStateOf(0) }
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

    // keep the screen on while playing along
    DisposableEffect(Unit) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    LaunchedEffect(Unit) {
        while (true) withFrameNanos { t -> now = clock.position(t) }
    }
    LaunchedEffect(now >= (loopB ?: Float.MAX_VALUE)) {
        val a = loopA; val b = loopB
        if (a != null && b != null && now >= b) player?.seekTo(a)
    }

    val beats = song.beats
    val n = beats.size
    val cur = currentBeat(beats, now)
    fun chordAt(i: Int): String = if (i in 0 until n) Music.transpose(song.chords[i], transpose) else "N"
    fun isChange(i: Int): Boolean = i <= 0 || chordAt(i) != chordAt(i - 1)
    fun label(i: Int): String {
        if (i !in 0 until n) return ""
        val c = chordAt(i)
        return if (isChange(i) || i == cur) (if (c == "N") "–" else c) else "·"
    }

    val pad = (4 - song.downbeat % 4) % 4
    val rows = (pad + n + 3) / 4
    val curRow = if (cur >= 0) (cur + pad) / 4 else 0
    val key = Music.transpose(song.key, transpose)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // top bar
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("‹", color = p.text, fontSize = 30.sp, modifier = Modifier.clickable(onClick = onBack).padding(end = 12.dp))
            Column(Modifier.weight(1f)) {
                Text(song.title, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${song.artist} · ${Music.keyNameGreek(key)}", color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
                if (isFavorite) "♥" else "♡", color = if (isFavorite) p.accent else p.muted, fontSize = 22.sp,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onToggleFavorite).padding(8.dp)
            )
            Box {
                Text(
                    "⋮", color = p.muted, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { menuOpen = true }.padding(horizontal = 10.dp, vertical = 8.dp)
                )
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text("Πρόσθεσε σε λίστα") }, onClick = { menuOpen = false; listDialog = true })
                    DropdownMenuItem(text = { Text("Φύλλο συγχορδιών με στίχους (PDF)") }, onClick = { menuOpen = false; onExportPdf(transpose) })
                    DropdownMenuItem(text = { Text("Φύλλο με δικούς μου στίχους (PDF)") }, onClick = { menuOpen = false; onExportPdfOwnLyrics(transpose) })
                    DropdownMenuItem(text = { Text("Ανάλυση ξανά") }, onClick = { menuOpen = false; onReanalyze() })
                }
            }
        }
        if (listDialog) {
            AddToListDialog(lists, onDismiss = { listDialog = false }, onPick = { onAddToList(it); listDialog = false },
                onCreate = { onCreateListAndAdd(it); listDialog = false })
        }

        // official YouTube player (with its ads), a little smaller so the chords get more room
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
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
                        }

                        override fun onPlaybackRateChange(youTubePlayer: YouTubePlayer, playbackRate: PlayerConstants.PlaybackRate) {
                            clock.rate = playbackRate.toFloat()
                        }
                    })
                    getYouTubePlayerWhenReady(object : YouTubePlayerCallback {
                        override fun onYouTubePlayer(youTubePlayer: YouTubePlayer) {
                            player = youTubePlayer
                            youTubePlayer.cueVideo(song.videoId, 0f)
                        }
                    })
                }
            },
            onRelease = { view ->
                lifecycle.removeObserver(view)
                view.release()
            },
            modifier = Modifier.fillMaxWidth(0.72f).aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp))
        )
        }

        // view switch + position
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.clip(RoundedCornerShape(10.dp)).background(p.panel).border(1.dp, p.line, RoundedCornerShape(10.dp)).padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Segment("Πλέγμα", !stripView) { stripView = false }
                Segment("Ταινία", stripView) { stripView = true }
            }
            Spacer(Modifier.weight(1f))
            val bar = if (cur >= 0) (cur + pad) / 4 + 1 else 1
            Text("ΜΠΑΡΑ $bar/$rows · ${"%.0f".format(song.bpm)} BPM", color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }

        // beats
        Box(Modifier.fillMaxWidth().height(if (stripView) 72.dp else 152.dp)) {
            if (stripView) {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        for (k in -1..6) {
                            val i = max(cur, 0) + k
                            val barStart = i >= 0 && (i + pad) % 4 == 0
                            Box(Modifier.weight(1f)) { BeatCell(label(i), i, cur, barStart, square = true) }
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Row(Modifier.fillMaxWidth()) {
                        Spacer(Modifier.weight(1f))
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Box(Modifier.size(width = 24.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(p.accent))
                        }
                        Spacer(Modifier.weight(6f))
                    }
                }
            } else {
                val listState = rememberLazyListState()
                LaunchedEffect(curRow) { listState.animateScrollToItem(max(0, curRow - 1)) }
                LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    items(rows) { r ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("${r + 1}", color = p.dim, fontSize = 11.sp, modifier = Modifier.width(22.dp))
                            for (c in 0 until 4) {
                                val i = r * 4 + c - pad
                                Box(Modifier.weight(1f)) { BeatCell(label(i), i, cur, false, square = false) }
                            }
                        }
                    }
                }
            }
        }

        // chord diagrams of the song, in order; the one playing now is bigger and coloured
        val changes = remember(song.videoId, transpose) { chordChanges(::chordAt, n) }
        val curChange = changes.indexOfLast { it.first <= max(cur, 0) }.coerceAtLeast(0)
        val diagState = rememberLazyListState()
        LaunchedEffect(curChange) { if (changes.isNotEmpty()) diagState.animateScrollToItem(max(0, curChange - 1)) }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.panel).border(1.dp, p.line, RoundedCornerShape(14.dp)).padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            LazyRow(
                state = diagState,
                modifier = Modifier.fillMaxWidth().height(184.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                contentPadding = PaddingValues(horizontal = 10.dp)
            ) {
                itemsIndexed(changes) { idx, change ->
                    val now0 = idx == curChange
                    val w by animateDpAsState(if (now0) 128.dp else if (idx < curChange) 90.dp else 104.dp, label = "diagram")
                    val ink = when {
                        now0 -> p.accent
                        idx < curChange -> p.dim
                        else -> p.text
                    }
                    ChordDiagram(change.second, ink, if (now0) p.onAccent else p.bg, if (now0) p.accent else p.text, width = w)
                }
            }
            val nowShape = changes.getOrNull(curChange)?.let { Music.shape(it.second) }
            Text(
                listOfNotNull(nowShape?.positionText, "Δάχτυλα: 1 δείκτης · 2 μέσος · 3 παράμεσος · 4 μικρό").joinToString("  ·  "),
                color = p.muted, fontSize = 11.sp
            )
        }

        // tools
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Tool("Τόνος", Modifier.weight(1.4f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("−", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { transpose = (transpose - 1).coerceAtLeast(-11) }.padding(horizontal = 8.dp))
                    Text(if (transpose > 0) "+$transpose" else "$transpose", color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text("+", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { transpose = (transpose + 1).coerceAtMost(11) }.padding(horizontal = 8.dp))
                }
            }
            Tool("Capo", Modifier.weight(1f)) {
                val capo = Music.capoFor(transpose)
                Text(if (capo != null) "${capo}ο" else "Όχι", color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            Tool("Ταχύτητα", Modifier.weight(1f).clickable {
                rateIdx = (rateIdx + 1) % RATES.size
                player?.setPlaybackRate(RATES[rateIdx].second)
            }) {
                Text("${RATES[rateIdx].first}×", color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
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
                    color = if (loopA != null) p.accent else p.text, fontSize = 13.sp, fontWeight = FontWeight.Bold
                )
            }
        }
        if (transpose > 0 && Music.capoFor(transpose) != null) {
            Text(
                "Ή κράτα τα αρχικά σχήματα με capo στο ${Music.capoFor(transpose)}ο τάστο.",
                color = p.muted, fontSize = 12.sp
            )
        }

        // play / pause, jump back and forward, and a bar you can drag to any point
        val total = max(1f, song.durationSec.toFloat())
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
                modifier = Modifier.fillMaxWidth()
            )
            Row {
                Text(formatTime((dragging ?: (now / total)) * total), color = p.muted, fontSize = 12.sp)
                Spacer(Modifier.weight(1f))
                Text(formatTime(total), color = p.muted, fontSize = 12.sp)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            RoundButton("−10″", p.panel, p.text) {
                val t = max(0f, now - 10f); player?.seekTo(t); clock.sync(t)
            }
            Spacer(Modifier.width(24.dp))
            RoundButton(if (isPlaying) "❚❚" else "▶", p.accent, p.onAccent, big = true) {
                if (isPlaying) player?.pause() else player?.play()
            }
            Spacer(Modifier.width(24.dp))
            RoundButton("+10″", p.panel, p.text) {
                val t = minOf(total, now + 10f); player?.seekTo(t); clock.sync(t)
            }
        }
        Spacer(Modifier.height(8.dp))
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
        fontSize = 14.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) p.panel2 else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp)
    )
}

@Composable
private fun BeatCell(label: String, i: Int, cur: Int, barStart: Boolean, square: Boolean) {
    val p = LocalPalette.current
    val isCur = i == cur
    val past = i < cur
    val bg = when {
        isCur -> p.accent
        past -> p.past
        else -> p.panel
    }
    val fg = when {
        isCur -> p.onAccent
        past -> p.dim
        label == "·" -> p.string
        else -> p.text
    }
    val shape = RoundedCornerShape(6.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .then(if (square) Modifier.aspectRatio(1f) else Modifier.height(34.dp))
            .clip(shape)
            .background(bg)
            .border(if (barStart) 2.dp else 1.dp, if (barStart) p.dim else p.line, shape),
        contentAlignment = if (square) Alignment.TopStart else Alignment.Center
    ) {
        Text(
            if (square && label == "·") "" else label,
            color = fg,
            fontSize = if (square) 14.sp else 17.sp,
            fontWeight = FontWeight.Bold,
            modifier = if (square) Modifier.padding(start = 5.dp, top = 3.dp) else Modifier
        )
    }
}

@Composable
private fun RoundButton(text: String, bg: Color, fg: Color, big: Boolean = false, onClick: () -> Unit) {
    val size = if (big) 60.dp else 48.dp
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size / 2)).background(bg).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = fg, fontSize = if (big) 20.sp else 13.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun Tool(title: String, modifier: Modifier, content: @Composable () -> Unit) {
    val p = LocalPalette.current
    Column(
        modifier
            .height(52.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(p.panel)
            .border(1.dp, p.line, RoundedCornerShape(12.dp)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(title, color = p.muted, fontSize = 11.sp)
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
                        "${l.name}  ·  ${l.videoIds.size}", color = p.text, fontSize = 16.sp,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { onPick(l.id) }
                            .padding(vertical = 10.dp, horizontal = 6.dp)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text("Νέα λίστα", color = p.muted, fontSize = 13.sp)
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
