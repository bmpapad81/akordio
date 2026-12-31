package io.github.bmpapad81.akordio.ui

import androidx.compose.material3.minimumInteractiveComponentSize
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.bmpapad81.akordio.MainViewModel
import io.github.bmpapad81.akordio.data.AnalysisMethod
import io.github.bmpapad81.akordio.data.DiagramSize
import io.github.bmpapad81.akordio.data.IconStyle
import io.github.bmpapad81.akordio.data.Paper
import io.github.bmpapad81.akordio.data.TextSize
import io.github.bmpapad81.akordio.data.ThemeMode
import io.github.bmpapad81.akordio.music.Instrument
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val AUTHOR = "Babis-Marios Papadopoulos (bmousis)"

/** The groups of the settings: each one is a row of the list and a page of its own. */
private enum class Group(val title: String, val glyph: String, val tint: Long, val words: String) {
    Look("Εμφάνιση", "◐", 0xFF3B82F6, "θέμα χρώμα εικονίδια στυλ εργαλείων σκούρο ανοιχτό oled aurora νέον material"),
    Song("Τραγούδι", "♫", 0xFF14B8A6, "οθόνη ανοιχτή μέγεθος διαγραμμάτων συγχορδίες απλές αναλυτικές επόμενο αυτόματα σχετικά wi-fi mix"),
    Analysis("Ανάλυση", "✦", 0xFF8B5CF6, "τρόπος ai κλασική μοντέλο"),
    Instrument("Όργανο", "♪", 0xFFF59E0B, "κιθάρα μπουζούκι ουκουλέλε πιάνο μπαγλαμάς αριστερόχειρας"),
    Tuning("Κούρδισμα", "Ψ", 0xFFEC4899, "φωνή θόρυβος δόνηση κουρδιστήρι"),
    Pdf("Φύλλο PDF", "▤", 0xFF0EA5E9, "χαρτί γράμματα διαγράμματα στίχοι pdf"),
    Data("Ενημερώσεις & αντίγραφο", "⟳", 0xFF22C55E, "ενημέρωση έλεγχος αντίγραφο ασφαλείας επαναφορά υπενθύμιση"),
    About("Σχετικά", "i", 0xFF64748B, "δημιουργός έκδοση github επικοινωνία"),
}

@Composable
fun SettingsScreen(vm: MainViewModel, onBack: (() -> Unit)? = null) {
    val context = LocalContext.current
    remember { ToolPrefs.init(context) }
    val p = LocalPalette.current
    var open by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val group = open?.let { n -> Group.entries.firstOrNull { it.name == n } }
    androidx.activity.compose.BackHandler(enabled = group != null) { open = null }
    Box(Modifier.fillMaxSize().background(p.bg)) {
        if (group == null) SettingsHome(vm, onBack) { open = it.name }
        else SettingsBody(vm, group) { open = null }
    }
}

/** The first page: a search field and one row for each group, with what is chosen now under its name. */
@Composable
private fun SettingsHome(vm: MainViewModel, onBack: (() -> Unit)?, onOpen: (Group) -> Unit) {
    val p = LocalPalette.current
    val s = vm.settings
    var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    fun summary(g: Group): String = when (g) {
        Group.Look -> s.theme.label + if (s.theme in listOf(ThemeMode.System, ThemeMode.Dark, ThemeMode.Light, ThemeMode.Oled)) " · " + (ACCENTS.getOrNull(s.accent)?.name ?: "") else ""
        Group.Song -> (if (s.keepScreenOn) "Οθόνη ανοιχτή" else "Οθόνη όπως το κινητό") + " · " + s.diagramSize.label + " · " + (if (s.detailedChords) "Αναλυτικές" else "Απλές") + if (s.autoNext) " · Αυτόματα το επόμενο" else ""
        Group.Analysis -> s.analysisMethod.label
        Group.Instrument -> s.instrument.short + if (s.leftHanded) " · αριστερόχειρας" else " · δεξιόχειρας"
        Group.Tuning -> listOfNotNull("φωνή".takeIf { ToolPrefs.voice }, "θόρυβος".takeIf { ToolPrefs.noise }, "δόνηση".takeIf { ToolPrefs.haptic }).joinToString(" · ").ifEmpty { "Χωρίς ειδοποιήσεις" }
        Group.Pdf -> s.paper.label + " · γράμματα " + s.textSize.label.lowercase()
        Group.Data -> (vm.update?.let { "Νέα έκδοση ${it.version}" } ?: "Ενημερωμένη") + " · αντίγραφο " +
            (if (vm.lastBackup > 0) SimpleDateFormat("d MMM", Locale("el")).format(Date(vm.lastBackup)) else "ποτέ")
        Group.About -> "Έκδοση ${vm.versionName}"
    }
    val q = query.trim().lowercase()
    val shown = if (q.isEmpty()) Group.entries else Group.entries.filter { g ->
        g.title.lowercase().contains(q) || g.words.contains(q) || summary(g).lowercase().contains(q)
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                Box(Modifier.minimumInteractiveComponentSize().clip(RoundedCornerShape(Corners.xl)).clickable(onClick = onBack).padding(6.dp), contentAlignment = Alignment.Center) { AppIcon(AppIconName.Back, p.text) }
                Spacer(Modifier.width(6.dp))
            }
            Text("Ρυθμίσεις", color = p.text, fontSize = TextSizes.display, fontWeight = FontWeight.Black)
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.l)).background(p.panel)
                .border(1.dp, p.line, RoundedCornerShape(Corners.l)).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(AppIconName.Search, p.muted, 18.dp)
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Text("Αναζήτηση ρύθμισης", color = p.muted, fontSize = TextSizes.body)
                androidx.compose.foundation.text.BasicTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(color = p.text, fontSize = TextSizes.body),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(p.accent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (query.isNotEmpty()) Box(Modifier.minimumInteractiveComponentSize().clip(RoundedCornerShape(Corners.m)).clickable { query = "" }.padding(2.dp), contentAlignment = Alignment.Center) { AppIcon(AppIconName.Close, p.muted, 18.dp) }
        }
        if (shown.isEmpty()) {
            Text("Δεν βρέθηκε ρύθμιση για «$query».", color = p.muted, fontSize = TextSizes.body, modifier = Modifier.padding(4.dp))
        } else Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.xl)).background(p.panel).border(1.dp, p.line, RoundedCornerShape(Corners.xl)),
        ) {
            shown.forEachIndexed { i, g ->
                val tint = Color(g.tint)
                Row(
                    Modifier.fillMaxWidth().clickable { onOpen(g) }.padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(40.dp).clip(RoundedCornerShape(Corners.m)).background(tint.copy(alpha = if (p.dark) 0.22f else 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) { Text(g.glyph, color = tint, fontSize = TextSizes.title, fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(g.title, color = p.text, fontSize = TextSizes.body, fontWeight = FontWeight.SemiBold)
                        Text(summary(g), color = p.muted, fontSize = TextSizes.small, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                    if (g == Group.Data && vm.update != null) {
                        Box(Modifier.padding(end = 8.dp).size(9.dp).clip(RoundedCornerShape(5.dp)).background(p.warn))
                    }
                    Text("›", color = p.dim, fontSize = TextSizes.headline)
                }
                if (i < shown.size - 1) Box(Modifier.fillMaxWidth().padding(start = 68.dp).height(1.dp).background(p.line))
            }
        }
        Text(
            "Το Akordio δεν συνδέεται με το YouTube ή την Google. Στο κινητό κρατιούνται μόνο οι συγχορδίες, ποτέ ήχος.",
            color = p.dim, fontSize = TextSizes.caption, modifier = Modifier.padding(horizontal = 4.dp),
        )
        Spacer(Modifier.height(90.dp))
    }
}

/** The page of one group. */
@Composable
private fun SettingsBody(vm: MainViewModel, group: Group, onBack: () -> Unit) {
    val p = LocalPalette.current
    val s = vm.settings
    val context = LocalContext.current
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportBackup(uri)
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.readBackup(uri)
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.minimumInteractiveComponentSize().clip(RoundedCornerShape(Corners.xl)).clickable(onClick = onBack).padding(6.dp), contentAlignment = Alignment.Center) { AppIcon(AppIconName.Back, p.text) }
            Spacer(Modifier.width(6.dp))
            Text(group.title, color = p.text, fontSize = TextSizes.headline, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
        }
        if (group == Group.Data || group == Group.About) StatusCard(vm)

        if (group == Group.Look) Section("ΕΜΦΑΝΙΣΗ") {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Θέμα", color = p.text, fontSize = TextSizes.body)
                ThemeMode.entries.filter { it != ThemeMode.MaterialYou || materialYouAvailable }.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { m ->
                            ThemeTile(m, s.theme == m, Modifier.weight(1f)) { vm.updateSettings { it.copy(theme = m) } }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                if (s.theme in listOf(ThemeMode.System, ThemeMode.Dark, ThemeMode.Light, ThemeMode.Oled)) {
                    Text("Χρώμα της συγχορδίας που παίζει", color = p.text, fontSize = TextSizes.body, modifier = Modifier.padding(top = 6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ACCENTS.forEachIndexed { i, a ->
                            val c = if (p.dark) a.dark else a.light
                            Box(
                                Modifier.size(34.dp).clip(RoundedCornerShape(17.dp)).background(c)
                                    .border(if (s.accent == i) 3.dp else 0.dp, p.text, RoundedCornerShape(17.dp))
                                    .clickable { vm.updateSettings { it.copy(accent = i) } }
                            )
                        }
                    }
                }
                Text("Εικονίδια", color = p.text, fontSize = TextSizes.body, modifier = Modifier.padding(top = 6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconStyle.entries.forEach { st ->
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(Corners.m))
                                .background(if (s.iconStyle == st) p.accentSoft else p.bg)
                                .border(1.dp, if (s.iconStyle == st) p.accent else p.line, RoundedCornerShape(Corners.m))
                                .clickable { vm.updateSettings { it.copy(iconStyle = st) } }
                                .padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            androidx.compose.runtime.CompositionLocalProvider(LocalIconStyle provides st) {
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    AppIcon(AppIconName.Home, p.accent, 18.dp, active = true)
                                    AppIcon(AppIconName.Library, p.muted, 18.dp)
                                }
                            }
                            Text(st.label, color = p.text, fontSize = TextSizes.caption)
                        }
                    }
                }
                Text("Στυλ εργαλείων", color = p.text, fontSize = TextSizes.body, modifier = Modifier.padding(top = 6.dp))
                Text("Κουρδιστήρι, συγχορδίες, μετρονόμος. Ίδιο με το «✦» στο Κούρδισμα.", color = p.muted, fontSize = TextSizes.caption)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TunerLook.entries.forEach { l -> LookTile(l, ToolPrefs.look == l, Modifier.weight(1f)) { ToolPrefs.changeLook(l) } }
                }
            }
        }

        if (group == Group.Song) Section("ΤΡΑΓΟΥΔΙ") {
            Item("Οθόνη ανοιχτή στο τραγούδι", "Παίζει ή σε παύση, μέχρι να βγεις. Αλλού σβήνει όπως ορίζει το κινητό.") {
                Toggle(s.keepScreenOn) { vm.updateSettings { it.copy(keepScreenOn = !it.keepScreenOn) } }
            }
            Item("Μέγεθος διαγραμμάτων") {
                Segmented(DiagramSize.entries.map { it.label to it }, s.diagramSize) { v -> vm.updateSettings { it.copy(diagramSize = v) } }
            }
            Item("Συγχορδίες", "Αναλυτικές: με 7, maj7, m7, sus όπου τις βρήκε το AI. Για τραγούδια που αναλύθηκαν από την έκδοση 0.9.0.", last = true) {
                Segmented(listOf("Απλές" to false, "Αναλυτικές" to true), s.detailedChords) { v -> vm.updateSettings { it.copy(detailedChords = v) } }
            }
        }

        if (group == Group.Song) Section("ΕΠΟΜΕΝΟ ΤΡΑΓΟΥΔΙ") {
            Item("Αυτόματα το επόμενο", "Στο τέλος παίζει ένα σχετικό τραγούδι από το YouTube, όπως στο YouTube. Σε λίστα, μετά το τελευταίο της τραγούδι.") {
                Toggle(s.autoNext) { vm.updateSettings { it.copy(autoNext = !it.autoNext) } }
            }
            Item("Ανάλυση από πριν", "Οι συγχορδίες του επόμενου βρίσκονται όσο παίζει το τωρινό. Αν δεν το ανοίξεις, σβήνεται.") {
                Segmented(io.github.bmpapad81.akordio.data.Prefetch.entries.map { it.label to it }, s.prefetch) { v -> vm.updateSettings { it.copy(prefetch = v) } }
            }
            Item("Χωρίς mix και μεγάλα βίντεο", "Παραλείπει βίντεο πάνω από 10 λεπτά", last = true) {
                Toggle(s.skipLong) { vm.updateSettings { it.copy(skipLong = !it.skipLong) } }
            }
        }

        if (group == Group.Analysis) Section("ΑΝΑΛΥΣΗ") {
            Item("Τρόπος", "Για τα νέα τραγούδια και το «Ανάλυση ξανά»") {
                Segmented(AnalysisMethod.entries.map { it.label to it }, s.analysisMethod) { v -> vm.updateSettings { it.copy(analysisMethod = v) } }
            }
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Νέα (AI): μέσα στο κινητό, το μοντέλο BTC του ChordMini για τις συγχορδίες και το Beat This! για τον ρυθμό και τα μέτρα (και 3/4, 7/8). Διορθώνει μόνο του τραγούδια που είναι λίγο ξεκούρδιστα. Θέλει λίγα δευτερόλεπτα παραπάνω.", color = p.muted, fontSize = TextSizes.caption)
                Text("Κλασική: χωρίς AI, με ανίχνευση κουρδίσματος και χωρισμό ντραμς.", color = p.muted, fontSize = TextSizes.caption)
                Text("Τα τραγούδια που έχεις ήδη μένουν όπως είναι, μέχρι να κάνεις «Ανάλυση ξανά».", color = p.muted, fontSize = TextSizes.caption)
            }
        }

        if (group == Group.Instrument) Section("ΟΡΓΑΝΟ") {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Τα διαγράμματα αλλάζουν παντού: ταινία, μεγάλα διαγράμματα, PDF.", color = p.muted, fontSize = TextSizes.caption)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Instrument.entries.forEach { ins ->
                        Chip(ins.short, s.instrument == ins, small = true) { vm.updateSettings { it.copy(instrument = ins) } }
                    }
                }
            }
            Item("Αριστερόχειρας", "Καθρεφτίζει τα διαγράμματα", last = true) {
                Toggle(s.leftHanded) { vm.updateSettings { it.copy(leftHanded = !it.leftHanded) } }
            }
        }

        if (group == Group.Tuning) Section("ΚΟΥΡΔΙΣΜΑ") {
            Item("Φωνή", "Λέει «σφίξε», «χαλάρωσε», «εντάξει». Θέλει την ελληνική φωνή του κινητού.") {
                Toggle(ToolPrefs.voice) { ToolPrefs.changeVoice(!ToolPrefs.voice) }
            }
            Item("Προειδοποίηση για θόρυβο") {
                Toggle(ToolPrefs.noise) { ToolPrefs.changeNoise(!ToolPrefs.noise) }
            }
            Item("Δόνηση όταν κουρδίσει", last = true) {
                Toggle(ToolPrefs.haptic) { ToolPrefs.changeHaptic(!ToolPrefs.haptic) }
            }
        }

        if (group == Group.Pdf) Section("ΦΥΛΛΟ ΣΥΓΧΟΡΔΙΩΝ (PDF)") {
            Item("Μέγεθος χαρτιού") {
                Segmented(Paper.entries.map { it.label to it }, s.paper) { v -> vm.updateSettings { it.copy(paper = v) } }
            }
            Item("Γράμματα") {
                Segmented(TextSize.entries.map { it.label to it }, s.textSize) { v -> vm.updateSettings { it.copy(textSize = v) } }
            }
            Item("Διαγράμματα συγχορδιών") {
                Toggle(s.diagrams) { vm.updateSettings { it.copy(diagrams = !it.diagrams) } }
            }
            Item("Ψάξε στίχους αυτόματα", "LRCLIB και υπότιτλοι του βίντεο", last = true) {
                Toggle(s.findLyrics) { vm.updateSettings { it.copy(findLyrics = !it.findLyrics) } }
            }
        }

        if (group == Group.Data) Section("ΕΝΗΜΕΡΩΣΕΙΣ") {
            Item("Έλεγχος για ενημερώσεις", "Μία φορά τη μέρα, με ειδοποίηση") {
                Toggle(s.autoUpdate) { vm.updateSettings { it.copy(autoUpdate = !it.autoUpdate) } }
            }
            Item(
                "Έλεγξε τώρα",
                vm.update?.let { "Υπάρχει η έκδοση ${it.version}" } ?: "Έχεις την έκδοση ${vm.versionName}",
                last = true,
                onClick = { if (vm.update != null) vm.updateDialog = true else vm.checkForUpdates(manual = true) },
            ) {
                Text(
                    if (vm.update != null) "Ενημέρωση" else "Έλεγξε τώρα", color = p.onAccent, fontSize = TextSizes.small, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(Corners.m)).background(if (vm.update != null) p.warn else p.accent)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }

        if (group == Group.Data) Section("ΑΝΤΙΓΡΑΦΟ ΑΣΦΑΛΕΙΑΣ") {
            Item("Δημιουργία αντιγράφου", "Τραγούδια, λίστες, αγαπημένα, διορθώσεις, ρυθμίσεις. Ποτέ ήχος.", onClick = {
                save.launch(vm.backupFileName())
            }) { Text("›", color = p.muted, fontSize = TextSizes.headline) }
            Item("Επαναφορά από αρχείο", "Από Λήψεις, Google Drive, Viber…", onClick = {
                open.launch(arrayOf("application/json", "application/octet-stream", "text/plain", "*/*"))
            }) { Text("›", color = p.muted, fontSize = TextSizes.headline) }
            Item("Υπενθύμιση κάθε μήνα", "Ειδοποίηση να κάνεις νέο αντίγραφο") {
                Toggle(s.backupReminder) { vm.updateSettings { it.copy(backupReminder = !it.backupReminder) } }
            }
            Item("Τελευταίο αντίγραφο", last = true) {
                Text(
                    if (vm.lastBackup > 0) SimpleDateFormat("d MMM yyyy", Locale("el")).format(Date(vm.lastBackup)) else "ποτέ",
                    color = p.muted, fontSize = TextSizes.body
                )
            }
        }

        if (group == Group.About) Section("ΣΧΕΤΙΚΑ") {
            Item("Δημιουργός", AUTHOR) {}
            Item("Έκδοση") { Text(vm.versionName, color = p.muted, fontSize = TextSizes.body) }
            Item("Κώδικας στο GitHub", "Δωρεάν και ανοιχτού κώδικα (GPL-3.0)", onClick = {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/bmpapad81/akordio")))
            }) { Text("›", color = p.muted, fontSize = TextSizes.headline) }
            Item("Επικοινωνία", "bmpapad81@gmail.com", last = true, onClick = {
                context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:bmpapad81@gmail.com")))
            }) { Text("›", color = p.muted, fontSize = TextSizes.headline) }
        }
        Spacer(Modifier.height(90.dp))
    }

    vm.pendingRestore?.let { b ->
        var replace by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { vm.pendingRestore = null },
            containerColor = p.panel,
            title = { Text("Επαναφορά", color = p.text) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Το αντίγραφο έχει ${b.songs.size} τραγούδια, ${b.library.lists.size} λίστες και ${b.editCount} διορθώσεις.",
                        color = p.text, fontSize = TextSizes.body
                    )
                    RadioRow("Πρόσθεσε σε όσα έχω", !replace) { replace = false }
                    RadioRow("Αντικατάστησε τα πάντα (και τις ρυθμίσεις)", replace) { replace = true }
                }
            },
            confirmButton = { TextButton(onClick = { vm.applyRestore(replace) }) { Text("Επαναφορά", color = p.accent) } },
            dismissButton = { TextButton(onClick = { vm.pendingRestore = null }) { Text("Άκυρο", color = p.muted) } },
        )
    }
    vm.backupMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { vm.backupMessage = null },
            containerColor = p.panel,
            text = { Text(msg, color = p.text) },
            confirmButton = { TextButton(onClick = { vm.backupMessage = null }) { Text("OK", color = p.accent) } },
        )
    }
}

@Composable
private fun ThemeTile(mode: ThemeMode, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    val (bg, a, b) = when (mode) {
        ThemeMode.System -> Triple(androidx.compose.ui.graphics.Color(0xFF17191C), androidx.compose.ui.graphics.Color(0xFF2DD4BF), androidx.compose.ui.graphics.Color(0xFFF3F1EC))
        ThemeMode.Dark -> Triple(androidx.compose.ui.graphics.Color(0xFF17191C), androidx.compose.ui.graphics.Color(0xFF2DD4BF), androidx.compose.ui.graphics.Color(0xFF202327))
        ThemeMode.Light -> Triple(androidx.compose.ui.graphics.Color(0xFFF3F1EC), androidx.compose.ui.graphics.Color(0xFF0F766E), androidx.compose.ui.graphics.Color(0xFFFFFFFF))
        ThemeMode.Oled -> Triple(androidx.compose.ui.graphics.Color(0xFF000000), androidx.compose.ui.graphics.Color(0xFF2DD4BF), androidx.compose.ui.graphics.Color(0xFF0E0F11))
        ThemeMode.MaterialYou -> Triple(p.bg, p.accent, p.next)
        ThemeMode.Aurora -> Triple(androidx.compose.ui.graphics.Color(0xFF0B0D12), androidx.compose.ui.graphics.Color(0xFF22D3EE), androidx.compose.ui.graphics.Color(0xFFA78BFA))
        ThemeMode.Neon -> Triple(androidx.compose.ui.graphics.Color(0xFF050506), androidx.compose.ui.graphics.Color(0xFFFF2E88), androidx.compose.ui.graphics.Color(0xFF22D3EE))
    }
    Row(
        modifier.clip(RoundedCornerShape(Corners.m)).background(if (on) p.accentSoft else p.bg)
            .border(1.dp, if (on) p.accent else p.line, RoundedCornerShape(Corners.m))
            .clickable(onClick = onClick).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(width = 30.dp, height = 22.dp).clip(RoundedCornerShape(5.dp)).background(bg), contentAlignment = Alignment.Center) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(a))
                Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(b))
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(mode.label, color = p.text, fontSize = TextSizes.small, maxLines = 2)
    }
}

@Composable
private fun RadioRow(text: String, on: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(18.dp).clip(RoundedCornerShape(9.dp)).border(if (on) 5.dp else 2.dp, if (on) p.accent else p.muted, RoundedCornerShape(9.dp)))
        Spacer(Modifier.width(10.dp))
        Text(text, color = p.text, fontSize = TextSizes.body)
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    val p = LocalPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = p.muted, fontSize = TextSizes.caption, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.padding(start = 4.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.l)).background(p.panel)
                .border(1.dp, p.line, RoundedCornerShape(Corners.l)),
        ) { content() }
    }
}

@Composable
private fun Item(
    label: String, sub: String? = null, last: Boolean = false, onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit,
) {
    val p = LocalPalette.current
    Column {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(label, color = p.text, fontSize = TextSizes.body)
                sub?.let { Text(it, color = p.muted, fontSize = TextSizes.caption) }
            }
            trailing()
        }
        if (!last) Box(Modifier.fillMaxWidth().padding(start = 14.dp).heightIn(min = 1.dp, max = 1.dp).background(p.line))
    }
}

@Composable
private fun <T> Segmented(options: List<Pair<String, T>>, value: T, onPick: (T) -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.clip(RoundedCornerShape(Corners.s)).background(p.bg).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        options.forEach { (label, v) ->
            val on = v == value
            Box(
                Modifier.clip(RoundedCornerShape(Corners.s)).background(if (on) p.accent else p.bg)
                    .clickable { onPick(v) }.padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(label, color = if (on) p.onAccent else p.text, fontSize = TextSizes.small, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun Toggle(on: Boolean, onChange: () -> Unit) = AppSwitch(on) { onChange() }

/** The card at the top: version, songs, lists and the last backup, with a ring that is green when all is up to date. */
@Composable
private fun StatusCard(vm: MainViewModel) {
    val ok = vm.update == null
    val spin = androidx.compose.animation.core.rememberInfiniteTransition(label = "status")
    val phase by spin.animateFloat(
        0f, 6.283f,
        androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(9000, easing = androidx.compose.animation.core.LinearEasing)),
        label = "phase",
    )
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.xl)).background(p.panel)
            .border(1.dp, p.line, RoundedCornerShape(Corners.xl)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusRing(ok, phase, Modifier.size(70.dp))
        Spacer(Modifier.width(14.dp))
        Column {
            Text("Akordio ${vm.versionName}", color = p.text, fontSize = TextSizes.title, fontWeight = FontWeight.Black)
            Text(
                if (ok) "Ενημερωμένη" else "Υπάρχει η έκδοση ${vm.update?.version}",
                color = if (ok) p.good else p.warn, fontSize = TextSizes.small, fontWeight = FontWeight.SemiBold,
            )
            Text("${vm.allSongs.size} τραγούδια · ${vm.library.lists.size} λίστες", color = p.muted, fontSize = TextSizes.small)
            Text(
                "Αντίγραφο: " + if (vm.lastBackup > 0) SimpleDateFormat("d MMM", Locale("el")).format(Date(vm.lastBackup)) else "ποτέ",
                color = p.muted, fontSize = TextSizes.small,
            )
        }
    }
}

/** A small picture of a look of the tools, to choose it. */
@Composable
private fun LookTile(look: TunerLook, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    Column(
        modifier.clip(RoundedCornerShape(Corners.m)).background(if (on) p.accentSoft else Color.Transparent)
            .border(if (on) 1.5.dp else 1.dp, if (on) p.accent else p.line, RoundedCornerShape(Corners.m))
            .clickable(onClick = onClick).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val frame = TunerFrame(6, 2, setOf(0, 1), heard = true, inTune = false, cents = -10f, phase = 0.6f, flash = 0f, pairs = false)
        Box(Modifier.size(width = 64.dp, height = 54.dp)) {
            when (look) {
                TunerLook.Laser -> LaserView(frame)
                TunerLook.Planet -> PlanetView(frame)
                TunerLook.Hologram -> HologramView(frame)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(look.label, color = if (on) p.text else p.muted, fontSize = TextSizes.caption, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
    }
}
