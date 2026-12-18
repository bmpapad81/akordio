@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package io.github.bmpapad81.akordio.ui

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import io.github.bmpapad81.akordio.MainViewModel
import io.github.bmpapad81.akordio.SongFilter
import io.github.bmpapad81.akordio.SongSort
import io.github.bmpapad81.akordio.data.SavedSong
import io.github.bmpapad81.akordio.data.SongList
import io.github.bmpapad81.akordio.data.YouTubeRepo
import kotlin.math.roundToInt

private val ROW_HEIGHT = 68.dp

/**
 * The "Τραγούδια" tab: search on top, then every song on the phone. Favourites and lists are
 * filters over the same list; a list shows a big ▶ that plays its songs in order.
 */
@Composable
fun HomeScreen(vm: MainViewModel) {
    val p = LocalPalette.current
    val focus = LocalFocusManager.current
    var searchFocused by remember { mutableStateOf(false) }
    val searching = searchFocused || vm.query.isNotEmpty()
    var sheetSong by remember { mutableStateOf<SavedSong?>(null) }
    var newList by remember { mutableStateOf(false) }

    BackHandler(enabled = searching) {
        vm.clearSearch()
        focus.clearFocus()
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            if (!searching) {
                Row(Modifier.padding(top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Akordio", color = p.text, fontSize = 26.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                    Box(
                        Modifier.size(34.dp).clip(CircleShape).background(Color(0xFF0F766E)),
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.foundation.Image(
                            androidx.compose.ui.res.painterResource(io.github.bmpapad81.akordio.R.drawable.ic_launcher_foreground),
                            contentDescription = "Akordio",
                            modifier = Modifier.size(49.dp),
                        )
                    }
                }
                if (vm.update != null) {
                    UpdateBanner(vm)
                    Spacer(Modifier.height(12.dp))
                }
            } else {
                Spacer(Modifier.height(14.dp))
            }
            SearchField(vm, searching, onFocus = { searchFocused = it }) {
                vm.clearSearch()
                focus.clearFocus()
            }
            if (searching) {
                SearchContent(vm) { focus.clearFocus() }
            } else {
                ClipboardCard(vm)
                AnalysisCard(vm)
                SongsContent(vm, onLongPress = { sheetSong = it }, onNewList = { newList = true })
            }
        }

        // "Αναίρεση" after a removal
        vm.homeUndo?.let { u ->
            LaunchedEffect(u) { kotlinx.coroutines.delay(6000); vm.dismissHomeUndo() }
            Row(
                Modifier.align(Alignment.BottomCenter).padding(14.dp).fillMaxWidth()
                    .shadow(8.dp, RoundedCornerShape(14.dp))
                    .clip(RoundedCornerShape(14.dp)).background(p.text)
                    .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(u.message, color = p.bg, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text(
                    "Αναίρεση", color = if (p.dark) Color(0xFF0F766E) else p.accentSoft, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { vm.undoHome() }.padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }
        }
    }

    sheetSong?.let { s -> SongSheet(vm, s) { sheetSong = null } }
    if (newList) {
        NameDialog("Νέα λίστα", onDismiss = { newList = false }) { vm.createList(it); newList = false }
    }
}

// ---------------------------------------------------------------- search

@Composable
private fun SearchField(vm: MainViewModel, active: Boolean, onFocus: (Boolean) -> Unit, onClose: () -> Unit) {
    val p = LocalPalette.current
    val focus = LocalFocusManager.current
    Row(
        Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(25.dp))
            .background(if (active) p.panel2 else p.panel)
            .then(if (active) Modifier.border(2.dp, p.accent, RoundedCornerShape(25.dp)) else Modifier)
            .padding(start = 8.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(36.dp).clip(CircleShape).then(if (active) Modifier.clickable(onClick = onClose) else Modifier),
            contentAlignment = Alignment.Center,
        ) { AppIcon(if (active) AppIconName.Back else AppIconName.Search, p.muted, 20.dp) }
        Spacer(Modifier.width(4.dp))
        Box(Modifier.weight(1f)) {
            if (vm.query.isEmpty()) {
                Text("Τραγούδι, καλλιτέχνης ή link", color = p.muted, fontSize = 15.sp, maxLines = 1)
            }
            BasicTextField(
                value = vm.query,
                onValueChange = { vm.query = it },
                singleLine = true,
                textStyle = TextStyle(color = p.text, fontSize = 15.sp),
                cursorBrush = SolidColor(p.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); vm.search() }),
                modifier = Modifier.fillMaxWidth().onFocusChanged { onFocus(it.isFocused) },
            )
        }
        if (vm.searching) {
            CircularProgressIndicator(Modifier.size(20.dp), color = p.accent, strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
        } else if (vm.query.isNotEmpty()) {
            Box(Modifier.size(36.dp).clip(CircleShape).clickable { vm.clearSearch() }, contentAlignment = Alignment.Center) {
                AppIcon(AppIconName.Close, p.muted, 18.dp)
            }
        }
    }
}

@Composable
private fun SearchContent(vm: MainViewModel, hideKeyboard: () -> Unit) {
    val p = LocalPalette.current
    val mine = remember(vm.query, vm.allSongs) { vm.libraryMatches(vm.query) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)) {
        if (mine.isNotEmpty()) {
            item { Label("Στα τραγούδια σου") }
            items(mine, key = { "m" + it.videoId }) { s ->
                SongRow(s.thumbnail, s.title, s.artist, key = s.key, favorite = vm.isFavorite(s.videoId),
                    onClick = { hideKeyboard(); vm.openSaved(s) })
            }
        }
        if (vm.results.isNotEmpty()) {
            item { Label("Από το YouTube") }
            items(vm.results, key = { "r" + it.videoId }) { item ->
                val saved = vm.song(item.videoId)
                SongRow(
                    item.thumbnail, item.title, "${item.artist} · ${formatTime(item.durationSec.toFloat())}",
                    key = saved?.key,
                    onClick = { hideKeyboard(); vm.open(item) },
                )
            }
        }
        vm.searchError?.let { e -> item { Text(e, color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 12.dp)) } }
        if (vm.recentSearches.isNotEmpty() && vm.results.isEmpty()) {
            item { Label("Πρόσφατες αναζητήσεις") }
            items(vm.recentSearches, key = { "q$it" }) { q ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .clickable { vm.query = q; hideKeyboard(); vm.search() }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppIcon(AppIconName.Refresh, p.dim, 18.dp)
                    Spacer(Modifier.width(14.dp))
                    Text(q, color = p.text, fontSize = 15.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Box(Modifier.size(36.dp).clip(CircleShape).clickable { vm.forgetSearch(q) }, contentAlignment = Alignment.Center) {
                        AppIcon(AppIconName.Close, p.dim, 16.dp)
                    }
                }
            }
        }
        if (vm.query.isEmpty() && vm.recentSearches.isEmpty()) {
            item {
                Text(
                    "Γράψε ένα τραγούδι ή κάνε «Κοινοποίηση» από την εφαρμογή βίντεο στο Akordio.",
                    color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, color = LocalPalette.current.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
}

// ---------------------------------------------------------------- cards

/**
 * Offers to open what the user copied. Android 12+ shows a notice every time an app reads the
 * clipboard, so there we only look at whether it holds text, and read it when the card is tapped.
 */
@Composable
private fun ClipboardCard(vm: MainViewModel) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val focused = LocalWindowInfo.current.isWindowFocused
    // key: what identifies this clip (its time, or the link itself), link: the link when known
    var clip by remember { mutableStateOf<Pair<String, String?>?>(null) }
    LaunchedEffect(focused) {
        if (!focused) return@LaunchedEffect
        clip = runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val d = cm.primaryClipDescription ?: return@runCatching null
            if (!d.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) && !d.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML)) return@runCatching null
            if (Build.VERSION.SDK_INT >= 31) {
                d.timestamp.toString() to null
            } else {
                val text = cm.primaryClip?.getItemAt(0)?.text?.toString()?.trim() ?: return@runCatching null
                val link = Regex("https?://\\S+").find(text)?.value ?: return@runCatching null
                if (!YouTubeRepo.isLink(link)) return@runCatching null
                link to link
            }
        }.getOrNull()
    }
    val c = clip ?: return
    if (c.first == vm.dismissedLink) return
    Row(
        Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.accentSoft)
            .clickable {
                val text = c.second ?: runCatching {
                    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip?.getItemAt(0)?.text?.toString()
                }.getOrNull()
                vm.dismissLink(c.first)
                if (!text.isNullOrBlank()) {
                    val link = Regex("https?://\\S+").find(text)?.value
                    if (link != null) vm.openLink(link) else { vm.query = text.trim().take(120); vm.search() }
                }
            }
            .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(AppIconName.Link, p.accent, 22.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(if (c.second != null) "Βρέθηκε link στο πρόχειρο" else "Άνοιγμα από το πρόχειρο", color = p.accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(c.second ?: "Επικόλλησε το link που αντέγραψες", color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.size(36.dp).clip(CircleShape).clickable { vm.dismissLink(c.first) }, contentAlignment = Alignment.Center) {
            AppIcon(AppIconName.Close, p.muted, 16.dp)
        }
    }
}

/** The analysis running in the background (or just finished): tap to see it or open the song. */
@Composable
private fun AnalysisCard(vm: MainViewModel) {
    val p = LocalPalette.current
    val st by vm.analysis.collectAsState()
    val item = st.item ?: return
    val title = st.title.ifEmpty { item.title.ifEmpty { "Νέο τραγούδι" } }
    Box(Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.panel).clickable { vm.openAnalysis() }) {
        Row(Modifier.padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            when {
                st.done != null -> Box(Modifier.size(30.dp).clip(CircleShape).background(p.accent), contentAlignment = Alignment.Center) {
                    AppIcon(AppIconName.Play, p.onAccent, 16.dp, filled = true)
                }
                st.error != null -> Box(Modifier.size(30.dp).clip(CircleShape).background(p.panel2), contentAlignment = Alignment.Center) {
                    Text("!", color = p.text, fontWeight = FontWeight.Black)
                }
                else -> CircularProgressIndicator(Modifier.size(28.dp), color = p.accent, trackColor = p.line, strokeWidth = 3.dp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    when {
                        st.done != null -> "$title · έτοιμο"
                        st.error != null -> "$title · δεν αναλύθηκε"
                        else -> "$title · ανάλυση…"
                    },
                    color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    when {
                        st.done != null -> "Πάτα για να παίξεις"
                        st.error != null -> "Πάτα για λεπτομέρειες"
                        else -> "${overall(st.step, st.fraction)}% · μπορείς να συνεχίσεις κανονικά"
                    },
                    color = p.muted, fontSize = 12.sp,
                )
            }
            if (st.done != null || st.error != null) {
                Box(Modifier.size(36.dp).clip(CircleShape).clickable { vm.dismissAnalysis() }, contentAlignment = Alignment.Center) {
                    AppIcon(AppIconName.Close, p.muted, 16.dp)
                }
            }
        }
        if (st.done == null && st.error == null) {
            Box(
                Modifier.align(Alignment.BottomStart).fillMaxWidth(overall(st.step, st.fraction) / 100f).height(3.dp).background(p.accent)
            )
        }
    }
}

/** The four steps of the analysis as one percentage. */
private fun overall(step: Int, fraction: Float): Int {
    val weights = floatArrayOf(0.35f, 0.15f, 0.4f, 0.1f)
    var done = 0f
    for (i in 0 until step.coerceAtMost(4)) done += weights[i]
    if (step < 4) done += weights[step] * fraction.coerceIn(0f, 1f)
    return (done * 100).roundToInt().coerceIn(0, 100)
}

// ---------------------------------------------------------------- the song list

@Composable
private fun SongsContent(vm: MainViewModel, onLongPress: (SavedSong) -> Unit, onNewList: () -> Unit) {
    val p = LocalPalette.current
    val filter = vm.filter
    val list = (filter as? SongFilter.InList)?.let { f -> vm.library.lists.firstOrNull { it.id == f.listId } }
    val songs = vm.visibleSongs()

    // filters: all, favourites, each list, +
    LazyRow(
        Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { FilterChip("Όλα", filter == SongFilter.All) { vm.filter = SongFilter.All } }
        item { FilterChip("♡ Αγαπημένα", filter == SongFilter.Favorites) { vm.filter = SongFilter.Favorites } }
        items(vm.library.lists, key = { it.id }) { l ->
            FilterChip(l.name, (filter as? SongFilter.InList)?.listId == l.id) { vm.filter = SongFilter.InList(l.id) }
        }
        item {
            Box(
                Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).border(1.dp, p.line, RoundedCornerShape(18.dp))
                    .clickable(onClick = onNewList).padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) { AppIcon(AppIconName.Plus, p.muted, 18.dp) }
        }
    }

    if (list != null) {
        ListHeader(vm, list, songs)
    } else {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (songs.size == 1) "1 τραγούδι" else "${songs.size} τραγούδια",
                color = p.dim, fontSize = 12.sp, modifier = Modifier.weight(1f),
            )
            SortMenu(vm)
        }
    }

    if (songs.isEmpty()) {
        Text(
            when {
                list != null -> "Η λίστα είναι άδεια. Κράτα πατημένο ένα τραγούδι και διάλεξε «Σε λίστα»."
                filter == SongFilter.Favorites -> "Πάτα την καρδιά ♡ στην οθόνη ενός τραγουδιού για να μπει εδώ."
                else -> "Γράψε ένα τραγούδι στην αναζήτηση ή κάνε «Κοινοποίηση» από την εφαρμογή βίντεο στο Akordio."
            },
            color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(top = 20.dp),
        )
        return
    }

    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val rowPx = with(density) { ROW_HEIGHT.toPx() }
    var dragId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 90.dp)) {
        items(songs, key = { it.videoId }) { s ->
            val dragging = dragId == s.videoId
            Box(
                Modifier.zIndex(if (dragging) 1f else 0f)
                    .graphicsLayer {
                        translationY = if (dragging) dragOffset else 0f
                        if (dragging) { scaleX = 1.02f; scaleY = 1.02f }
                    }
                    .then(if (dragging) Modifier.shadow(12.dp, RoundedCornerShape(14.dp)) else Modifier)
            ) {
                SwipeRow(
                    label = if (list != null) "Βγάλε" else "Διαγραφή",
                    onSwiped = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (list != null) vm.removeFromList(list.id, s.videoId) else vm.deleteSong(s.videoId)
                    },
                ) {
                    SongRow(
                        s.thumbnail, s.title, s.artist, key = s.key, favorite = vm.isFavorite(s.videoId),
                        background = if (dragging) p.panel2 else p.bg,
                        onClick = { vm.openSaved(s) },
                        onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onLongPress(s) },
                        handle = if (list == null) null else Modifier.pointerInput(s.videoId, list.id) {
                            // the handle: drag it to change the order of the list
                            detectDragGestures(
                                onDragStart = {
                                    dragId = s.videoId; dragOffset = 0f
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onDragEnd = { dragId = null; dragOffset = 0f },
                                onDragCancel = { dragId = null; dragOffset = 0f },
                            ) { change, amount ->
                                change.consume()
                                dragOffset += amount.y
                                val ids = vm.library.lists.firstOrNull { it.id == list.id }?.videoIds ?: return@detectDragGestures
                                val at = ids.indexOf(s.videoId)
                                if (dragOffset > rowPx / 2 && at < ids.lastIndex) {
                                    vm.moveInList(list.id, at, at + 1); dragOffset -= rowPx
                                } else if (dragOffset < -rowPx / 2 && at > 0) {
                                    vm.moveInList(list.id, at, at - 1); dragOffset += rowPx
                                }
                            }
                        },
                        handleActive = dragging,
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterChip(text: String, on: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(if (on) p.text else p.panel)
            .clickable(onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (on) p.bg else p.muted, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun SortMenu(vm: MainViewModel) {
    val p = LocalPalette.current
    var open by remember { mutableStateOf(false) }
    Box {
        Text(
            vm.sort.label + " ▾", color = p.muted, fontSize = 12.sp,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { open = true }.padding(horizontal = 6.dp, vertical = 6.dp),
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            SongSort.entries.forEach { s ->
                DropdownMenuItem(
                    text = { Text(s.label, fontWeight = if (s == vm.sort) FontWeight.Bold else FontWeight.Normal) },
                    onClick = { open = false; vm.changeSort(s) },
                )
            }
        }
    }
}

@Composable
private fun ListHeader(vm: MainViewModel, list: SongList, songs: List<SavedSong>) {
    val p = LocalPalette.current
    var menu by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    val minutes = (songs.sumOf { it.durationSec } / 60.0).roundToInt()
    Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(list.name, color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                (if (songs.size == 1) "1 τραγούδι" else "${songs.size} τραγούδια") + if (minutes > 0) " · $minutes λεπτά" else "",
                color = p.muted, fontSize = 13.sp,
            )
        }
        Box {
            Box(Modifier.size(40.dp).clip(CircleShape).clickable { menu = true }, contentAlignment = Alignment.Center) {
                AppIcon(AppIconName.More, p.muted, 20.dp)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Ανακάτεμα και παίξε") }, enabled = songs.isNotEmpty(), onClick = { menu = false; vm.playList(list.id, shuffle = true) })
                DropdownMenuItem(text = { Text("Μετονομασία") }, onClick = { menu = false; rename = true })
                DropdownMenuItem(text = { Text("Διαγραφή λίστας", color = deleteColor(p)) }, onClick = { menu = false; vm.deleteList(list.id) })
            }
        }
        Spacer(Modifier.width(6.dp))
        Box(
            Modifier.size(54.dp).shadow(6.dp, CircleShape).clip(CircleShape).background(if (songs.isEmpty()) p.panel2 else p.accent)
                .clickable(enabled = songs.isNotEmpty()) { vm.playList(list.id) },
            contentAlignment = Alignment.Center,
        ) { AppIcon(AppIconName.Play, if (songs.isEmpty()) p.dim else p.onAccent, 24.dp, filled = true) }
    }
    if (songs.size > 1) {
        Text("Σύρε τη λαβή ═ για να αλλάξεις τη σειρά", color = p.dim, fontSize = 12.sp, modifier = Modifier.padding(bottom = 2.dp))
    }
    if (rename) {
        NameDialog("Μετονομασία λίστας", initial = list.name, confirm = "Αποθήκευση", onDismiss = { rename = false }) {
            vm.renameList(list.id, it); rename = false
        }
    }
}

/** A row that slides to the left to be deleted (or taken off a list). */
@Composable
private fun SwipeRow(label: String, onSwiped: () -> Unit, content: @Composable () -> Unit) {
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { v ->
            if (v == SwipeToDismissBoxValue.EndToStart) { onSwiped(); true } else false
        },
        positionalThreshold = { it * 0.35f },
    )
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            val showing = state.dismissDirection == SwipeToDismissBoxValue.EndToStart
            Row(
                Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp))
                    .background(if (showing) Color(0xFF7F1D1D) else Color.Transparent)
                    .padding(horizontal = 22.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showing) {
                    AppIcon(AppIconName.Trash, Color(0xFFFECACA), 18.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(label, color = Color(0xFFFECACA), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        },
    ) { content() }
}

@Composable
private fun SongRow(
    thumb: String?, title: String, sub: String,
    key: String? = null, favorite: Boolean = false,
    background: Color = LocalPalette.current.bg,
    onClick: () -> Unit, onLongClick: (() -> Unit)? = null,
    /** When set, a drag handle is shown at the end, with this gesture. */
    handle: Modifier? = null,
    handleActive: Boolean = false,
) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().height(ROW_HEIGHT).clip(RoundedCornerShape(14.dp)).background(background)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(p.panel2)) {
            if (thumb != null) AsyncImage(thumb, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub.isNotEmpty()) Text(sub, color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (favorite) {
            Spacer(Modifier.width(6.dp))
            AppIcon(AppIconName.Heart, p.accent, 15.dp, filled = true)
        }
        if (!key.isNullOrEmpty()) {
            Spacer(Modifier.width(8.dp))
            Text(
                key.replace("#", "♯"), color = p.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(p.accentSoft).padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        if (handle != null) {
            Spacer(Modifier.width(4.dp))
            Box(Modifier.size(40.dp).clip(CircleShape).then(handle), contentAlignment = Alignment.Center) {
                AppIcon(AppIconName.Grip, if (handleActive) p.accent else p.dim, 20.dp)
            }
        }
    }
}

// ---------------------------------------------------------------- the sheet of a song

@Composable
private fun SongSheet(vm: MainViewModel, song: SavedSong, onClose: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val list = (vm.filter as? SongFilter.InList)?.let { f -> vm.library.lists.firstOrNull { it.id == f.listId } }
    var pickList by remember { mutableStateOf(false) }
    val fav = vm.isFavorite(song.videoId)
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = p.panel,
    ) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(p.panel2)) {
                    if (song.thumbnail != null) AsyncImage(song.thumbnail, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(song.title, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOf(song.artist, song.key.replace("#", "♯"), "%.0f BPM".format(song.bpm)).filter { it.isNotBlank() }.joinToString(" · "),
                        color = p.muted, fontSize = 13.sp, maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                SheetAction(AppIconName.Heart, if (fav) "Αγαπημένο" else "Αγαπημένο", on = fav) { vm.toggleFavorite(song.videoId) }
                SheetAction(AppIconName.Plus, "Σε λίστα") { pickList = true }
                SheetAction(AppIconName.Share, "Μοίρασε") {
                    val text = "${song.title}${if (song.artist.isNotBlank()) " – " + song.artist else ""}\nhttps://youtu.be/${song.videoId}"
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
                    onClose()
                }
                SheetAction(AppIconName.Pdf, "PDF") { onClose(); vm.requestPdf(song, 0, 0) }
            }
            Spacer(Modifier.height(10.dp))
            SheetItem(AppIconName.Refresh, "Ανάλυση ξανά" + if (song.editCount > 0) " (κρατά τις διορθώσεις)" else "") {
                onClose(); vm.reanalyze(song, keepEdits = song.editCount > 0, show = false)
            }
            if (list != null) {
                SheetItem(AppIconName.Close, "Βγάλε από τη λίστα «${list.name}»") { onClose(); vm.removeFromList(list.id, song.videoId) }
            }
            SheetItem(AppIconName.Trash, "Διαγραφή τραγουδιού", color = deleteColor(p)) { onClose(); vm.deleteSong(song.videoId) }
        }
    }
    if (pickList) {
        ListPickerDialog(
            vm.library.lists.filter { song.videoId !in it.videoIds },
            onDismiss = { pickList = false },
            onPick = { vm.addToList(it, song.videoId); pickList = false; onClose() },
            onCreate = { vm.createList(it, song.videoId); pickList = false; onClose() },
        )
    }
}

@Composable
private fun SheetAction(icon: AppIconName, label: String, on: Boolean = false, onClick: () -> Unit) {
    val p = LocalPalette.current
    Column(
        Modifier.width(76.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(54.dp).clip(RoundedCornerShape(16.dp)).background(if (on) p.accentSoft else p.panel2),
            contentAlignment = Alignment.Center,
        ) { AppIcon(icon, if (on) p.accent else p.text, 22.dp, filled = on) }
        Spacer(Modifier.height(6.dp))
        Text(label, color = p.muted, fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 1)
    }
}

@Composable
private fun SheetItem(icon: AppIconName, text: String, color: Color = LocalPalette.current.text, onClick: () -> Unit) {
    val p = LocalPalette.current
    Column {
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(icon, color, 20.dp)
            Spacer(Modifier.width(14.dp))
            Text(text, color = color, fontSize = 15.sp)
        }
    }
}

@Composable
private fun ListPickerDialog(lists: List<SongList>, onDismiss: () -> Unit, onPick: (String) -> Unit, onCreate: (String) -> Unit) {
    val p = LocalPalette.current
    var creating by remember { mutableStateOf(lists.isEmpty()) }
    if (creating) {
        NameDialog("Νέα λίστα", onDismiss = onDismiss, onDone = onCreate)
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.panel,
        title = { Text("Πρόσθεσε σε λίστα", color = p.text) },
        text = {
            Column {
                lists.forEach { l ->
                    Text(
                        l.name, color = p.text, fontSize = 16.sp,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { onPick(l.id) }.padding(vertical = 12.dp, horizontal = 4.dp),
                    )
                }
                Text(
                    "+ Νέα λίστα", color = p.accent, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { creating = true }.padding(vertical = 12.dp, horizontal = 4.dp),
                )
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Άκυρο", color = p.muted) } },
    )
}

@Composable
fun NameDialog(
    title: String, initial: String = "", confirm: String = "Δημιουργία",
    onDismiss: () -> Unit, onDone: (String) -> Unit,
) {
    val p = LocalPalette.current
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.panel,
        title = { Text(title, color = p.text) },
        text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, placeholder = { Text("π.χ. Πρόβα Σαββάτου") }) },
        confirmButton = { TextButton(onClick = { onDone(name.trim()) }, enabled = name.isNotBlank()) { Text(confirm, color = p.accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Άκυρο", color = p.muted) } },
    )
}

private fun deleteColor(p: Palette): Color = if (p.dark) Color(0xFFF87171) else Color(0xFFB42318)

fun formatTime(sec: Float): String {
    val s = sec.toInt().coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}
