package io.github.bmpapad81.akordio.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.bmpapad81.akordio.MainViewModel
import io.github.bmpapad81.akordio.PdfState

/** The small windows shown while the chord-sheet PDF looks for lyrics. */
@Composable
fun PdfDialogs(vm: MainViewModel) {
    val p = LocalPalette.current
    when (vm.pdf) {
        is PdfState.Searching -> AlertDialog(
            onDismissRequest = vm::pdfDone,
            containerColor = p.panel,
            title = { Text("Φύλλο συγχορδιών", color = p.text) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    CircularProgressIndicator(Modifier.size(22.dp), color = p.accent, strokeWidth = 2.5.dp)
                    Text("Ψάχνω στίχους…", color = p.muted)
                }
            },
            confirmButton = { TextButton(onClick = vm::pdfWithoutLyrics) { Text("Χωρίς στίχους", color = p.accent) } },
            dismissButton = { TextButton(onClick = vm::pdfShowPaste) { Text("Δικοί μου στίχοι", color = p.muted) } },
        )
        is PdfState.NotFound -> AlertDialog(
            onDismissRequest = vm::pdfDone,
            containerColor = p.panel,
            title = { Text("Δεν βρέθηκαν στίχοι", color = p.text) },
            text = {
                Text(
                    "Μπορείς να επικολλήσεις τους στίχους από όπου θέλεις και θα μπουν οι συγχορδίες από πάνω. " +
                        "Ή φτιάξε το φύλλο μόνο με τις συγχορδίες.",
                    color = p.muted,
                )
            },
            confirmButton = { TextButton(onClick = vm::pdfShowPaste) { Text("Επικόλληση στίχων", color = p.accent) } },
            dismissButton = { TextButton(onClick = vm::pdfWithoutLyrics) { Text("Χωρίς στίχους", color = p.muted) } },
        )
        is PdfState.Paste -> PasteDialog(onDismiss = vm::pdfDone, onDone = vm::pdfWithPasted)
        else -> {}
    }
}

@Composable
internal fun PasteDialog(onDismiss: () -> Unit, onDone: (String) -> Unit) {
    val p = LocalPalette.current
    val clipboard = LocalClipboardManager.current
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.panel,
        title = { Text("Οι στίχοι σου", color = p.text) },
        text = {
            Column {
                Text(
                    "Μία γραμμή στίχων ανά γραμμή. Κενή γραμμή = αλλαγή στροφής. " +
                        "Αν οι στίχοι έχουν χρόνους [01:23.45], οι συγχορδίες μπαίνουν ακριβώς.",
                    color = p.muted, fontSize = TextSizes.small,
                )
                TextButton(onClick = { clipboard.getText()?.text?.let { text = it } }) {
                    Text("Επικόλληση από το πρόχειρο", color = p.accent)
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth().height(240.dp),
                    placeholder = { Text("Γράψε ή επικόλλησε εδώ τους στίχους") },
                )
            }
        },
        confirmButton = { TextButton(onClick = { onDone(text) }, enabled = text.isNotBlank()) { Text("Φτιάξε PDF", color = p.accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Άκυρο", color = p.muted) } },
    )
}
