package io.github.bmpapad81.akordio.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.bmpapad81.akordio.MainViewModel
import io.github.bmpapad81.akordio.R

/** Bar at the top of the home screen when a newer version exists. */
@Composable
fun UpdateBanner(vm: MainViewModel) {
    val p = LocalPalette.current
    val info = vm.update ?: return
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.m)).background(p.accentSoft)
            .border(1.dp, p.accent.copy(alpha = 0.5f), RoundedCornerShape(Corners.m))
            .clickable { vm.updateDialog = true }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(36.dp).accentFill(p, RoundedCornerShape(Corners.l)), contentAlignment = Alignment.Center) {
            Text("↑", color = p.onAccent, fontSize = TextSizes.headline, fontWeight = FontWeight.Black)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Νέα έκδοση ${info.version}", color = p.text, fontSize = TextSizes.body, fontWeight = FontWeight.Bold)
            Text("Έχεις την ${vm.versionName} · δες τι άλλαξε", color = p.muted, fontSize = TextSizes.caption)
        }
        Box(
            Modifier.heightIn(min = 34.dp).accentFill(p, RoundedCornerShape(17.dp)).clickable { vm.updateDialog = true }
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) { Text("Ενημέρωση", color = p.onAccent, fontSize = TextSizes.small, fontWeight = FontWeight.Bold) }
    }
}

/** What changed, download progress, and the install button. Also shows update messages. */
@Composable
fun UpdateDialogs(vm: MainViewModel) {
    val p = LocalPalette.current
    val info = vm.update
    if (vm.updateDialog && info != null) {
        AlertDialog(
            onDismissRequest = { if (vm.updateProgress == null) vm.updateDialog = false },
            containerColor = p.panel,
            title = { Text("Νέα έκδοση ${info.version}", color = p.text) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Έχεις την ${vm.versionName}" + if (info.date.isNotEmpty()) " · ${info.date}" else "", color = p.muted, fontSize = TextSizes.small)
                    if (info.notes.isNotBlank()) {
                        Text("ΤΙ ΑΛΛΑΞΕ", color = p.accent, fontSize = TextSizes.caption, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                        Text(
                            info.notes.replace(Regex("(?m)^#+\\s*"), "").replace("**", ""),
                            color = p.text, fontSize = TextSizes.body,
                            modifier = Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())
                        )
                    }
                    vm.updateProgress?.let { f ->
                        val mb = info.sizeBytes / 1_048_576f
                        Text(
                            "Κατέβασμα… ${(f * 100).toInt()}%" + if (mb > 0) " · %.0f από %.0f MB".format(f * mb, mb) else "",
                            color = p.muted, fontSize = TextSizes.caption
                        )
                        LinearProgressIndicator(progress = { f }, color = p.accent, trackColor = p.line, modifier = Modifier.fillMaxWidth())
                    }
                    vm.updateMessage?.let { Text(it, color = EDITED, fontSize = TextSizes.small) }
                    Text("Τα τραγούδια, οι λίστες και οι ρυθμίσεις σου μένουν.", color = p.muted, fontSize = TextSizes.caption)
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.clearUpdateMessage(); vm.downloadUpdate() }, enabled = vm.updateProgress == null) {
                    Text("Ενημέρωση τώρα", color = p.accent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { vm.updateDialog = false }, enabled = vm.updateProgress == null) { Text("Αργότερα", color = p.muted) }
            },
        )
    } else {
        vm.updateMessage?.let { msg ->
            if (msg == "Έλεγχος…") return
            AlertDialog(
                onDismissRequest = vm::clearUpdateMessage,
                containerColor = p.panel,
                text = { Text(msg, color = p.text) },
                confirmButton = { TextButton(onClick = vm::clearUpdateMessage) { Text("OK", color = p.accent) } },
            )
        }
    }
}

/** Shown for a moment when the app opens. */
@Composable
fun SplashScreen(version: String) {
    val p = LocalPalette.current
    Box(Modifier.fillMaxSize().background(p.bg)) {
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(104.dp).clip(RoundedCornerShape(28.dp)).background(Color(0xFF0F766E)), contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(150.dp))
            }
            Spacer(Modifier.height(18.dp))
            Text("Akordio", color = p.text, fontSize = 34.sp, fontWeight = FontWeight.Black)
            Text("Συγχορδίες για κάθε τραγούδι", color = p.muted, fontSize = TextSizes.body)
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 44.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("από", color = p.muted, fontSize = TextSizes.caption)
            Text(AUTHOR, color = p.accent, fontSize = TextSizes.body, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            Text("έκδοση $version · δωρεάν και ανοιχτού κώδικα", color = p.dim, fontSize = TextSizes.caption)
        }
    }
}
