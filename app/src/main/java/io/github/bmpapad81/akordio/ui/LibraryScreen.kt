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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import io.github.bmpapad81.akordio.MainViewModel
import io.github.bmpapad81.akordio.data.SavedSong

@Composable
fun LibraryScreen(vm: MainViewModel) {
    val p = LocalPalette.current
    var tab by rememberSaveable { mutableStateOf(1) }
    var newList by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Βιβλιοθήκη", color = p.text, fontSize = 24.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
            Text(
                "+ Νέα λίστα", color = p.onAccent, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(p.accent).clickable { newList = true }
                    .padding(horizontal = 14.dp, vertical = 9.dp)
            )
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.panel).border(1.dp, p.line, RoundedCornerShape(12.dp)).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            TabPill("Αγαπημένα", tab == 0, Modifier.weight(1f)) { tab = 0 }
            TabPill("Λίστες", tab == 1, Modifier.weight(1f)) { tab = 1 }
            TabPill("Ιστορικό", tab == 2, Modifier.weight(1f)) { tab = 2 }
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (tab) {
                0 -> {
                    val favs = vm.library.favorites.mapNotNull { vm.song(it) }
                    if (favs.isEmpty()) item { Empty("Πάτα την καρδιά ♡ στην οθόνη ενός τραγουδιού για να μπει εδώ.") }
                    items(favs, key = { "f" + it.videoId }) { s -> SavedRow(s) { vm.openSaved(s) } }
                }
                1 -> {
                    if (vm.library.lists.isEmpty()) item { Empty("Φτιάξε μια λίστα, π.χ. για πρόβα ή για βραδιά με φίλους.") }
                    items(vm.library.lists, key = { "l" + it.id }) { l ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.panel)
                                .border(1.dp, p.line, RoundedCornerShape(14.dp)).clickable { vm.openList(l.id) }.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(p.accentSoft), contentAlignment = Alignment.Center) {
                                Text("♫", color = p.accent, fontSize = 22.sp)
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(l.name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Text("${l.videoIds.size} τραγούδια", color = p.muted, fontSize = 13.sp)
                            }
                            Text("›", color = p.muted, fontSize = 24.sp)
                        }
                    }
                }
                else -> {
                    if (vm.allSongs.isEmpty()) item { Empty("Εδώ θα βλέπεις όσα τραγούδια έχεις ανοίξει.") }
                    items(vm.allSongs, key = { "h" + it.videoId }) { s -> SavedRow(s) { vm.openSaved(s) } }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.panel2).border(1.dp, p.line, RoundedCornerShape(12.dp)).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("✓", color = p.accent, fontWeight = FontWeight.Black)
            Spacer(Modifier.width(10.dp))
            Text("Οι συγχορδίες ανοίγουν και χωρίς ίντερνετ. Φύλλο σε PDF: από το ⋮ στην οθόνη του τραγουδιού.", color = p.muted, fontSize = 12.sp)
        }
        Spacer(Modifier.height(4.dp))
    }
    if (newList) {
        NameDialog("Νέα λίστα", onDismiss = { newList = false }) { vm.createList(it); newList = false }
    }
}

@Composable
fun ListDetailScreen(vm: MainViewModel, listId: String) {
    val p = LocalPalette.current
    val list = vm.library.lists.firstOrNull { it.id == listId } ?: return
    var confirmDelete by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("‹", color = p.text, fontSize = 30.sp, modifier = Modifier.clickable { vm.back() }.padding(end = 12.dp))
            Column(Modifier.weight(1f)) {
                Text(list.name, color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Black)
                Text("${list.videoIds.size} τραγούδια", color = p.muted, fontSize = 13.sp)
            }
            Text("Διαγραφή", color = p.muted, fontSize = 13.sp, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { confirmDelete = true }.padding(8.dp))
        }
        val songs = list.videoIds.mapNotNull { vm.song(it) }
        if (songs.isEmpty()) Empty("Η λίστα είναι άδεια. Άνοιξε ένα τραγούδι και από το ⋮ διάλεξε «Πρόσθεσε σε λίστα».")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(songs, key = { it.videoId }) { s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { SavedRow(s) { vm.openSaved(s) } }
                    Text("✕", color = p.muted, fontSize = 16.sp,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { vm.removeFromList(list.id, s.videoId) }.padding(10.dp))
                }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = p.panel,
            title = { Text("Διαγραφή λίστας;", color = p.text) },
            text = { Text("Σβήνεται μόνο η λίστα «${list.name}». Τα τραγούδια μένουν στη βιβλιοθήκη.", color = p.muted) },
            confirmButton = { TextButton(onClick = { confirmDelete = false; vm.deleteList(list.id) }) { Text("Διαγραφή", color = p.accent) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Άκυρο", color = p.muted) } },
        )
    }
}

@Composable
private fun Empty(text: String) {
    Text(text, color = LocalPalette.current.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 12.dp))
}

@Composable
fun SavedRow(song: SavedSong, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(width = 64.dp, height = 48.dp).clip(RoundedCornerShape(8.dp)).background(p.panel2)) {
            if (song.thumbnail != null) AsyncImage(song.thumbnail, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(song.artist, color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(song.chords.filter { it != "N" }.distinct().take(4).joinToString("  "), color = p.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun NameDialog(title: String, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    val p = LocalPalette.current
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.panel,
        title = { Text(title, color = p.text) },
        text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, placeholder = { Text("π.χ. Πρόβα Σαββάτου") }) },
        confirmButton = { TextButton(onClick = { onDone(name.trim()) }, enabled = name.isNotBlank()) { Text("Δημιουργία", color = p.accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Άκυρο", color = p.muted) } },
    )
}
