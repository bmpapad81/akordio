package io.github.bmpapad81.akordio.ui

import io.github.bmpapad81.akordio.music.pretty
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.text.font.FontFamily
import io.github.bmpapad81.akordio.audio.Voice
import kotlinx.coroutines.delay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import io.github.bmpapad81.akordio.audio.ChordListener
import io.github.bmpapad81.akordio.MainViewModel
import io.github.bmpapad81.akordio.data.MicSongs
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import io.github.bmpapad81.akordio.audio.Metronome
import io.github.bmpapad81.akordio.audio.Tuner
import io.github.bmpapad81.akordio.music.Instrument
import io.github.bmpapad81.akordio.music.Music
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** A tuning for the tuner: the open strings, lowest first. */
private class Tuning(val name: String, val notes: IntArray)

private val TUNINGS = listOf(
    Tuning("Κανονικό", intArrayOf(40, 45, 50, 55, 59, 64)),
    Tuning("Drop D", intArrayOf(38, 45, 50, 55, 59, 64)),
    Tuning("½ τόνο κάτω", intArrayOf(39, 44, 49, 54, 58, 63)),
    Tuning("Open G", intArrayOf(38, 43, 50, 55, 59, 62)),
    Tuning("DADGAD", intArrayOf(38, 45, 50, 55, 57, 62)),
    Tuning("Μπουζούκι 4χορδο", Instrument.Bouzouki4.tuning),
    Tuning("Μπουζούκι 3χορδο", Instrument.Bouzouki3.tuning),
    Tuning("Ουκουλέλε", Instrument.Ukulele.tuning),
)

/** Time signatures of the metronome: one entry per click (2 = first beat, 1 = start of a group). */
private val METERS = listOf(
    "2/4" to intArrayOf(2, 0),
    "3/4" to intArrayOf(2, 0, 0),
    "4/4" to intArrayOf(2, 0, 0, 0),
    "6/8" to intArrayOf(2, 0, 0, 1, 0, 0),
    "7/8" to intArrayOf(2, 0, 0, 1, 0, 1, 0),
    "9/8" to intArrayOf(2, 0, 1, 0, 1, 0, 1, 0, 0),
)

private val PAGES = listOf("Κουρδιστήρι", "Συγχορδίες", "Μετρονόμος")

/** The "Κούρδισμα" tab: tuner, chords heard by the microphone, metronome. Swipe between them. */
@Composable
fun ToolsScreen(vm: MainViewModel) {
    val context = LocalContext.current
    remember { ToolPrefs.init(context) }
    androidx.compose.runtime.CompositionLocalProvider(LocalPalette provides neonPalette()) { ToolsBody(vm) }
}

@Composable
private fun ToolsBody(vm: MainViewModel) {
    val instrument = vm.settings.instrument
    val p = LocalPalette.current
    val pager = rememberPagerState { PAGES.size }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().drawBehind { spaceBackground() }) {
        Row(
            Modifier.fillMaxWidth().padding(top = 14.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            PAGES.forEachIndexed { i, title ->
                val on = pager.currentPage == i
                Column(
                    Modifier.clip(RoundedCornerShape(Corners.m)).clickable { scope.launch { pager.animateScrollToPage(i) } }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        title, color = if (on) p.text else p.dim, fontSize = TextSizes.body,
                        fontWeight = if (on) FontWeight.ExtraBold else FontWeight.Medium,
                    )
                    Spacer(Modifier.height(5.dp))
                    Box(Modifier.width(28.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(if (on) p.accent else Color.Transparent))
                }
            }
        }
        HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
            val active = pager.settledPage == page
            Box(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
                when (page) {
                    0 -> MicGate("Το κουρδιστήρι") { TunerPane(instrument, active) }
                    1 -> MicGate("Η αναγνώριση συγχορδιών") { ChordsPane(vm, active) }
                    else -> MetronomePane()
                }
            }
        }
    }
}

/** Asks for the microphone once; nothing is recorded or saved. */
@Composable
private fun MicGate(what: String, content: @Composable () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    var allowed by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    if (allowed) { content(); return }
    Column(
        Modifier.fillMaxWidth().padding(top = 60.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            "$what χρειάζεται το μικρόφωνο για να ακούει το όργανο. Δεν ηχογραφεί και δεν αποθηκεύει τίποτα.",
            color = p.muted, fontSize = TextSizes.body, textAlign = TextAlign.Center,
        )
        Text(
            "Επίτρεψε το μικρόφωνο", color = p.onAccent, fontWeight = FontWeight.Bold,
            modifier = Modifier.clip(RoundedCornerShape(24.dp)).background(p.accent)
                .clickable { ask.launch(Manifest.permission.RECORD_AUDIO) }
                .padding(horizontal = 22.dp, vertical = 12.dp),
        )
    }
}

/** A rounded label with ▾ that opens a short menu. */
@Composable
private fun Picker(label: String, value: String, options: List<String>, onPick: (Int) -> Unit) {
    val p = LocalPalette.current
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.clip(RoundedCornerShape(Corners.xl)).background(p.panel).clickable { open = true }
                .padding(horizontal = 16.dp, vertical = 9.dp),
        ) {
            Text("$label: ", color = p.muted, fontSize = TextSizes.body)
            Text(value, color = p.text, fontSize = TextSizes.body, fontWeight = FontWeight.Bold)
            Text("  ▾", color = p.muted, fontSize = TextSizes.small)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEachIndexed { i, o -> DropdownMenuItem(text = { Text(o) }, onClick = { open = false; onPick(i) }) }
        }
    }
}

@Composable
private fun TunerPane(instrument: Instrument, active: Boolean) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val tuner = remember { Tuner() }
    val initial = when (instrument) {
        Instrument.Bouzouki4 -> 5
        Instrument.Bouzouki3 -> 6
        Instrument.Ukulele -> 7
        else -> 0
    }
    var tuningIdx by rememberSaveable { mutableIntStateOf(initial) }
    var locked by rememberSaveable { mutableStateOf<Int?>(null) }
    val look = ToolPrefs.look
    val voiceOn = ToolPrefs.voice
    val noiseOn = ToolPrefs.noise
    var voiceMissing by remember { mutableStateOf(false) }
    val tuning = TUNINGS[tuningIdx]
    val pairs = tuningIdx == 5 || tuningIdx == 6
    tuner.targets = tuning.notes
    tuner.locked = locked

    DisposableEffect(active) {
        if (active) tuner.start(scope)
        onDispose { tuner.stop() }
    }
    val voice = remember(voiceOn) { if (voiceOn) Voice(context) { voiceMissing = true } else null }
    DisposableEffect(voice) { onDispose { voice?.close() } }

    val r by tuner.reading.collectAsState()
    val heard = r.hz != null
    val string = r.string.coerceIn(0, tuning.notes.size - 1)
    val shown = locked ?: string
    // a little stickiness, so a note right on the edge does not flicker or buzz again and again
    val hold = remember { booleanArrayOf(false) }
    val inTune = heard && abs(r.cents) <= (if (hold[0]) 8f else 5f)
    hold[0] = inTune
    val cents by animateFloatAsState(if (heard) r.cents else 0f, label = "cents")
    val done = remember(tuningIdx) { mutableStateListOf<Int>() }
    val flash = remember { Animatable(0f) }
    LaunchedEffect(inTune, shown) {
        if (inTune) {
            if (ToolPrefs.haptic) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            if (shown !in done) done.add(shown)
            flash.snapTo(1f)
            flash.animateTo(0f, tween(900))
        }
    }
    // the voice waits until the note is steady, and does not repeat itself too often
    val cue = when {
        !heard -> null
        inTune -> "εντάξει"
        r.cents < -15 -> "σφίξε"
        r.cents < 0 -> "σφίξε λίγο"
        r.cents > 15 -> "χαλάρωσε"
        else -> "χαλάρωσε λίγο"
    }
    var lastCue by remember { mutableStateOf<String?>(null) }
    var lastAt by remember { mutableStateOf(0L) }
    LaunchedEffect(cue, voice) {
        if (cue == null || voice == null) return@LaunchedEffect
        delay(700)
        val now = System.currentTimeMillis()
        if (cue != lastCue || now - lastAt > 3500) {
            voice.say(cue); lastCue = cue; lastAt = now
        }
    }
    val spin = rememberInfiniteTransition(label = "spin")
    val phase by spin.animateFloat(
        0f, 2f * PI.toFloat(), infiniteRepeatable(tween(if (heard) 1600 else 5000, easing = LinearEasing)), label = "phase",
    )
    val frame = TunerFrame(tuning.notes.size, shown, done.toSet(), heard, inTune, cents, phase, flash.value, pairs)
    val noisy = noiseOn && r.noisy && !heard

    Column(Modifier.fillMaxSize().padding(top = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            NeonMenuChip(tuning.name, TUNINGS.map { it.name }, tuningIdx) { tuningIdx = it; locked = null }
            LookChip(withNoise = true)
            NeonChip(if (voiceOn) "🔊 Φωνή" else "🔈 Φωνή", on = voiceOn) {
                ToolPrefs.changeVoice(!voiceOn); voiceMissing = false
            }
        }
        if (voiceOn && voiceMissing) {
            Text(
                "Το κινητό δεν έχει ελληνική φωνή. Πρόσθεσέ τη από τις ρυθμίσεις του κινητού (Μετατροπή κειμένου σε ομιλία).",
                color = Neon.amber, fontSize = TextSizes.caption, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Neon.space)
                .border(1.dp, Neon.cyan.copy(alpha = 0.18f), RoundedCornerShape(26.dp)),
        ) {
            Canvas(Modifier.fillMaxSize()) { neonGrid() }
            Column(Modifier.fillMaxSize().padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val noteCol = if (inTune) Neon.mint else Neon.ice
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        Tuner.noteName(tuning.notes[shown]), color = if (heard || locked != null) noteCol else Neon.label,
                        fontSize = 58.sp, fontWeight = FontWeight.Black, lineHeight = 58.sp,
                        style = androidx.compose.ui.text.TextStyle(
                            shadow = androidx.compose.ui.graphics.Shadow(if (inTune) Neon.green else Neon.cyan, blurRadius = 30f),
                        ),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.padding(bottom = 8.dp)) {
                        Text(
                            if (heard) "%.1f Hz".format(r.hz) else "${tuning.notes.size - shown}η χορδή",
                            color = Neon.label, fontSize = TextSizes.caption, fontFamily = FontFamily.Monospace,
                        )
                        Text(
                            when {
                                !heard -> if (locked != null) "κλειδωμένη" else "αυτόματο"
                                inTune -> "0 cents · LOCKED"
                                else -> "%+d cents · %dη χορδή".format(r.cents.roundToInt(), tuning.notes.size - shown)
                            },
                            color = when { !heard -> Neon.label; inTune -> Neon.mint; r.cents < 0 -> Neon.amber; else -> Neon.blue },
                            fontSize = TextSizes.caption, fontFamily = FontFamily.Monospace,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp)) {
                    when (look) {
                        TunerLook.Laser -> LaserView(frame)
                        TunerLook.Planet -> PlanetView(frame)
                        TunerLook.Hologram -> HologramView(frame)
                    }
                    if (look == TunerLook.Laser) {
                        // tap a beam to lock that string
                        Row(Modifier.fillMaxSize()) {
                            tuning.notes.indices.forEach { i ->
                                Box(Modifier.weight(1f).fillMaxHeight().clickable { locked = if (locked == i) null else i })
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                StringRow(tuning.notes, shown, done, locked, heard, circles = look != TunerLook.Laser) {
                    locked = if (locked == it) null else it
                }
                Spacer(Modifier.height(10.dp))
                val (msg, col) = when {
                    !heard -> "Παίξε μια χορδή" to Neon.label
                    inTune -> "✓ ΚΟΥΡΔΙΣΤΗΚΕ" to Neon.mint
                    r.cents < -15 -> "↑ ΣΦΙΞΕ" to Neon.amber
                    r.cents < 0 -> "↑ ΣΦΙΞΕ ΛΙΓΟ" to Neon.amber
                    r.cents > 15 -> "↓ ΧΑΛΑΡΩΣΕ" to Neon.blue
                    else -> "↓ ΧΑΛΑΡΩΣΕ ΛΙΓΟ" to Neon.blue
                }
                Text(
                    msg, color = col, fontSize = TextSizes.headline, fontWeight = FontWeight.Black,
                    style = androidx.compose.ui.text.TextStyle(
                        shadow = androidx.compose.ui.graphics.Shadow(col.copy(alpha = 0.8f), blurRadius = 24f),
                    ),
                )
                if (noisy) {
                    Row(
                        Modifier.padding(top = 10.dp, start = 14.dp, end = 14.dp).fillMaxWidth()
                            .clip(RoundedCornerShape(Corners.l)).background(Neon.amber.copy(alpha = 0.08f))
                            .border(1.dp, Neon.amber.copy(alpha = 0.35f), RoundedCornerShape(Corners.l))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("⚠", color = Neon.amber, fontSize = TextSizes.title)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("Πολύς θόρυβος γύρω", color = Color(0xFFFDE68A), fontSize = TextSizes.small, fontWeight = FontWeight.Bold)
                            Text("Φέρε το κινητό πιο κοντά στο όργανο", color = Color(0xFFCBB26A), fontSize = TextSizes.caption)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

/** Note names under the picture: under each beam for the laser, round buttons for the other looks. */
@Composable
private fun StringRow(
    notes: IntArray, shown: Int, done: List<Int>, locked: Int?, heard: Boolean, circles: Boolean, onTap: (Int) -> Unit,
) {
    if (!circles) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
            notes.forEachIndexed { i, midi ->
                val col = when { i == shown && (heard || locked != null) -> Neon.ice; i in done -> Neon.mint; else -> Neon.idle }
                Box(Modifier.weight(1f).clip(RoundedCornerShape(Corners.m)).clickable { onTap(i) }.padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                    Text(
                        Tuner.noteName(midi) + if (locked == i) " 🔒" else "", color = col, fontSize = TextSizes.body,
                        fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace,
                    )
                }
            }
        }
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        notes.forEachIndexed { i, midi ->
            val on = i == shown && (heard || locked != null)
            val edge = when { on -> Neon.cyan; i in done -> Neon.green; else -> Neon.cyan.copy(alpha = 0.3f) }
            Box(
                Modifier.size(44.dp).clip(CircleShape)
                    .background(if (on) Neon.cyan.copy(alpha = 0.18f) else Color.Transparent)
                    .border(if (locked == i) 2.5.dp else 1.5.dp, if (locked == i) Neon.ice else edge, CircleShape)
                    .clickable { onTap(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    Tuner.noteName(midi), color = when { on -> Neon.ice; i in done -> Neon.mint; else -> Neon.label },
                    fontSize = TextSizes.body, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace,
                )
            }
        }
    }
}

@Composable
private fun NeonChip(text: String, on: Boolean = false, onClick: () -> Unit) {
    val p = LocalPalette.current
    Text(
        text, color = if (on) p.accent else p.muted, fontSize = TextSizes.small, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
        modifier = Modifier.clip(RoundedCornerShape(Corners.l))
            .border(1.dp, if (on) p.accent else p.line, RoundedCornerShape(Corners.l))
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

@Composable
private fun NeonMenuChip(value: String, options: List<String>, selected: Int, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        NeonChip("$value ▾") { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEachIndexed { i, o ->
                DropdownMenuItem(
                    text = { Text(if (i == selected) "✓ $o" else o, fontWeight = if (i == selected) FontWeight.Bold else FontWeight.Normal) },
                    onClick = { open = false; onPick(i) },
                )
            }
        }
    }
}

/** "✦ Λέιζερ": the look of all the tools; in the tuner also the noise warning. */
@Composable
private fun LookChip(withNoise: Boolean = false) {
    var open by remember { mutableStateOf(false) }
    val look = ToolPrefs.look
    Box {
        NeonChip("✦ ${look.label}") { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Text("Εμφάνιση (για όλα τα εργαλεία)", fontSize = TextSizes.caption, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            TunerLook.entries.forEach { l ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text((if (l == look) "◉ " else "○ ") + l.label, fontWeight = FontWeight.Bold)
                            Text(l.note, fontSize = TextSizes.caption)
                        }
                    },
                    onClick = { open = false; ToolPrefs.changeLook(l) },
                )
            }
            if (withNoise) DropdownMenuItem(
                text = { Text((if (ToolPrefs.noise) "☑ " else "☐ ") + "Προειδοποίηση για θόρυβο") },
                onClick = { ToolPrefs.changeNoise(!ToolPrefs.noise) },
            )
        }
    }
}

/** The dark panel with a grid that holds the picture of each tool. */
@Composable
private fun NeonPanel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Neon.space)
            .border(1.dp, Neon.cyan.copy(alpha = 0.18f), RoundedCornerShape(26.dp)),
    ) {
        Canvas(Modifier.fillMaxSize()) { neonGrid() }
        content()
    }
}

@Composable
private fun glowStyle(c: Color, r: Float = 26f) = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(c, blurRadius = r))

@Composable
private fun ChordsPane(vm: MainViewModel, active: Boolean) {
    val prefs = LocalDiagramPrefs.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listener = remember { MicSession.listener(context) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    // listens only while this page shows; stops when the app goes to the background
    DisposableEffect(active, owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            when (e) {
                androidx.lifecycle.Lifecycle.Event.ON_START -> if (active) listener.start(scope)
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> listener.stop()
                else -> {}
            }
        }
        if (active) listener.start(scope)
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs); listener.stop() }
    }
    val h by listener.heard.collectAsState()
    // which saved song is playing: compared every few seconds, in any key
    val profiles = remember(vm.allSongs) { vm.allSongs.map { MicSongs.profile(it.chords, it) } }
    var matches by remember { mutableStateOf<List<MicSongs.Match>>(emptyList()) }
    val tick = h.recent.size / 6 + (if (h.recent.size >= 120) (System.currentTimeMillis() / 3000).toInt() else 0)
    LaunchedEffect(tick, profiles) {
        val heard = h.recent
        matches = withContext(Dispatchers.Default) { MicSongs.match(heard, profiles) }
    }
    val chord = h.chord ?: h.trail.lastOrNull()
    val live = h.chord != null
    val look = ToolPrefs.look
    var showDiagram by remember { mutableStateOf(false) }
    val spin = rememberInfiniteTransition(label = "chords")
    val phase by spin.animateFloat(0f, 2f * PI.toFloat(), infiniteRepeatable(tween(6000, easing = LinearEasing)), label = "phase")
    val sure by animateFloatAsState(if (live) h.confidence.coerceIn(0f, 1f) else 0.25f, label = "sure")

    Column(Modifier.fillMaxSize().padding(top = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val status = when {
                h.error != null -> h.error!!
                h.loading -> "Φορτώνει το μοντέλο…"
                live -> "● Ακούω · " + if (h.confidence > 0.75f) "σίγουρο" else "πιθανό"
                else -> "● Ακούω…"
            }
            Text(
                status, color = if (live) Color(0xFFFCA5A5) else Neon.label, fontSize = TextSizes.small,
                modifier = Modifier.clip(RoundedCornerShape(Corners.l))
                    .border(1.dp, if (live) Color(0x80EF4444) else Neon.cyan.copy(alpha = 0.25f), RoundedCornerShape(Corners.l))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
            if (!h.recording) NeonChip("● Καταγραφή") { listener.startRecording() }
            LookChip()
        }
        if (h.recording) {
            Spacer(Modifier.height(10.dp))
            RecordingBar(h.recorded) { MicSession.finish(listener.stopRecording()) }
        }
        Spacer(Modifier.height(10.dp))
        NeonPanel(Modifier.weight(1f)) {
            Column(Modifier.fillMaxSize().padding(vertical = 14.dp, horizontal = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (chord == null) {
                    Spacer(Modifier.weight(1f))
                    Text("–", color = Neon.idle, fontSize = 96.sp, fontWeight = FontWeight.Black)
                    Text("Παίξε στο όργανο ή βάλε ένα τραγούδι να παίζει δίπλα", color = Neon.label, fontSize = TextSizes.small, textAlign = TextAlign.Center)
                    Spacer(Modifier.weight(1f))
                } else {
                    val shape = Music.shape(chord, prefs.instrument, prefs.leftHanded)
                    val diagram = look == TunerLook.Laser || showDiagram
                    if (diagram) {
                        Text(
                            chord.pretty(), color = Neon.ice, fontSize = 60.sp, fontWeight = FontWeight.Black, lineHeight = 60.sp,
                            style = glowStyle(Neon.cyan),
                        )
                        Text(Music.keyNameGreek(chord), color = Neon.label, fontSize = TextSizes.caption, fontFamily = FontFamily.Monospace)
                    }
                    Box(
                        Modifier.weight(1f).fillMaxWidth()
                            .clickable(enabled = look != TunerLook.Laser) { showDiagram = !showDiagram },
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            diagram && shape != null -> NeonChordDiagram(shape)
                            diagram -> {
                                val notes = Music.pitchClasses(chord)?.joinToString(" · ") { Tuner.noteName(it) } ?: ""
                                Text(notes, color = Neon.cyan, fontSize = TextSizes.display, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                            }
                            look == TunerLook.Planet -> ChordPlanet(chord, h.trail.dropLast(1), sure, live, phase)
                            else -> ChordHologram(chord, Music.pitchClasses(chord), sure, phase)
                        }
                    }
                    Text(
                        when {
                            look == TunerLook.Laser -> ""
                            showDiagram -> "πάτα για να γυρίσεις πίσω"
                            look == TunerLook.Hologram ->
                                (Music.pitchClasses(chord)?.joinToString(" · ") { Tuner.noteName(it) } ?: "") +
                                    (if (live) "  ·  σιγουριά ${(h.confidence * 100).roundToInt()}%" else "")
                            else -> Music.keyNameGreek(chord) + " · πάτα για το διάγραμμα"
                        },
                        color = Neon.label, fontSize = TextSizes.caption, fontFamily = FontFamily.Monospace, textAlign = TextAlign.Center,
                    )
                }
            }
        }
        if (h.trail.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                val last = h.trail.takeLast(6)
                last.forEachIndexed { i, c ->
                    val now = i == last.lastIndex
                    Text(
                        c.pretty(), color = if (now) Neon.ice else Neon.label, fontSize = TextSizes.body,
                        fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace,
                        modifier = Modifier.clip(RoundedCornerShape(Corners.m))
                            .background(if (now) Neon.cyan.copy(alpha = 0.12f) else Color.Transparent)
                            .border(1.dp, if (now) Neon.cyan else Neon.cyan.copy(alpha = 0.2f), RoundedCornerShape(Corners.m))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                h.key?.let {
                    Text("Τονικότητα: ", color = Neon.label, fontSize = TextSizes.caption, fontFamily = FontFamily.Monospace)
                    Text(Music.keyNameGreek(it), color = Color(0xFF5EEAD4), fontSize = TextSizes.caption, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    Text("  ·  ", color = Neon.label, fontSize = TextSizes.caption)
                }
                Text(
                    "Καθαρισμός", color = Color(0xFF5EEAD4), fontSize = TextSizes.caption, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace,
                    modifier = Modifier.clip(RoundedCornerShape(Corners.s)).clickable { listener.clear() }.padding(horizontal = 6.dp, vertical = 6.dp),
                )
            }
        }
        if (matches.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            MatchCard(matches) { vm.openSaved(it) }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "🔎 Τι τραγούδι είναι;", color = Neon.ice, fontSize = TextSizes.small, fontWeight = FontWeight.Bold,
            modifier = Modifier.clip(RoundedCornerShape(Corners.l))
                .border(1.dp, Neon.cyan.copy(alpha = 0.45f), RoundedCornerShape(Corners.l))
                .clickable { identifySong(context) { listener.stop() } }
                .padding(horizontal = 14.dp, vertical = 8.dp),
        )
        Spacer(Modifier.height(10.dp))
    }
    MicSession.pending?.let { steps ->
        if (vm.preview == null) RecordingSheet(vm, steps)
    }
}

/** The microphone page's listener, kept while the app runs, so a recording survives a change of tab. */
private object MicSession {
    private var l: ChordListener? = null
    fun listener(context: android.content.Context): ChordListener =
        l ?: ChordListener(context.applicationContext).also { l = it }

    /** A finished recording waiting to be saved, exported or thrown away. */
    var pending by mutableStateOf<List<String>?>(null)
    var title by mutableStateOf("")

    fun finish(steps: List<String>) {
        val clean = MicSongs.clean(steps)
        if (clean.isEmpty()) return
        val d = java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale("el", "GR")).format(java.util.Date())
        title = "Καταγραφή $d"
        pending = clean
    }

    fun done() { pending = null }
}

@Composable
private fun RecordingBar(steps: Int, onStop: () -> Unit) {
    val red = Color(0xFFEF4444)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.l)).background(red.copy(alpha = 0.08f))
            .border(1.dp, red.copy(alpha = 0.45f), RoundedCornerShape(Corners.l)).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(12.dp).clip(CircleShape).background(red))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("ΚΑΤΑΓΡΑΦΗ · ${MicSongs.time(steps)}", color = Color(0xFFFECACA), fontSize = TextSizes.small, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
            Text("μόνο συγχορδίες, όχι ήχος", color = Neon.label, fontSize = TextSizes.caption, fontFamily = FontFamily.Monospace)
        }
        Text(
            "■ Τέλος", color = Color(0xFF450A0A), fontSize = TextSizes.small, fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.clip(RoundedCornerShape(Corners.m)).background(Color(0xFFFCA5A5)).clickable(onClick = onStop)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun MatchCard(matches: List<MicSongs.Match>, onOpen: (io.github.bmpapad81.akordio.data.SavedSong) -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.l)).background(Neon.space)
            .border(1.dp, Neon.cyan.copy(alpha = 0.3f), RoundedCornerShape(Corners.l)).padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text("// ΜΟΙΑΖΕΙ ΜΕ", color = Color(0xFF5EEAD4), fontSize = TextSizes.caption, fontFamily = FontFamily.Monospace, letterSpacing = 2.sp)
        matches.forEach { m ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.m)).clickable { onOpen(m.song) }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(m.song.title, color = Neon.ice, fontSize = TextSizes.body, fontWeight = FontWeight.Bold, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(m.song.artist.takeIf { it.isNotBlank() },
                            if (m.semitones != 0) "σε άλλο τόνο (${if (m.semitones > 0) "+" else ""}${m.semitones})" else null)
                            .joinToString(" · "),
                        color = Neon.label, fontSize = TextSizes.caption, fontFamily = FontFamily.Monospace, maxLines = 1,
                    )
                }
                val pct = (m.score * 100).roundToInt()
                Text("$pct%", color = if (pct >= 75) Color(0xFF86EFAC) else Neon.label, fontSize = TextSizes.small,
                    fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
            }
        }
    }
}

/** Opens the phone's own song recognition (Google's, or Shazam); false if there is none. */
private fun identifySong(context: android.content.Context, beforeOpen: () -> Unit) {
    val pm = context.packageManager
    val tries = listOf(
        android.content.Intent("com.google.android.googlequicksearchbox.MUSIC_SEARCH"),
        pm.getLaunchIntentForPackage("com.shazam.android"),
    )
    for (i in tries) {
        if (i == null || i.resolveActivity(pm) == null) continue
        beforeOpen()
        val ok = runCatching { context.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        if (ok) {
            android.widget.Toast.makeText(
                context, "Όταν βρεθεί, πάτα «Κοινοποίηση» → Akordio για να βγουν οι συγχορδίες", android.widget.Toast.LENGTH_LONG,
            ).show()
            return
        }
    }
    android.widget.Toast.makeText(
        context, "Δεν βρέθηκε αναγνώριση τραγουδιών στο κινητό. Ρώτα το Google Assistant «Τι τραγούδι παίζει;» ή εγκατάστησε το Shazam.",
        android.widget.Toast.LENGTH_LONG,
    ).show()
}

@Composable
private fun RecordingSheet(vm: MainViewModel, steps: List<String>) {
    val context = LocalContext.current
    val bars = remember(steps) { MicSongs.bars(steps) }
    val key = remember(steps) { MicSongs.keyOf(steps) }
    androidx.compose.ui.window.Dialog(onDismissRequest = {}) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Color(0xFF0B1219))
                .border(1.dp, Neon.cyan.copy(alpha = 0.4f), RoundedCornerShape(26.dp)).padding(18.dp),
        ) {
            Text("Αποθήκευση καταγραφής", color = Neon.ice, fontSize = TextSizes.title, fontWeight = FontWeight.Black)
            Text(
                "${MicSongs.time(steps.size)} · ${bars.size} μέτρα · ${Music.keyNameGreek(key)}",
                color = Neon.label, fontSize = TextSizes.caption, fontFamily = FontFamily.Monospace,
            )
            Spacer(Modifier.height(12.dp))
            androidx.compose.foundation.text.BasicTextField(
                MicSession.title, { MicSession.title = it }, singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = Neon.ice, fontSize = TextSizes.body),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(Neon.cyan),
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.m)).border(1.dp, Neon.cyan, RoundedCornerShape(Corners.m))
                    .padding(horizontal = 12.dp, vertical = 11.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text("// ΣΥΓΧΟΡΔΙΕΣ ΣΕ ΜΕΤΡΑ", color = Color(0xFF5EEAD4), fontSize = TextSizes.caption, fontFamily = FontFamily.Monospace, letterSpacing = 2.sp)
            Spacer(Modifier.height(8.dp))
            Column(
                Modifier.fillMaxWidth().heightIn(max = 220.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                bars.chunked(4).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (i in 0 until 4) {
                            val t = row.getOrNull(i)
                            Box(
                                Modifier.weight(1f).clip(RoundedCornerShape(Corners.s))
                                    .border(1.dp, if (t == null) Color.Transparent else Neon.cyan.copy(alpha = 0.35f), RoundedCornerShape(Corners.s))
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                            ) {
                                Text((t ?: "").pretty(), color = Neon.ice, fontSize = TextSizes.small, fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace, maxLines = 1)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("Διορθώσεις και αλλαγή τόνου γίνονται μετά, από τα Τραγούδια.", color = Neon.label, fontSize = TextSizes.caption)
            Spacer(Modifier.height(14.dp))
            Text(
                "💾 Αποθήκευση στα Τραγούδια", color = Color(0xFF042F2E), fontSize = TextSizes.body, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.m)).background(Neon.cyan)
                    .clickable {
                        val song = MicSongs.song(MicSession.title, steps)
                        vm.saveMicSong(song)
                        MicSession.done()
                        android.widget.Toast.makeText(context, "Αποθηκεύτηκε στα Τραγούδια", android.widget.Toast.LENGTH_SHORT).show()
                    }.padding(12.dp),
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SheetButton("📄 PDF", Modifier.weight(1f)) {
                    vm.requestPdf(MicSongs.song(MicSession.title, steps), 0, 0)
                }
                SheetButton("↗ Κοινοποίηση", Modifier.weight(1f)) {
                    val text = MicSongs.shareText(MicSession.title.ifBlank { "Καταγραφή" }, steps)
                    context.startActivity(
                        android.content.Intent.createChooser(
                            android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                                .putExtra(android.content.Intent.EXTRA_TEXT, text), null,
                        ),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Πέτα την", color = Color(0xFFFCA5A5), fontSize = TextSizes.small, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.m)).clickable { MicSession.done() }.padding(8.dp),
            )
        }
    }
}

@Composable
private fun SheetButton(text: String, modifier: Modifier, onClick: () -> Unit) {
    Text(
        text, color = Neon.ice, fontSize = TextSizes.small, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        modifier = modifier.clip(RoundedCornerShape(Corners.m)).border(1.dp, Neon.cyan.copy(alpha = 0.45f), RoundedCornerShape(Corners.m))
            .clickable(onClick = onClick).padding(11.dp),
    )
}

@Composable
private fun MetronomePane() {
    val haptic = LocalHapticFeedback.current
    val metro = remember { Metronome() }
    var bpm by rememberSaveable { mutableIntStateOf(96) }
    var meterIdx by rememberSaveable { mutableIntStateOf(2) }
    var running by remember { mutableStateOf(false) }
    val beat by metro.beat.collectAsState()
    val taps = remember { mutableStateListOf<Long>() }
    var drag by remember { mutableFloatStateOf(0f) }
    val pattern = METERS[meterIdx].second
    metro.pattern = pattern
    val look = ToolPrefs.look

    DisposableEffect(Unit) { onDispose { metro.stop() } }
    fun setBpm(v: Int) { bpm = v.coerceIn(30, 260); metro.bpm = bpm }
    val pulse = remember { Animatable(0f) }
    var beatAt by remember { mutableStateOf(0L) }
    LaunchedEffect(beat) {
        if (!running || beat < 0) return@LaunchedEffect
        beatAt = System.nanoTime()
        if (beat == 0) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        pulse.snapTo(1f)
        pulse.animateTo(0f, tween(260))
    }
    // where the hand of the clock is: the click now plus how far into it we are
    var now by remember { mutableStateOf(0L) }
    LaunchedEffect(running) {
        while (running) { androidx.compose.runtime.withFrameNanos { now = it }; now = System.nanoTime() }
    }
    val inBeat = if (beatAt == 0L) 0f else ((now - beatAt) / (60_000_000_000.0 / bpm)).toFloat().coerceIn(0f, 1f)
    val progress = if (beat < 0) 0f else (beat + inBeat) / pattern.size
    val frame = MetroFrame(pattern, beat, running, pulse.value, progress)
    val groups = buildList {
        var n = 0
        pattern.forEachIndexed { i, l -> if (i > 0 && l > 0) { add(n); n = 0 }; n++ }
        add(n)
    }

    Column(Modifier.fillMaxSize().padding(top = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NeonMenuChip("Μέτρο: " + METERS[meterIdx].first, METERS.map { it.first }, meterIdx) { meterIdx = it }
            LookChip()
        }
        Spacer(Modifier.height(10.dp))
        // the panel is the button: tap it in time to find the tempo, drag up or down to change it
        NeonPanel(
            Modifier.weight(1f)
                .pointerInput(Unit) {
                    detectTapGestures {
                        val t = System.currentTimeMillis()
                        if (taps.isNotEmpty() && t - taps.last() > 2000) taps.clear()
                        taps.add(t)
                        if (taps.size > 6) taps.removeAt(0)
                        if (taps.size >= 2) {
                            val avg = (taps.last() - taps.first()).toDouble() / (taps.size - 1)
                            setBpm((60000 / avg).roundToInt())
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectVerticalDragGestures(onDragEnd = { drag = 0f }) { change, dy ->
                        change.consume()
                        drag -= dy
                        val step = 12.dp.toPx()
                        while (drag > step) { drag -= step; setBpm(bpm + 1) }
                        while (drag < -step) { drag += step; setBpm(bpm - 1) }
                    }
                },
        ) {
            Column(Modifier.fillMaxSize().padding(vertical = 14.dp, horizontal = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (look == TunerLook.Laser) {
                    Text("$bpm", color = Neon.ice, fontSize = 72.sp, fontWeight = FontWeight.Black, lineHeight = 72.sp, style = glowStyle(Neon.cyan))
                    Text(
                        "BPM · ${METERS[meterIdx].first}" + if (groups.size > 1) " · " + groups.joinToString("+") else "",
                        color = Neon.label, fontSize = TextSizes.caption, fontFamily = FontFamily.Monospace,
                    )
                    Spacer(Modifier.height(14.dp))
                    MetroLaser(frame, Modifier.weight(1f))
                } else {
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        if (look == TunerLook.Planet) MetroPlanet(frame, bpm) else MetroHologram(frame, bpm)
                    }
                    Text(
                        METERS[meterIdx].first + (if (groups.size > 1) " · " + groups.joinToString("+") else "") +
                            if (running && beat >= 0) " · χτύπος ${beat + 1} από ${pattern.size}" else "",
                        color = Neon.label, fontSize = TextSizes.caption, fontFamily = FontFamily.Monospace,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("Χτύπα την οθόνη στον ρυθμό · σύρε πάνω-κάτω", color = Neon.label, fontSize = TextSizes.caption, fontFamily = FontFamily.Monospace, textAlign = TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            RoundNeon("−") { setBpm(bpm - 1) }
            Box(
                Modifier.size(66.dp).clip(CircleShape).background(Neon.cyan).clickable {
                    if (running) metro.stop() else { metro.bpm = bpm; metro.start() }
                    running = metro.isRunning
                },
                contentAlignment = Alignment.Center,
            ) { AppIcon(if (running) AppIconName.Pause else AppIconName.Play, Color(0xFF042F2E), 28.dp, filled = true) }
            RoundNeon("+") { setBpm(bpm + 1) }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun RoundNeon(text: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).border(1.dp, Neon.cyan.copy(alpha = 0.35f), CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = Neon.label, fontSize = TextSizes.headline, fontFamily = FontFamily.Monospace) }
}

/** A pill in a segmented row (kept for other screens). */
@Composable
fun TabPill(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        modifier.height(38.dp).clip(RoundedCornerShape(Corners.s)).background(if (selected) p.accent else Color.Transparent).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (selected) p.onAccent else p.muted, fontSize = TextSizes.body, fontWeight = FontWeight.Medium)
    }
}
