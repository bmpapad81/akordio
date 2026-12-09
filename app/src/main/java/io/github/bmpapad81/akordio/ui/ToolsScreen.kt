package io.github.bmpapad81.akordio.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import io.github.bmpapad81.akordio.audio.Metronome
import io.github.bmpapad81.akordio.audio.Tuner
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun ToolsScreen() {
    val p = LocalPalette.current
    var tunerTab by rememberSaveable { mutableStateOf(true) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Spacer(Modifier.height(8.dp))
        Text("Εργαλεία", color = p.text, fontSize = 24.sp, fontWeight = FontWeight.Black)
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.panel).border(1.dp, p.line, RoundedCornerShape(12.dp)).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            TabPill("Κουρδιστήρι", tunerTab, Modifier.weight(1f)) { tunerTab = true }
            TabPill("Μετρονόμος", !tunerTab, Modifier.weight(1f)) { tunerTab = false }
        }
        if (tunerTab) TunerPane() else MetronomePane()
    }
}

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

@Composable
private fun TunerPane() {
    val p = LocalPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tuner = remember { Tuner() }
    var allowed by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }

    DisposableEffect(allowed) {
        if (allowed) tuner.start(scope)
        onDispose { tuner.stop() }
    }

    if (!allowed) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(top = 40.dp)) {
            Text("Το κουρδιστήρι χρειάζεται το μικρόφωνο για να ακούει την κιθάρα. Δεν ηχογραφεί και δεν αποθηκεύει τίποτα.", color = p.muted, fontSize = 14.sp)
            Text(
                "Επίτρεψε το μικρόφωνο", color = p.onAccent, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(p.accent).clickable { ask.launch(Manifest.permission.RECORD_AUDIO) }
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            )
        }
        return
    }

    val r by tuner.reading.collectAsState()
    val inTune = r.hz != null && abs(r.cents) <= 5
    val color = when {
        r.hz == null -> p.muted
        inTune -> p.accent
        else -> Color(0xFFF2B84B)
    }
    val needle by animateFloatAsState(if (r.hz == null) 0f else r.cents, label = "needle")

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Spacer(Modifier.height(12.dp))
        Text(Tuner.STRING_NAMES[r.string], color = color, fontSize = 110.sp, fontWeight = FontWeight.Black, lineHeight = 110.sp)
        Text(
            if (r.hz == null) "Παίξε μια χορδή…" else "%.1f Hz · %dη χορδή".format(r.hz, 6 - r.string),
            color = p.muted, fontSize = 15.sp
        )
        // the needle scale
        BoxWithConstraints(Modifier.fillMaxWidth().height(64.dp)) {
            val w = maxWidth
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                for (j in 0..20) {
                    Box(
                        Modifier.width(2.dp).height(if (j == 10) 48.dp else if (j % 5 == 0) 34.dp else 20.dp)
                            .background(if (j == 10) p.accent else p.string)
                    )
                }
            }
            Box(
                Modifier.offset(x = w * ((needle + 50f) / 100f) - 2.dp).width(4.dp).height(64.dp)
                    .clip(RoundedCornerShape(2.dp)).background(color)
            )
        }
        Row(Modifier.fillMaxWidth()) {
            Text("−50", color = p.muted, fontSize = 12.sp); Spacer(Modifier.weight(1f))
            Text("0", color = p.muted, fontSize = 12.sp); Spacer(Modifier.weight(1f))
            Text("+50", color = p.muted, fontSize = 12.sp)
        }
        Text(
            when {
                r.hz == null -> " "
                inTune -> "Κουρδισμένη!"
                r.cents < 0 -> "Λίγο χαμηλά (${r.cents.roundToInt()}) · σφίξε"
                else -> "Λίγο ψηλά (+${r.cents.roundToInt()}) · χαλάρωσε"
            },
            color = color, fontSize = 17.sp, fontWeight = FontWeight.Bold
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tuner.STRING_NAMES.forEachIndexed { i, n ->
                val on = r.hz != null && i == r.string
                Box(
                    Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (on) p.accentSoft else p.panel)
                        .border(1.dp, if (on) p.accent else p.line, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) { Text(n, color = if (on) p.accent else p.text, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
            }
        }
        Text("Κανονικό κούρδισμα · βρίσκει μόνο του τη χορδή", color = p.muted, fontSize = 13.sp)
    }
}

@Composable
private fun MetronomePane() {
    val p = LocalPalette.current
    val metro = remember { Metronome() }
    var bpm by rememberSaveable { mutableIntStateOf(96) }
    var running by remember { mutableStateOf(false) }
    val beat by metro.beat.collectAsState()
    val taps = remember { mutableStateListOf<Long>() }

    DisposableEffect(Unit) { onDispose { metro.stop() } }
    fun setBpm(v: Int) { bpm = v.coerceIn(30, 260); metro.bpm = bpm }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(26.dp)) {
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            for (j in 0 until 4) {
                val on = running && beat == j
                Box(Modifier.size(34.dp).clip(CircleShape).background(if (on) (if (j == 0) p.text else p.accent) else p.line))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            RoundTextButton("−") { setBpm(bpm - 1) }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$bpm", color = p.text, fontSize = 88.sp, fontWeight = FontWeight.Black, lineHeight = 88.sp)
                Text("BPM · 4/4", color = p.muted, fontSize = 14.sp)
            }
            RoundTextButton("+") { setBpm(bpm + 1) }
        }
        Text(
            "Πάτα στον ρυθμό (tap)", color = p.accent, fontWeight = FontWeight.Bold, fontSize = 15.sp,
            modifier = Modifier.clip(RoundedCornerShape(24.dp)).border(1.dp, p.accent, RoundedCornerShape(24.dp))
                .clickable {
                    val t = System.currentTimeMillis()
                    if (taps.isNotEmpty() && t - taps.last() > 2000) taps.clear()
                    taps.add(t)
                    if (taps.size > 6) taps.removeAt(0)
                    if (taps.size >= 2) {
                        val avg = (taps.last() - taps.first()).toDouble() / (taps.size - 1)
                        setBpm((60000 / avg).roundToInt())
                    }
                }
                .padding(horizontal = 22.dp, vertical = 12.dp)
        )
        Text(
            if (running) "Σταμάτα" else "Ξεκίνα", color = p.onAccent, fontWeight = FontWeight.Bold, fontSize = 17.sp,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.accent)
                .clickable {
                    if (running) metro.stop() else { metro.bpm = bpm; metro.start() }
                    running = metro.isRunning
                }
                .padding(vertical = 16.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

@Composable
private fun RoundTextButton(text: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        Modifier.size(56.dp).clip(CircleShape).background(p.panel).border(1.dp, p.line, CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(text, color = p.text, fontSize = 26.sp) }
}
