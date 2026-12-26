package io.github.bmpapad81.akordio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.bmpapad81.akordio.data.DiagramSize
import io.github.bmpapad81.akordio.data.SavedSong
import io.github.bmpapad81.akordio.data.Settings
import io.github.bmpapad81.akordio.data.ThemeMode
import io.github.bmpapad81.akordio.music.Instrument
import io.github.bmpapad81.akordio.music.Music

private val ROOT_LABELS = listOf("C", "C♯", "D", "E♭", "E", "F", "F♯", "G", "A♭", "A", "B♭", "B")

@Composable
fun Chip(text: String, on: Boolean, small: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    val h = if (small) 32.dp else 36.dp
    Box(
        modifier
            .height(h)
            .clip(RoundedCornerShape(h / 2))
            .background(if (on) p.accent else p.bg)
            .border(1.dp, if (on) p.accent else p.line, RoundedCornerShape(h / 2))
            .clickable(onClick = onClick)
            .padding(horizontal = if (small) 10.dp else 13.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (on) p.onAccent else p.text, fontSize = if (small) 13.sp else 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SectionLabel(text: String) {
    val p = LocalPalette.current
    Text(text, color = p.accent, fontSize = TextSizes.caption, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
}

/**
 * "Διόρθωση συγχορδίας": pick the right chord for the box that was held down. Works on what the user
 * sees (transposed, with capo) and saves back in the song's own key.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditChordSheet(song: SavedSong, beat: Int, shift: Int, onDismiss: () -> Unit, onSave: (List<String>) -> Unit) {
    val p = LocalPalette.current
    val chords = song.chords
    val here = chords[beat]
    var start = beat
    while (start > 0 && chords[start - 1] == here) start--
    var end = beat + 1
    while (end < chords.size && chords[end] == here) end++
    val shown = Music.transpose(here, shift)
    val parsed = Music.parse(shown)

    var root by remember { mutableIntStateOf(parsed?.first ?: 0) }
    var minor by remember { mutableStateOf(parsed?.second == "m") }
    var none by remember { mutableStateOf(parsed == null) }
    var everywhere by remember { mutableStateOf(false) }
    var move by remember { mutableIntStateOf(0) }
    val segments = run {
        var c = 0
        for (i in chords.indices) if (chords[i] == here && (i == 0 || chords[i - 1] != here)) c++
        c
    }

    // suggestions: the analysis' three likeliest chords, or close relatives in the key for older songs
    val suggestions: List<Pair<String, String>> = run {
        val alt = song.alts.getOrNull(beat)
        if (!alt.isNullOrBlank()) {
            alt.split(',').mapNotNull { part ->
                val (name, pct) = part.split(':').let { it.getOrNull(0) to it.getOrNull(1) }
                name?.let { Music.transpose(it, shift) to "${pct ?: ""}%" }
            }
        } else if (parsed != null) {
            val (r, q) = parsed
            val other = if (q == "m") Music.NAMES[r] else Music.NAMES[r] + "m"
            val relative = if (q == "m") Music.NAMES[(r + 3) % 12] else Music.NAMES[(r + 9) % 12] + "m"
            listOf(shown to "", other to "", relative to "")
        } else emptyList()
    }

    val picked = if (none) "N" else Music.NAMES[root] + if (minor) "m" else ""

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = p.panel,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val bar = (beat + (4 - song.downbeat % 4) % 4) / 4 + 1
            val beatInBar = (beat + (4 - song.downbeat % 4) % 4) % 4 + 1
            Row(verticalAlignment = Alignment.Bottom) {
                Text("Διόρθωση συγχορδίας", color = p.text, fontSize = TextSizes.title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("μπάρα $bar · χτύπος $beatInBar", color = p.muted, fontSize = TextSizes.caption)
            }
            val original = song.original?.getOrNull(beat)?.let { Music.transpose(it, shift) }
            Text(
                "Η ανάλυση βρήκε ${(original ?: shown).let { if (it == "N") "–" else it }}" + if (suggestions.isNotEmpty()) ". Πιθανές:" else "",
                color = p.muted, fontSize = TextSizes.small
            )
            if (suggestions.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    suggestions.forEach { (name, pct) ->
                        val pr = Music.parse(name)
                        Chip(if (pct.isNotEmpty() && pct != "%") "$name · $pct" else name, !none && pr != null && pr.first == root && (pr.second == "m") == minor) {
                            if (pr != null) { root = pr.first; minor = pr.second == "m"; none = false }
                        }
                    }
                }
            }
            SectionLabel("ΝΟΤΑ")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                ROOT_LABELS.forEachIndexed { i, l -> Chip(l, !none && i == root, small = true) { root = i; none = false } }
            }
            SectionLabel("ΕΙΔΟΣ")
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Chip("μείζονα", !none && !minor, small = true) { minor = false; none = false }
                Chip("ελάσσονα", !none && minor, small = true) { minor = true; none = false }
                Chip("καμία (παύση)", none, small = true) { none = true }
            }
            SectionLabel("ΠΟΥ ΝΑ ΑΛΛΑΞΕΙ")
            Radio("Μόνο εδώ", !everywhere) { everywhere = false }
            Radio("Όλα τα ${if (shown == "N") "–" else shown} του τραγουδιού → ${if (none) "–" else picked} ($segments φορές)", everywhere) { everywhere = true; move = 0 }
            if (!everywhere) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Η αλλαγή γίνεται", color = p.muted, fontSize = TextSizes.small, modifier = Modifier.weight(1f))
                    Chip("◀ 1 χτύπο", false, small = true) { move = (move - 1).coerceAtLeast(-4) }
                    Text(
                        when {
                            move == 0 -> "εδώ"
                            move < 0 -> "${-move} νωρίτερα"
                            else -> "$move αργότερα"
                        },
                        color = p.text, fontSize = TextSizes.small, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp)
                    )
                    Chip("1 χτύπο ▶", false, small = true) { move = (move + 1).coerceAtMost(end - start - 1) }
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Ακύρωση", color = p.muted) }
                Spacer(Modifier.width(8.dp))
                Chip("Αποθήκευση", true) {
                    val name = if (none) "N" else Music.transpose(picked, -shift)
                    val next = chords.toMutableList()
                    if (everywhere) {
                        for (i in next.indices) if (chords[i] == here) next[i] = name
                    } else {
                        for (i in start until end) next[i] = name
                        if (move < 0) for (i in maxOf(0, start + move) until start) next[i] = name
                        if (move > 0) {
                            val prev = if (start > 0) chords[start - 1] else "N"
                            for (i in start until minOf(end, start + move)) next[i] = prev
                        }
                    }
                    onSave(next)
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun Radio(text: String, on: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.s)).clickable(onClick = onClick).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(18.dp).clip(RoundedCornerShape(9.dp)).border(if (on) 5.dp else 2.dp, if (on) p.accent else p.muted, RoundedCornerShape(9.dp))
        )
        Spacer(Modifier.width(10.dp))
        Text(text, color = p.text, fontSize = TextSizes.body)
    }
}

/** A way to play the song in a key: capo fret and the shapes to use. */
private class KeyWay(val capo: Int, val shapes: List<String>, val barres: Int)

private fun waysFor(song: SavedSong, transpose: Int, instrument: Instrument): List<KeyWay> {
    val counts = song.chords.filter { it != "N" }.groupingBy { it }.eachCount()
    val top = counts.entries.sortedByDescending { it.value }.map { it.key }
    val capos = if (instrument == Instrument.Piano) listOf(0) else (0..7).toList()
    return capos.map { c ->
        val shapes = top.map { Music.transpose(it, transpose - c) }
        val barres = shapes.distinct().count { ch ->
            val s = Music.shape(ch, instrument) ?: return@count false
            s.barreFret() != null || s.baseFret > 1
        }
        KeyWay(c, shapes.distinct(), barres)
    }.sortedWith(compareBy({ it.barres }, { it.capo })).take(3)
}

/** "Αλλαγή τόνου": choose how the song sounds, then one of three easy ways to play it. */
@Composable
fun KeyDialog(
    song: SavedSong, transpose: Int, capo: Int, instrument: Instrument,
    onDismiss: () -> Unit, onApply: (transpose: Int, capo: Int) -> Unit,
) {
    val p = LocalPalette.current
    var t by remember { mutableIntStateOf(transpose) }
    var c by remember { mutableIntStateOf(capo) }
    val ways = remember(t, instrument) { waysFor(song, t, instrument) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.panel,
        title = { Text("Αλλαγή τόνου", color = p.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KeyBox("Αρχικός", Music.keyNameGreek(song.key), false, Modifier.weight(1f))
                    KeyBox("Νέος", Music.keyNameGreek(Music.transpose(song.key, t)), true, Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Chip("−", false) { t = (t - 1).coerceAtLeast(-11) }
                    Column(Modifier.width(150.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (t > 0) "+$t" else "$t", color = p.text, fontSize = TextSizes.headline, fontWeight = FontWeight.Black)
                        Text(
                            when {
                                t < 0 -> "ημιτόνια · πιο χαμηλά"
                                t > 0 -> "ημιτόνια · πιο ψηλά"
                                else -> "ο αρχικός τόνος"
                            },
                            color = p.muted, fontSize = TextSizes.caption
                        )
                    }
                    Chip("+", false) { t = (t + 1).coerceAtMost(11) }
                }
                if (instrument != Instrument.Piano) {
                    SectionLabel("ΕΥΚΟΛΟΣ ΤΡΟΠΟΣ ΝΑ ΤΟ ΠΑΙΞΕΙΣ")
                    ways.forEach { w ->
                        val on = w.capo == c
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.m))
                                .background(if (on) p.accentSoft else p.bg)
                                .border(1.dp, if (on) p.accent else p.line, RoundedCornerShape(Corners.m))
                                .clickable { c = w.capo }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(w.shapes.take(4).joinToString("  "), color = p.text, fontSize = TextSizes.body, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(if (w.capo == 0) "χωρίς capo" else "capo ${w.capo}ο", color = p.accent, fontSize = TextSizes.small, fontWeight = FontWeight.Bold)
                                Text(
                                    when (w.barres) {
                                        0 -> "★★★ χωρίς μπαρέ"
                                        1 -> "★★ 1 μπαρέ"
                                        else -> "★ ${w.barres} μπαρέ"
                                    },
                                    color = EDITED, fontSize = TextSizes.caption
                                )
                            }
                        }
                    }
                }
                Text("Αλλάζουν μόνο οι συγχορδίες. Ο ήχος του βίντεο μένει όπως είναι.", color = p.muted, fontSize = TextSizes.caption)
            }
        },
        confirmButton = { TextButton(onClick = { onApply(t, if (instrument == Instrument.Piano) 0 else c) }) { Text("Εφαρμογή", color = p.accent) } },
        dismissButton = { TextButton(onClick = { onApply(0, 0) }) { Text("Επαναφορά", color = p.muted) } },
    )
}

@Composable
private fun KeyBox(label: String, value: String, on: Boolean, modifier: Modifier) {
    val p = LocalPalette.current
    Column(
        modifier.clip(RoundedCornerShape(Corners.m)).background(p.bg).border(1.dp, if (on) p.accent else p.line, RoundedCornerShape(Corners.m))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(label, color = p.muted, fontSize = TextSizes.caption)
        Text(value, color = if (on) p.accent else p.text, fontSize = TextSizes.body, fontWeight = FontWeight.Bold)
    }
}

/** The gear on the song screen: a few settings without leaving the song. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickSettingsSheet(settings: Settings, onChange: ((Settings) -> Settings) -> Unit, onAll: () -> Unit, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = p.panel,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Γρήγορες ρυθμίσεις", color = p.text, fontSize = TextSizes.title, fontWeight = FontWeight.Bold)
            SectionLabel("ΘΕΜΑ")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ThemeMode.entries.filter { it != ThemeMode.MaterialYou || materialYouAvailable }.forEach { m ->
                    Chip(m.short, settings.theme == m, small = true) {
                        onChange { it.copy(theme = m) }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Οθόνη ανοιχτή στο τραγούδι", color = p.text, fontSize = TextSizes.body)
                    Text("Αλλιώς σβήνει όπως ορίζει το κινητό", color = p.muted, fontSize = TextSizes.caption)
                }
                AppSwitch(settings.keepScreenOn) { v -> onChange { it.copy(keepScreenOn = v) } }
            }
            SectionLabel("ΜΕΓΕΘΟΣ ΔΙΑΓΡΑΜΜΑΤΩΝ")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DiagramSize.entries.forEach { d -> Chip(d.label, settings.diagramSize == d, small = true) { onChange { it.copy(diagramSize = d) } } }
            }
            SectionLabel("ΣΥΓΧΟΡΔΙΕΣ")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip("Απλές", !settings.detailedChords, small = true) { onChange { it.copy(detailedChords = false) } }
                Chip("Αναλυτικές (7, maj7, sus…)", settings.detailedChords, small = true) { onChange { it.copy(detailedChords = true) } }
            }
            SectionLabel("ΟΡΓΑΝΟ")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Instrument.entries.forEach { ins ->
                    Chip(ins.short, settings.instrument == ins, small = true) { onChange { it.copy(instrument = ins) } }
                }
            }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(Corners.m)).clickable(onClick = onAll).padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Όλες οι ρυθμίσεις", color = p.accent, fontSize = TextSizes.body, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                Text("›", color = p.accent, fontSize = TextSizes.headline)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
