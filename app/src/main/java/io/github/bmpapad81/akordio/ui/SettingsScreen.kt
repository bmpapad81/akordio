package io.github.bmpapad81.akordio.ui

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

@Composable
fun SettingsScreen(vm: MainViewModel, onBack: (() -> Unit)? = null) {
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
        Modifier.fillMaxSize().background(p.bg).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                Box(Modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = onBack).padding(6.dp)) { AppIcon(AppIconName.Back, p.text) }
                Spacer(Modifier.width(6.dp))
            }
            Text("Ρυθμίσεις", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }

        Section("ΕΜΦΑΝΙΣΗ") {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Θέμα", color = p.text, fontSize = 15.sp)
                ThemeMode.entries.filter { it != ThemeMode.MaterialYou || materialYouAvailable }.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { m ->
                            ThemeTile(m, s.theme == m, Modifier.weight(1f)) { vm.updateSettings { it.copy(theme = m) } }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                if (s.theme in listOf(ThemeMode.System, ThemeMode.Dark, ThemeMode.Light, ThemeMode.Oled)) {
                    Text("Χρώμα της συγχορδίας που παίζει", color = p.text, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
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
                Text("Εικονίδια", color = p.text, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconStyle.entries.forEach { st ->
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                .background(if (s.iconStyle == st) p.accentSoft else p.bg)
                                .border(1.dp, if (s.iconStyle == st) p.accent else p.line, RoundedCornerShape(12.dp))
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
                            Text(st.label, color = p.text, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        Section("ΤΡΑΓΟΥΔΙ") {
            Item("Οθόνη ανοιχτή στο τραγούδι", "Παίζει ή σε παύση, μέχρι να βγεις. Αλλού σβήνει όπως ορίζει το κινητό.") {
                Toggle(s.keepScreenOn) { vm.updateSettings { it.copy(keepScreenOn = !it.keepScreenOn) } }
            }
            Item("Μέγεθος διαγραμμάτων", last = true) {
                Segmented(DiagramSize.entries.map { it.label to it }, s.diagramSize) { v -> vm.updateSettings { it.copy(diagramSize = v) } }
            }
        }

        Section("ΑΝΑΛΥΣΗ") {
            Item("Τρόπος", "Για τα νέα τραγούδια και το «Ανάλυση ξανά»") {
                Segmented(AnalysisMethod.entries.map { it.label to it }, s.analysisMethod) { v -> vm.updateSettings { it.copy(analysisMethod = v) } }
            }
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Νέα (AI): το μοντέλο ChordMini, μέσα στο κινητό. Πιο σωστές συγχορδίες, ακόμα και με ντραμς. Θέλει λίγα δευτερόλεπτα παραπάνω.", color = p.muted, fontSize = 12.sp)
                Text("Κλασική: χωρίς AI, με ανίχνευση κουρδίσματος και χωρισμό ντραμς.", color = p.muted, fontSize = 12.sp)
                Text("Τα τραγούδια που έχεις ήδη μένουν όπως είναι, μέχρι να κάνεις «Ανάλυση ξανά».", color = p.muted, fontSize = 12.sp)
            }
        }

        Section("ΟΡΓΑΝΟ") {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Τα διαγράμματα αλλάζουν παντού: ταινία, μεγάλα διαγράμματα, PDF.", color = p.muted, fontSize = 12.sp)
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

        Section("ΦΥΛΛΟ ΣΥΓΧΟΡΔΙΩΝ (PDF)") {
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

        Section("ΕΝΗΜΕΡΩΣΕΙΣ") {
            Item("Έλεγχος για ενημερώσεις", "Μία φορά τη μέρα, με ειδοποίηση") {
                Toggle(s.autoUpdate) { vm.updateSettings { it.copy(autoUpdate = !it.autoUpdate) } }
            }
            Item(
                "Έλεγξε τώρα",
                vm.update?.let { "Υπάρχει η έκδοση ${it.version}" } ?: "Έχεις την έκδοση ${vm.versionName}",
                last = true,
                onClick = { if (vm.update != null) vm.updateDialog = true else vm.checkForUpdates(manual = true) },
            ) { Text("›", color = p.muted, fontSize = 22.sp) }
        }

        Section("ΑΝΤΙΓΡΑΦΟ ΑΣΦΑΛΕΙΑΣ") {
            Item("Δημιουργία αντιγράφου", "Τραγούδια, λίστες, αγαπημένα, διορθώσεις, ρυθμίσεις. Ποτέ ήχος.", onClick = {
                save.launch(vm.backupFileName())
            }) { Text("›", color = p.muted, fontSize = 22.sp) }
            Item("Επαναφορά από αρχείο", "Από Λήψεις, Google Drive, Viber…", onClick = {
                open.launch(arrayOf("application/json", "application/octet-stream", "text/plain", "*/*"))
            }) { Text("›", color = p.muted, fontSize = 22.sp) }
            Item("Υπενθύμιση κάθε μήνα", "Ειδοποίηση να κάνεις νέο αντίγραφο") {
                Toggle(s.backupReminder) { vm.updateSettings { it.copy(backupReminder = !it.backupReminder) } }
            }
            Item("Τελευταίο αντίγραφο", last = true) {
                Text(
                    if (vm.lastBackup > 0) SimpleDateFormat("d MMM yyyy", Locale("el")).format(Date(vm.lastBackup)) else "ποτέ",
                    color = p.muted, fontSize = 14.sp
                )
            }
        }

        Section("ΣΧΕΤΙΚΑ") {
            Item("Δημιουργός", AUTHOR) {}
            Item("Έκδοση") { Text(vm.versionName, color = p.muted, fontSize = 14.sp) }
            Item("Κώδικας στο GitHub", "Δωρεάν και ανοιχτού κώδικα (GPL-3.0)", onClick = {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/bmpapad81/akordio")))
            }) { Text("›", color = p.muted, fontSize = 22.sp) }
            Item("Επικοινωνία", "bmpapad81@gmail.com", last = true, onClick = {
                context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:bmpapad81@gmail.com")))
            }) { Text("›", color = p.muted, fontSize = 22.sp) }
        }
        Text(
            "Το Akordio δεν συνδέεται με το YouTube ή την Google. Στο κινητό κρατιούνται μόνο οι συγχορδίες, ποτέ ήχος.",
            color = p.dim, fontSize = 12.sp,
        )
        Spacer(Modifier.height(8.dp))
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
                        color = p.text, fontSize = 14.sp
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
        modifier.clip(RoundedCornerShape(12.dp)).background(if (on) p.accentSoft else p.bg)
            .border(1.dp, if (on) p.accent else p.line, RoundedCornerShape(12.dp))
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
        Text(mode.label, color = p.text, fontSize = 13.sp, maxLines = 2)
    }
}

@Composable
private fun RadioRow(text: String, on: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(18.dp).clip(RoundedCornerShape(9.dp)).border(if (on) 5.dp else 2.dp, if (on) p.accent else p.muted, RoundedCornerShape(9.dp)))
        Spacer(Modifier.width(10.dp))
        Text(text, color = p.text, fontSize = 14.sp)
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    val p = LocalPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = p.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, modifier = Modifier.padding(start = 4.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.panel).border(1.dp, p.line, RoundedCornerShape(12.dp)),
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
                Text(label, color = p.text, fontSize = 15.sp)
                sub?.let { Text(it, color = p.muted, fontSize = 12.sp) }
            }
            trailing()
        }
        if (!last) Box(Modifier.fillMaxWidth().padding(start = 14.dp).heightIn(min = 1.dp, max = 1.dp).background(p.line))
    }
}

@Composable
private fun <T> Segmented(options: List<Pair<String, T>>, value: T, onPick: (T) -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.clip(RoundedCornerShape(9.dp)).background(p.bg).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        options.forEach { (label, v) ->
            val on = v == value
            Box(
                Modifier.clip(RoundedCornerShape(7.dp)).background(if (on) p.accent else p.bg)
                    .clickable { onPick(v) }.padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(label, color = if (on) p.onAccent else p.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun Toggle(on: Boolean, onChange: () -> Unit) {
    val p = LocalPalette.current
    Switch(
        checked = on, onCheckedChange = { onChange() },
        colors = SwitchDefaults.colors(checkedThumbColor = p.onAccent, checkedTrackColor = p.accent, uncheckedTrackColor = p.panel2),
    )
}
