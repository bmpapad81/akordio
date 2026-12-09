package io.github.bmpapad81.akordio.ui

import android.view.WindowManager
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
fun PlayerScreen(song: SavedSong, onBack: () -> Unit, onReanalyze: () -> Unit) {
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
                "↻", color = p.muted, fontSize = 20.sp,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onReanalyze).padding(8.dp)
            )
        }

        // official YouTube player (with its ads)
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
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(14.dp))
        )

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
        Box(Modifier.fillMaxWidth().height(152.dp)) {
            if (stripView) {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                    Row(Modifier.fillMaxWidth()) {
                        Spacer(Modifier.weight(1f))
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Text("▼", color = p.accent, fontSize = 12.sp)
                        }
                        Spacer(Modifier.weight(5f))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (k in -1..5) {
                            val i = max(cur, 0) + k
                            val barStart = i >= 0 && (i + pad) % 4 == 0
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                BeatCell(label(i), i, cur, barStart, 72)
                                Text(if (i in 0 until n) "${(i + pad) % 4 + 1}" else "", color = p.muted, fontSize = 11.sp)
                            }
                        }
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
                                Box(Modifier.weight(1f)) { BeatCell(label(i), i, cur, false, 34) }
                            }
                        }
                    }
                }
            }
        }

        // next three chords with fingers and frets
        val upcoming = upcomingChords(::chordAt, max(cur, 0), n)
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.panel).border(1.dp, p.line, RoundedCornerShape(14.dp)).padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth()) {
                upcoming.forEachIndexed { idx, c ->
                    val (tag, color, numColor) = when (idx) {
                        0 -> Triple("ΤΩΡΑ", p.accent, p.onAccent)
                        1 -> Triple("ΜΕΤΑ", p.text, p.bg)
                        else -> Triple("ΜΕΤΑ ΑΠΟ ΑΥΤΗ", p.muted, p.bg)
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(tag, color = p.muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(c, color = color, fontSize = 18.sp, fontWeight = FontWeight.Black)
                        ChordDiagram(c, color, numColor)
                        Text(Music.shape(c)?.positionText ?: "", color = p.muted, fontSize = 11.sp)
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Text("Δάχτυλα: 1 δείκτης · 2 μέσος · 3 παράμεσος · 4 μικρό", color = p.muted, fontSize = 11.sp)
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

        // play / pause and progress
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(52.dp).clip(RoundedCornerShape(26.dp)).background(p.accent)
                    .clickable { if (isPlaying) player?.pause() else player?.play() },
                contentAlignment = Alignment.Center
            ) {
                Text(if (isPlaying) "❚❚" else "▶", color = p.onAccent, fontSize = 18.sp, fontWeight = FontWeight.Black)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                val total = max(1f, song.durationSec.toFloat())
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(p.line)) {
                    Box(
                        Modifier.fillMaxWidth((now / total).coerceIn(0f, 1f)).height(6.dp)
                            .clip(RoundedCornerShape(3.dp)).background(p.accent)
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row {
                    Text(formatTime(now), color = p.muted, fontSize = 12.sp)
                    Spacer(Modifier.weight(1f))
                    Text(formatTime(total), color = p.muted, fontSize = 12.sp)
                }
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

private fun upcomingChords(chordAt: (Int) -> String, from: Int, n: Int): List<String> {
    val out = ArrayList<String>()
    var i = from
    while (out.size < 3 && i < n) {
        val c = chordAt(i)
        if (c != "N" && c != out.lastOrNull()) out.add(c)
        i++
    }
    if (out.isEmpty()) out.add("N")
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
private fun BeatCell(label: String, i: Int, cur: Int, barStart: Boolean, heightDp: Int) {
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
    Box(
        Modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .graphicsLayer { if (isCur) { scaleX = 1.06f; scaleY = 1.06f } }
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(if (barStart) 2.dp else 1.dp, if (barStart) p.dim else p.line, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = fg, fontSize = 17.sp, fontWeight = FontWeight.Bold)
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
