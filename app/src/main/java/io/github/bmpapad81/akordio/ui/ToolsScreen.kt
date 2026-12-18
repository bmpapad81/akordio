package io.github.bmpapad81.akordio.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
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
fun ToolsScreen(instrument: Instrument = Instrument.Guitar) {
    val p = LocalPalette.current
    val pager = rememberPagerState { PAGES.size }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(top = 14.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            PAGES.forEachIndexed { i, title ->
                val on = pager.currentPage == i
                Column(
                    Modifier.clip(RoundedCornerShape(10.dp)).clickable { scope.launch { pager.animateScrollToPage(i) } }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        title, color = if (on) p.text else p.dim, fontSize = 15.sp,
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
                    1 -> MicGate("Η αναγνώριση συγχορδιών") { ChordsPane(active) }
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
            color = p.muted, fontSize = 14.sp, textAlign = TextAlign.Center,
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
            Modifier.clip(RoundedCornerShape(20.dp)).background(p.panel).clickable { open = true }
                .padding(horizontal = 16.dp, vertical = 9.dp),
        ) {
            Text("$label: ", color = p.muted, fontSize = 14.sp)
            Text(value, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text("  ▾", color = p.muted, fontSize = 13.sp)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEachIndexed { i, o -> DropdownMenuItem(text = { Text(o) }, onClick = { open = false; onPick(i) }) }
        }
    }
}

@Composable
private fun TunerPane(instrument: Instrument, active: Boolean) {
    val p = LocalPalette.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val tuner = remember { Tuner() }
    val initial = when (instrument) {
        Instrument.Bouzouki4 -> 5
        Instrument.Bouzouki3 -> 6
        Instrument.Ukulele -> 7
        else -> 0
    }
    var tuningIdx by rememberSaveable { mutableIntStateOf(initial) }
    var locked by rememberSaveable { mutableStateOf<Int?>(null) }
    val tuning = TUNINGS[tuningIdx]
    tuner.targets = tuning.notes
    tuner.locked = locked

    DisposableEffect(active) {
        if (active) tuner.start(scope)
        onDispose { tuner.stop() }
    }

    val r by tuner.reading.collectAsState()
    val heard = r.hz != null
    val string = r.string.coerceIn(0, tuning.notes.size - 1)
    val shown = locked ?: string
    val inTune = heard && abs(r.cents) <= 5
    val color = when {
        !heard -> p.muted
        inTune -> p.accent
        else -> Color(0xFFF2B84B)
    }
    val needle by animateFloatAsState(if (heard) r.cents else 0f, label = "needle")
    var wasInTune by remember { mutableStateOf(false) }
    LaunchedEffect(inTune) {
        if (inTune && !wasInTune) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        wasInTune = inTune
    }

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(18.dp))
        Picker("Κούρδισμα", tuning.name, TUNINGS.map { it.name }) { tuningIdx = it; locked = null }
        Spacer(Modifier.weight(0.6f))
        Text(
            Tuner.noteName(tuning.notes[shown]), color = color, fontSize = 130.sp,
            fontWeight = FontWeight.Black, lineHeight = 130.sp,
        )
        // the gauge: a half circle, green in the middle, the needle shows how far off the note is
        Canvas(Modifier.width(280.dp).height(150.dp)) {
            val stroke = 10.dp.toPx()
            val rad = size.width / 2 - stroke
            val c = Offset(size.width / 2, size.height - stroke)
            val box = Size(rad * 2, rad * 2)
            val tl = Offset(c.x - rad, c.y - rad)
            drawArc(p.line, 180f, 180f, false, tl, box, style = Stroke(stroke, cap = StrokeCap.Round))
            drawArc(p.accent, 262f, 16f, false, tl, box, style = Stroke(stroke, cap = StrokeCap.Round))
            val a = (270f + needle / 50f * 80f) * PI.toFloat() / 180f
            val tip = Offset(c.x + cos(a) * (rad - 14.dp.toPx()), c.y + sin(a) * (rad - 14.dp.toPx()))
            drawLine(if (heard) p.text else p.dim, c, tip, 4.dp.toPx(), StrokeCap.Round)
            drawCircle(if (heard) p.text else p.dim, 7.dp.toPx(), c)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            when {
                !heard -> "Παίξε μια χορδή"
                inTune -> "Κουρδισμένη ✓"
                r.cents < 0 -> "${r.cents.roundToInt()} · σφίξε λίγο"
                else -> "+${r.cents.roundToInt()} · χαλάρωσε λίγο"
            },
            color = color, fontSize = 17.sp, fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.weight(0.5f))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            tuning.notes.forEachIndexed { i, midi ->
                val on = if (locked != null) locked == i else heard && i == string
                Box(
                    Modifier.size(44.dp).clip(CircleShape)
                        .background(if (on) p.accent else p.panel)
                        .then(if (locked == i) Modifier.border(2.dp, p.text, CircleShape) else Modifier)
                        .clickable { locked = if (locked == i) null else i },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(Tuner.noteName(midi), color = if (on) p.onAccent else p.muted, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            when {
                locked != null -> "${tuning.notes.size - locked!!}η χορδή · κλειδωμένη · πάτα ξανά για αυτόματο"
                heard -> "${tuning.notes.size - string}η χορδή · %.1f Hz".format(r.hz)
                else -> "Βρίσκει μόνο του τη χορδή · πάτα μία για να την κλειδώσεις"
            },
            color = p.dim, fontSize = 12.sp, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.weight(0.6f))
    }
}

@Composable
private fun ChordsPane(active: Boolean) {
    val p = LocalPalette.current
    val prefs = LocalDiagramPrefs.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listener = remember { ChordListener(context.applicationContext) }
    DisposableEffect(active) {
        if (active) listener.start(scope)
        onDispose { listener.stop() }
    }
    val h by listener.heard.collectAsState()
    val chord = h.chord ?: h.trail.lastOrNull()
    val live = h.chord != null

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(if (live) Color(0xFFEF4444) else p.dim))
            Spacer(Modifier.width(8.dp))
            Text(
                when {
                    h.error != null -> h.error!!
                    h.loading -> "Φορτώνει το μοντέλο…"
                    live -> "Ακούω · " + if (h.confidence > 0.75f) "σίγουρο" else "πιθανό"
                    else -> "Ακούω… παίξε μια συγχορδία"
                },
                color = if (live) p.accent else p.muted, fontSize = 13.sp,
            )
        }
        Spacer(Modifier.weight(0.4f))
        if (chord != null) {
            BigChordDiagram(
                chord = chord,
                shape = Music.shape(chord, prefs.instrument, prefs.leftHanded),
                playing = live,
                width = 210.dp,
                canBrowse = false,
                onPrev = {}, onNext = {},
            )
            Text(Music.keyNameGreek(chord), color = p.muted, fontSize = 14.sp)
        } else {
            Text("–", color = p.dim, fontSize = 110.sp, fontWeight = FontWeight.Black)
            Text("Παίξε στο όργανο ή βάλε ένα τραγούδι να παίζει δίπλα", color = p.dim, fontSize = 13.sp, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.weight(0.4f))
        if (h.trail.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                h.trail.takeLast(6).forEachIndexed { i, c ->
                    val now = i == h.trail.takeLast(6).lastIndex
                    Text(
                        c.replace("#", "♯"), color = if (now) p.accent else p.muted, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(if (now) p.accentSoft else p.panel)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            h.key?.let {
                Text("Τονικότητα που ακούγεται: ${Music.keyNameGreek(it)}", color = p.muted, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
            }
            Text(
                "Καθαρισμός", color = p.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { listener.clear() }.padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
        Spacer(Modifier.weight(0.5f))
    }
}

@Composable
private fun MetronomePane() {
    val p = LocalPalette.current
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

    DisposableEffect(Unit) { onDispose { metro.stop() } }
    fun setBpm(v: Int) { bpm = v.coerceIn(30, 260); metro.bpm = bpm }
    LaunchedEffect(beat) { if (running && beat == 0) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(18.dp))
        Picker("Μέτρο", METERS[meterIdx].first, METERS.map { it.first }) { meterIdx = it }
        Spacer(Modifier.weight(0.5f))
        // the circle is the button: tap it in time to find the tempo, drag up or down to change it
        Box(
            Modifier.size(250.dp).clip(CircleShape)
                .border(2.dp, if (running && beat == 0) p.accent else p.line, CircleShape)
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
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$bpm", color = p.text, fontSize = 92.sp, fontWeight = FontWeight.Black, lineHeight = 92.sp)
                Text("BPM", color = p.muted, fontSize = 13.sp)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                    pattern.forEachIndexed { j, level ->
                        val on = running && beat == j
                        Box(
                            Modifier.height(9.dp).width(if (on) 20.dp else 9.dp).clip(RoundedCornerShape(5.dp))
                                .background(if (on) p.accent else if (level > 0) p.muted else p.line)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("Χτύπα τον κύκλο στον ρυθμό · σύρε πάνω-κάτω για αλλαγή", color = p.dim, fontSize = 12.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(28.dp))
        Box(
            Modifier.size(68.dp).clip(CircleShape).background(p.accent).clickable {
                if (running) metro.stop() else { metro.bpm = bpm; metro.start() }
                running = metro.isRunning
            },
            contentAlignment = Alignment.Center,
        ) { AppIcon(if (running) AppIconName.Pause else AppIconName.Play, p.onAccent, 28.dp, filled = true) }
        Spacer(Modifier.weight(0.6f))
    }
}

/** A pill in a segmented row (kept for other screens). */
@Composable
fun TabPill(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        modifier.height(38.dp).clip(RoundedCornerShape(9.dp)).background(if (selected) p.accent else Color.Transparent).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (selected) p.onAccent else p.muted, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}
