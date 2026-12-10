package io.github.bmpapad81.akordio.ui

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import io.github.bmpapad81.akordio.MainViewModel
import io.github.bmpapad81.akordio.data.SavedSong
import io.github.bmpapad81.akordio.data.SongItem

@Composable
fun HomeScreen(vm: MainViewModel) {
    val p = LocalPalette.current
    val focus = LocalFocusManager.current
    var askClear by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf<SavedSong?>(null) }
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            // the app icon, the same as on the phone's home screen and the start screen
            Box(
                Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(androidx.compose.ui.graphics.Color(0xFF0F766E)),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(io.github.bmpapad81.akordio.R.drawable.ic_launcher_foreground),
                    contentDescription = "Akordio",
                    modifier = Modifier.size(49.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Text("Akordio", color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Black)
        }
        Spacer(Modifier.height(16.dp))
        if (vm.update != null) {
            UpdateBanner(vm)
            Spacer(Modifier.height(12.dp))
        }
        Text("Τι θέλεις να παίξεις σήμερα;", color = p.text, fontSize = 26.sp, fontWeight = FontWeight.Black, lineHeight = 31.sp)
        Spacer(Modifier.height(16.dp))

        Row(
            Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(p.panel)
                .border(1.dp, p.line, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Search, contentDescription = null, tint = p.muted)
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (vm.query.isEmpty()) {
                    Text("Τραγούδι, καλλιτέχνης ή link YouTube", color = p.muted, fontSize = 15.sp, maxLines = 1)
                }
                BasicTextField(
                    value = vm.query,
                    onValueChange = { vm.query = it },
                    singleLine = true,
                    textStyle = TextStyle(color = p.text, fontSize = 15.sp),
                    cursorBrush = SolidColor(p.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); vm.search() }),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (vm.searching) CircularProgressIndicator(Modifier.size(20.dp), color = p.accent, strokeWidth = 2.dp)
        }
        vm.searchError?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = p.muted, fontSize = 13.sp)
        }
        Spacer(Modifier.height(16.dp))

        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (vm.results.isNotEmpty()) {
                item { SectionTitle("Αποτελέσματα") }
                items(vm.results, key = { "r" + it.videoId }) { item ->
                    SongRow(item.thumbnail, item.title, "${item.artist} · ${formatTime(item.durationSec.toFloat())}", null) {
                        focus.clearFocus(); vm.open(item)
                    }
                }
            }
            if (vm.recent.isNotEmpty()) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { SectionTitle("Πρόσφατα") }
                        Text(
                            "Καθαρισμός", color = p.accent, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(8.dp)).clickable { askClear = true }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }
                }
                items(vm.recent, key = { "s" + it.videoId }) { song ->
                    SongRow(
                        song.thumbnail, song.title, "${song.artist} · ${formatTime(song.durationSec.toFloat())}", chordPreview(song),
                        onHide = { vm.hideFromRecent(song.videoId) },
                        onDelete = { askDelete = song },
                    ) {
                        vm.openSaved(song)
                    }
                }
            }
            if (vm.results.isEmpty() && vm.recent.isEmpty()) {
                item {
                    Text(
                        "Γράψε ένα τραγούδι ή κάνε «Κοινοποίηση» από το YouTube στο Akordio.",
                        color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }
    }

    // "Αναίρεση" after taking songs off the list or deleting one
    vm.homeUndo?.let { u ->
        LaunchedEffect(u) { kotlinx.coroutines.delay(6000); vm.dismissHomeUndo() }
        Row(
            Modifier.align(Alignment.BottomCenter).padding(16.dp).fillMaxWidth()
                .clip(RoundedCornerShape(12.dp)).background(p.panel2).border(1.dp, p.line, RoundedCornerShape(12.dp))
                .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(u.message, color = p.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Text(
                "Αναίρεση", color = p.accent, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { vm.undoHome() }.padding(horizontal = 10.dp, vertical = 8.dp)
            )
        }
    }
    }

    if (askClear) {
        AlertDialog(
            onDismissRequest = { askClear = false },
            containerColor = p.panel,
            title = { Text("Καθαρισμός Πρόσφατων", color = p.text) },
            text = {
                Text(
                    "Τα τραγούδια φεύγουν μόνο από την Αρχική. Μένουν στη Βιβλιοθήκη (Ιστορικό), με τις συγχορδίες και τις διορθώσεις τους.",
                    color = p.muted
                )
            },
            confirmButton = { TextButton(onClick = { askClear = false; vm.clearRecent() }) { Text("Καθαρισμός", color = p.accent) } },
            dismissButton = { TextButton(onClick = { askClear = false }) { Text("Άκυρο", color = p.muted) } },
        )
    }
    askDelete?.let { song ->
        AlertDialog(
            onDismissRequest = { askDelete = null },
            containerColor = p.panel,
            title = { Text("Διαγραφή τραγουδιού", color = p.text) },
            text = {
                Text(
                    "«${song.title}» θα σβηστεί από το κινητό: συγχορδίες, διορθώσεις, και από αγαπημένα και λίστες. " +
                        "Αν το ανοίξεις ξανά, θα αναλυθεί από την αρχή.",
                    color = p.muted
                )
            },
            confirmButton = { TextButton(onClick = { askDelete = null; vm.deleteSong(song.videoId) }) { Text("Διαγραφή", color = deleteColor(p)) } },
            dismissButton = { TextButton(onClick = { askDelete = null }) { Text("Άκυρο", color = p.muted) } },
        )
    }
}

private fun deleteColor(p: Palette): Color = if (p.dark) Color(0xFFF87171) else Color(0xFFB42318)

@Composable
private fun SectionTitle(text: String) {
    val p = LocalPalette.current
    Text(text, color = p.text, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
}

private fun chordPreview(song: SavedSong): String =
    song.chords.filter { it != "N" }.distinct().take(4).joinToString("  ")

@Composable
private fun SongRow(
    thumb: String?, title: String, meta: String, chords: String?,
    onHide: (() -> Unit)? = null, onDelete: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val p = LocalPalette.current
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(width = 64.dp, height = 48.dp).clip(RoundedCornerShape(8.dp)).background(p.panel2)) {
            if (thumb != null) {
                AsyncImage(model = thumb, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(meta, color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!chords.isNullOrEmpty()) {
                Text(chords, color = p.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (onHide != null || onDelete != null) {
            Box {
                Box(Modifier.clip(RoundedCornerShape(20.dp)).clickable { menu = true }.padding(10.dp)) {
                    AppIcon(AppIconName.More, p.muted, 20.dp)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (onHide != null) DropdownMenuItem(text = { Text("Αφαίρεση από τα Πρόσφατα") }, onClick = { menu = false; onHide() })
                    if (onDelete != null) DropdownMenuItem(
                        text = { Text("Διαγραφή τραγουδιού", color = deleteColor(p)) },
                        onClick = { menu = false; onDelete() },
                    )
                }
            }
        }
    }
}

fun formatTime(sec: Float): String {
    val s = sec.toInt().coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}
