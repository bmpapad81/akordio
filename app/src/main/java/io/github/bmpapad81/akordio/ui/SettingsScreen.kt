package io.github.bmpapad81.akordio.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.bmpapad81.akordio.MainViewModel
import io.github.bmpapad81.akordio.data.Paper
import io.github.bmpapad81.akordio.data.TextSize
import io.github.bmpapad81.akordio.data.ThemeMode

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val p = LocalPalette.current
    val s = vm.settings
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: ""
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Ρυθμίσεις", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)

        Section("ΕΜΦΑΝΙΣΗ") {
            Item("Θέμα") {
                Segmented(
                    listOf("Σύστημα" to ThemeMode.System, "Σκούρο" to ThemeMode.Dark, "Ανοιχτό" to ThemeMode.Light), s.theme,
                ) { v -> vm.updateSettings { it.copy(theme = v) } }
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

        Section("ΣΧΕΤΙΚΑ") {
            Item("Έκδοση") { Text(version, color = p.muted, fontSize = 14.sp) }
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
