@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package io.github.bmpapad81.akordio.ui

import androidx.compose.material3.minimumInteractiveComponentSize
import io.github.bmpapad81.akordio.data.MicSongs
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.DisposableEffect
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
import io.github.bmpapad81.akordio.music.ChordSummary
import io.github.bmpapad81.akordio.music.KeyId
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.roundToInt

private val ROW_HEIGHT = 72.dp
/** A row with the chord strip under the title. */
private val TALL_ROW = 92.dp
private val ROW_GAP = 8.dp

/**
 * The "Τραγούδια" tab. Home shows sections: "Συνέχισε", the lists as tiles and every song,
 * with the search at the bottom. A tile opens its list on a page of its own.
 */
@Composable
fun HomeScreen(vm: MainViewModel) {
    val p = LocalPalette.current
    val focus = LocalFocusManager.current
    var searchFocused by remember { mutableStateOf(false) }
    val searching = searchFocused || vm.query.isNotEmpty()
    var sheetSong by remember { mutableStateOf<SavedSong?>(null) }
    var newList by remember { mutableStateOf(false) }

    LaunchedEffect(searching) { vm.searchOpen = searching }
    DisposableEffect(Unit) { onDispose { vm.searchOpen = false } }
    BackHandler(enabled = searching) {
        vm.clearSearch()
        focus.clearFocus()
    }
    val onHome = vm.filter == SongFilter.All

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                when {
                    searching -> Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
                        Spacer(Modifier.height(8.dp))
                        SearchContent(vm) { focus.clearFocus() }
                    }
                    !onHome -> ListPage(vm, onLongPress = { sheetSong = it })
                    else -> Overview(vm, onLongPress = { sheetSong = it }, onNewList = { newList = true })
                }
            }
            // the search sits at the bottom, where the thumb reaches
            if (searching || onHome) {
                Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 6.dp)) {
                    SearchField(vm, searching, onFocus = { searchFocused = it }) {
                        vm.clearSearch()
                        focus.clearFocus()
                    }
                }
            }
        }

        // "Αναίρεση" after a removal
        vm.homeUndo?.let { u ->
            LaunchedEffect(u) { kotlinx.coroutines.delay(6000); vm.dismissHomeUndo() }
            Row(
                Modifier.align(Alignment.BottomCenter).padding(start = 14.dp, end = 14.dp, bottom = if (onHome) 72.dp else 14.dp).fillMaxWidth()
                    .shadow(8.dp, RoundedCornerShape(Corners.m))
                    .clip(RoundedCornerShape(Corners.m)).background(p.text)
                    .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(u.message, color = p.bg, fontSize = TextSizes.body, modifier = Modifier.weight(1f))
                Text(
                    "Αναίρεση", color = if (p.dark) Color(0xFF0F766E) else p.accentSoft, fontSize = TextSizes.body, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.clip(RoundedCornerShape(Corners.s)).clickable { vm.undoHome() }.padding(horizontal = 10.dp, vertical = 8.dp)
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
        Modifier.fillMaxWidth().height(54.dp).shadow(10.dp, RoundedCornerShape(27.dp))
            .clip(RoundedCornerShape(27.dp)).background(p.panel)
            .then(if (active) Modifier.border(2.dp, p.accent, RoundedCornerShape(27.dp)) else Modifier.border(1.dp, glassEdge(p), RoundedCornerShape(27.dp)))
            .padding(start = 8.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.minimumInteractiveComponentSize().size(36.dp).clip(CircleShape).then(if (active) Modifier.clickable(onClick = onClose) else Modifier),
            contentAlignment = Alignment.Center,
        ) { AppIcon(if (active) AppIconName.Back else AppIconName.Search, p.muted, 20.dp) }
        Spacer(Modifier.width(4.dp))
        Box(Modifier.weight(1f)) {
            if (vm.query.isEmpty()) {
                Text("Ψάξε τραγούδι ή βάλε link", color = p.muted, fontSize = TextSizes.body, maxLines = 1)
            }
            BasicTextField(
                value = vm.query,
                onValueChange = { vm.query = it },
                singleLine = true,
                textStyle = TextStyle(color = p.text, fontSize = TextSizes.body),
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
            Box(Modifier.minimumInteractiveComponentSize().size(36.dp).clip(CircleShape).clickable { vm.clearSearch() }, contentAlignment = Alignment.Center) {
                AppIcon(AppIconName.Close, p.muted, 18.dp)
            }
        }
    }
}

@Composable
private fun SearchContent(vm: MainViewModel, hideKeyboard: () -> Unit) {
    val p = LocalPalette.current
    val mine = remember(vm.query, vm.allSongs) { vm.libraryMatches(vm.query) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp)) {
        if (mine.isNotEmpty()) {
            item { Label("Στα τραγούδια σου") }
            items(mine, key = { "m" + it.videoId }) { s ->
                Box(Modifier.padding(bottom = ROW_GAP)) {
                    SongRow(s.thumbnail, s.title, s.artist, key = s.key, favorite = vm.isFavorite(s.videoId),
                        hidden = vm.isHidden(s.videoId), onClick = { hideKeyboard(); vm.openSaved(s) })
                }
            }
        }
        if (vm.results.isNotEmpty()) {
            item { Label("Από το YouTube") }
            items(vm.results, key = { "r" + it.videoId }) { item ->
                val saved = vm.song(item.videoId)
                Box(Modifier.padding(bottom = ROW_GAP)) {
                    SongRow(
                        item.thumbnail, item.title, "${item.artist} · ${formatTime(item.durationSec.toFloat())}",
                        key = saved?.key,
                        onClick = { hideKeyboard(); vm.open(item) },
                    )
                }
            }
        }
        vm.searchError?.let { e -> item { Text(e, color = p.muted, fontSize = TextSizes.small, modifier = Modifier.padding(vertical = 12.dp)) } }
        if (vm.recentSearches.isNotEmpty() && vm.results.isEmpty()) {
            item { Label("Πρόσφατες αναζητήσεις") }
            items(vm.recentSearches, key = { "q$it" }) { q ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.m))
                        .clickable { vm.query = q; hideKeyboard(); vm.search() }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppIcon(AppIconName.Refresh, p.dim, 18.dp)
                    Spacer(Modifier.width(14.dp))
                    Text(q, color = p.text, fontSize = TextSizes.body, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Box(Modifier.minimumInteractiveComponentSize().size(36.dp).clip(CircleShape).clickable { vm.forgetSearch(q) }, contentAlignment = Alignment.Center) {
                        AppIcon(AppIconName.Close, p.dim, 16.dp)
                    }
                }
            }
        }
        if (vm.query.isEmpty() && vm.recentSearches.isEmpty()) {
            item {
                Text(
                    "Γράψε ένα τραγούδι ή κάνε «Κοινοποίηση» από την εφαρμογή βίντεο στο Akordio.",
                    color = p.muted, fontSize = TextSizes.body, modifier = Modifier.padding(top = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, color = LocalPalette.current.dim, fontSize = TextSizes.caption, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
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
        Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(Corners.l)).background(p.accentSoft)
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
            Text(if (c.second != null) "Βρέθηκε link στο πρόχειρο" else "Άνοιγμα από το πρόχειρο", color = p.accent, fontSize = TextSizes.body, fontWeight = FontWeight.Bold)
            Text(c.second ?: "Επικόλλησε το link που αντέγραψες", color = p.muted, fontSize = TextSizes.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.minimumInteractiveComponentSize().size(36.dp).clip(CircleShape).clickable { vm.dismissLink(c.first) }, contentAlignment = Alignment.Center) {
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
    Box(Modifier.padding(top = 10.dp).fillMaxWidth().glass(p, RoundedCornerShape(Corners.l)).clickable { vm.openAnalysis() }) {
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
                    color = p.text, fontSize = TextSizes.body, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    when {
                        st.done != null -> "Πάτα για να παίξεις"
                        st.error != null -> "Πάτα για λεπτομέρειες"
                        else -> "${overall(st.step, st.fraction)}% · μπορείς να συνεχίσεις κανονικά"
                    },
                    color = p.muted, fontSize = TextSizes.caption,
                )
            }
            if (st.done != null || st.error != null) {
                Box(Modifier.minimumInteractiveComponentSize().size(36.dp).clip(CircleShape).clickable { vm.dismissAnalysis() }, contentAlignment = Alignment.Center) {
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

// ---------------------------------------------------------------- home: the sections

@Composable
private fun Overview(vm: MainViewModel, onLongPress: (SavedSong) -> Unit, onNewList: () -> Unit) {
    val p = LocalPalette.current
    val haptic = LocalHapticFeedback.current
    val continueSongs = vm.continueSongs()
    val songs = vm.shownInAll()
    val hiddenCount = vm.library.hiddenAll.count { vm.song(it) != null }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
        item(key = "top") {
            Column {
                Row(Modifier.padding(top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Akordio", color = p.text, fontSize = TextSizes.display, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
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
                    Spacer(Modifier.height(8.dp))
                    UpdateBanner(vm)
                }
                ClipboardCard(vm)
                AnalysisCard(vm)
            }
        }

        if (continueSongs.isNotEmpty()) {
            item(key = "continueTitle") { SectionTitle("Συνέχισε") }
            item(key = "continue") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(end = 0.dp)) {
                    items(continueSongs, key = { "c" + it.videoId }) { s ->
                        ContinueCard(s, onClick = { vm.openSaved(s) }, onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress); onLongPress(s)
                        })
                    }
                }
            }
        }

        item(key = "listsTitle") { SectionTitle("Οι λίστες μου") }
        item(key = "lists") { ListTiles(vm, onNewList) }

        item(key = "allTitle") { AllHeader(vm, songs.size) }
        if (vm.sort == SongSort.Key) {
            item(key = "wheel") { KeyWheel(vm) }
        }
        if (songs.isEmpty()) {
            item(key = "empty") {
                Text(
                    when {
                        vm.easyOnly && vm.allSongs.isNotEmpty() -> "Κανένα εύκολο τραγούδι εδώ. Πάτα «Εύκολα» για να δεις όλα."
                        vm.keyPick != null -> "Κανένα τραγούδι σε αυτή την τονικότητα ή σε συγγενική."
                        vm.allSongs.isNotEmpty() -> "Όλα τα τραγούδια σου είναι κρυμμένα."
                        else -> "Γράψε ένα τραγούδι στην αναζήτηση κάτω ή κάνε «Κοινοποίηση» από την εφαρμογή βίντεο στο Akordio."
                    },
                    color = p.muted, fontSize = TextSizes.body, modifier = Modifier.padding(top = 12.dp),
                )
            }
        }
        items(songs, key = { it.videoId }) { s ->
            val kept = vm.isKept(s.videoId)
            Box(Modifier.padding(bottom = ROW_GAP)) {
                SwipeRow(
                    label = if (kept) "Απόκρυψη" else "Διαγραφή",
                    hide = kept,
                    onSwiped = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (kept) vm.hideFromAll(s.videoId) else vm.deleteSong(s.videoId)
                    },
                ) { moving ->
                    SongRow(
                        s.thumbnail, s.title, s.artist, key = s.key, favorite = vm.isFavorite(s.videoId),
                        summary = vm.summary(s), solid = moving,
                        onClick = { vm.openSaved(s) },
                        onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onLongPress(s) },
                    )
                }
            }
        }
        if (hiddenCount > 0) {
            item(key = "hidden") {
                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(Corners.m))
                        .clickable { vm.filter = SongFilter.Hidden }.padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text(if (hiddenCount == 1) "1 κρυμμένο · " else "$hiddenCount κρυμμένα · ", color = p.dim, fontSize = TextSizes.small)
                    Text("Δείξ' τα", color = p.muted, fontSize = TextSizes.small, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String, trailing: @Composable () -> Unit = {}) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = p.text, fontSize = TextSizes.title, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
        trailing()
    }
}

@Composable
private fun ContinueCard(s: SavedSong, onClick: () -> Unit, onLongClick: () -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.width(124.dp).clip(RoundedCornerShape(Corners.l)).combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
        Box(Modifier.size(124.dp).clip(RoundedCornerShape(Corners.l)).background(p.panel2)) {
            if (s.thumbnail != null) AsyncImage(s.thumbnail, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            if (s.key.isNotEmpty()) {
                Text(
                    s.key.replace("#", "♯"), color = Color.White, fontSize = TextSizes.caption, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.align(Alignment.BottomStart).padding(8.dp).clip(RoundedCornerShape(Corners.s))
                        .background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 7.dp, vertical = 3.dp),
                )
            }
        }
        Text(s.title, color = p.text, fontSize = TextSizes.small, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 7.dp))
        Text(s.artist, color = p.muted, fontSize = TextSizes.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Soft colours for the list tiles, one after the other. */
private val TILE_TINTS = listOf(Color(0xFFA78BFA), Color(0xFF34D399), Color(0xFFF59E0B), Color(0xFF60A5FA), Color(0xFFF472B6))

@Composable
private fun ListTiles(vm: MainViewModel, onNewList: () -> Unit) {
    val p = LocalPalette.current
    val favCount = vm.library.favorites.count { vm.song(it) != null }
    // favourites first, then each list, then "+ Νέα λίστα"
    val tiles: List<@Composable (Modifier) -> Unit> = buildList {
        add { m ->
            ListTile(m, "Αγαπημένα", favCount, p.accent, heart = true,
                onOpen = { vm.filter = SongFilter.Favorites }, onPlay = { vm.playFavorites() })
        }
        vm.library.lists.forEachIndexed { i, l ->
            add { m ->
                ListTile(m, l.name, l.videoIds.count { vm.song(it) != null }, TILE_TINTS[i % TILE_TINTS.size],
                    onOpen = { vm.filter = SongFilter.InList(l.id) }, onPlay = { vm.playList(l.id) },
                    list = l, vm = vm, first = i == 0, last = i == vm.library.lists.lastIndex)
            }
        }
        add { m ->
            Box(
                m.height(88.dp).clip(RoundedCornerShape(Corners.xl)).border(1.5.dp, p.line, RoundedCornerShape(Corners.xl)).clickable(onClick = onNewList),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(AppIconName.Plus, p.muted, 18.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("Νέα λίστα", color = p.muted, fontSize = TextSizes.body)
                }
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tiles.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { it(Modifier.weight(1f)) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ListTile(
    modifier: Modifier, name: String, count: Int, tint: Color,
    heart: Boolean = false, onOpen: () -> Unit, onPlay: () -> Unit,
    list: SongList? = null, vm: MainViewModel? = null, first: Boolean = false, last: Boolean = false,
) {
    val p = LocalPalette.current
    val haptic = LocalHapticFeedback.current
    var menu by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    Box(
        modifier.height(88.dp).clip(RoundedCornerShape(Corners.xl))
            .background(tint.copy(alpha = if (p.dark) 0.16f else 0.18f))
            .border(1.dp, glassEdge(p), RoundedCornerShape(Corners.xl))
            .combinedClickable(
                onClick = onOpen,
                onLongClick = if (list == null) null else ({ haptic.performHapticFeedback(HapticFeedbackType.LongPress); menu = true }),
            )
            .padding(14.dp)
    ) {
        Column(Modifier.align(Alignment.TopStart).padding(end = 30.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (heart) {
                    AppIcon(AppIconName.Heart, p.text, 15.dp, filled = true)
                    Spacer(Modifier.width(6.dp))
                }
                Text(name, color = p.text, fontSize = TextSizes.body, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(if (count == 1) "1 τραγούδι" else "$count τραγούδια", color = p.muted, fontSize = TextSizes.caption)
        }
        if (count > 0) {
            Box(
                Modifier.align(Alignment.BottomEnd).size(34.dp).clip(CircleShape).background(p.accent).clickable(onClick = onPlay),
                contentAlignment = Alignment.Center,
            ) { AppIcon(AppIconName.Play, p.onAccent, 15.dp, filled = true) }
        }
        if (list != null && vm != null) {
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                if (!first) DropdownMenuItem(text = { Text("Πιο μπροστά") }, onClick = { menu = false; vm.moveList(list.id, -1) })
                if (!last) DropdownMenuItem(text = { Text("Πιο πίσω") }, onClick = { menu = false; vm.moveList(list.id, 1) })
                DropdownMenuItem(text = { Text("Μετονομασία") }, onClick = { menu = false; rename = true })
                DropdownMenuItem(text = { Text("Διαγραφή λίστας", color = deleteColor(p)) }, onClick = { menu = false; vm.deleteList(list.id) })
            }
            if (rename) {
                NameDialog("Μετονομασία λίστας", initial = list.name, confirm = "Αποθήκευση", onDismiss = { rename = false }) {
                    vm.renameList(list.id, it); rename = false
                }
            }
        }
    }
}

@Composable
private fun AllHeader(vm: MainViewModel, count: Int) {
    val p = LocalPalette.current
    SectionTitle("Όλα τα τραγούδια · $count") {
        Text(
            "Εύκολα", fontSize = TextSizes.caption, fontWeight = FontWeight.Bold,
            color = if (vm.easyOnly) p.onAccent else p.muted,
            modifier = Modifier.clip(RoundedCornerShape(Corners.m))
                .background(if (vm.easyOnly) p.accent else Color.Transparent)
                .border(1.dp, if (vm.easyOnly) p.accent else p.line, RoundedCornerShape(Corners.m))
                .clickable { vm.toggleEasy() }.padding(horizontal = 10.dp, vertical = 5.dp),
        )
        Spacer(Modifier.width(4.dp))
        SortMenu(vm)
    }
}

/** The circle of fifths: how many songs in each key; tap one to see its songs and the keys next to it. */
@Composable
private fun KeyWheel(vm: MainViewModel) {
    val p = LocalPalette.current
    val counts = vm.keyCounts()
    val pick = vm.keyPick
    val size = 292.dp
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(size)) {
            KeyId.circle.forEachIndexed { i, major ->
                val angle = Math.toRadians(i * 30.0 - 90.0)
                val minor = KeyId((major.root + 9) % 12, true)
                listOf(Triple(major, 118f, 42.dp), Triple(minor, 76f, 36.dp)).forEach { (k, r, d) ->
                    val x = size / 2 + (r * cos(angle)).toFloat().dp - d / 2
                    val y = size / 2 + (r * sin(angle)).toFloat().dp - d / 2
                    val n = counts[k] ?: 0
                    val on = k == pick
                    Column(
                        Modifier.offset(x, y).size(d).clip(CircleShape)
                            .background(if (on) p.accent else if (n > 0) p.panel2 else p.panel.copy(alpha = 0.6f))
                            .clickable { vm.keyPick = if (on) null else k },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            k.name.replace("#", "♯"), fontSize = if (k.minor) 11.sp else 13.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                            color = if (on) p.onAccent else if (n > 0) p.text else p.dim,
                        )
                        if (n > 0) Text("$n", fontSize = TextSizes.caption, lineHeight = 9.sp, color = if (on) p.onAccent else p.muted)
                    }
                }
            }
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(pick?.name?.replace("#", "♯") ?: "Όλες", color = p.accent, fontSize = if (pick == null) 18.sp else 28.sp, fontWeight = FontWeight.Black)
                Text(
                    if (pick == null) "πάτα μια τονικότητα" else { val n = counts[pick] ?: 0; if (n == 1) "1 τραγούδι" else "$n τραγούδια" },
                    color = p.muted, fontSize = TextSizes.caption,
                )
            }
        }
        if (pick != null) {
            Text(
                "Σε ${pick.name.replace("#", "♯")} και συγγενικές (${pick.related().joinToString(", ") { it.name.replace("#", "♯") }})",
                color = p.dim, fontSize = TextSizes.caption, modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
            )
        }
    }
}

// ---------------------------------------------------------------- a list on its own page

@Composable
private fun ListPage(vm: MainViewModel, onLongPress: (SavedSong) -> Unit) {
    val p = LocalPalette.current
    val filter = vm.filter
    val list = (filter as? SongFilter.InList)?.let { f -> vm.library.lists.firstOrNull { it.id == f.listId } }
    if (filter is SongFilter.InList && list == null) {
        LaunchedEffect(Unit) { vm.filter = SongFilter.All }
        return
    }
    BackHandler { vm.filter = SongFilter.All }
    val songs = vm.visibleSongs()
    val haptic = LocalHapticFeedback.current
    var menu by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    val title = when (filter) {
        SongFilter.Favorites -> "Αγαπημένα"
        SongFilter.Hidden -> "Κρυμμένα"
        else -> list?.name ?: ""
    }
    val minutes = (songs.sumOf { it.durationSec } / 60.0).roundToInt()

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Row(Modifier.padding(top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.minimumInteractiveComponentSize().size(40.dp).glass(p, CircleShape).clickable { vm.filter = SongFilter.All }, contentAlignment = Alignment.Center) {
                AppIcon(AppIconName.Back, p.text, 20.dp)
            }
            Spacer(Modifier.width(12.dp))
            Text(title, color = p.text, fontSize = TextSizes.headline, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (list != null) {
                Box {
                    Box(Modifier.minimumInteractiveComponentSize().size(40.dp).glass(p, CircleShape).clickable { menu = true }, contentAlignment = Alignment.Center) {
                        AppIcon(AppIconName.More, p.text, 20.dp)
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Μετονομασία") }, onClick = { menu = false; rename = true })
                        DropdownMenuItem(text = { Text("Διαγραφή λίστας", color = deleteColor(p)) }, onClick = { menu = false; vm.deleteList(list.id) })
                    }
                }
            }
        }
        Text(
            if (filter == SongFilter.Hidden) "Δεν φαίνονται στα «Όλα». Υπάρχουν ακόμα στα Αγαπημένα και στις λίστες σου."
            else (if (songs.size == 1) "1 τραγούδι" else "${songs.size} τραγούδια") + if (minutes > 0) " · $minutes λεπτά" else "",
            color = p.muted, fontSize = TextSizes.small,
        )
        if (filter != SongFilter.Hidden && songs.isNotEmpty()) {
            Row(Modifier.padding(top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f).height(48.dp).shadow(6.dp, RoundedCornerShape(24.dp)).accentFill(p, RoundedCornerShape(24.dp))
                        .clickable { if (list != null) vm.playList(list.id) else vm.playFavorites() },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppIcon(AppIconName.Play, p.onAccent, 18.dp, filled = true)
                    Spacer(Modifier.width(8.dp))
                    Text(if (list != null) "Παίξε τη λίστα" else "Παίξε τα αγαπημένα", color = p.onAccent, fontSize = TextSizes.body, fontWeight = FontWeight.ExtraBold)
                }
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier.size(48.dp).glass(p, CircleShape)
                        .clickable { if (list != null) vm.playList(list.id, shuffle = true) else vm.playFavorites(shuffle = true) },
                    contentAlignment = Alignment.Center,
                ) { AppIcon(AppIconName.Shuffle, p.text, 20.dp) }
            }
        }
        if (list != null && songs.size > 1) {
            Text("Σύρε τη λαβή ═ για να αλλάξεις τη σειρά", color = p.dim, fontSize = TextSizes.caption, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
        }
        if (songs.isEmpty()) {
            Text(
                when (filter) {
                    SongFilter.Favorites -> "Πάτα την καρδιά ♡ στην οθόνη ενός τραγουδιού για να μπει εδώ."
                    SongFilter.Hidden -> "Δεν υπάρχουν κρυμμένα τραγούδια."
                    else -> "Η λίστα είναι άδεια. Κράτα πατημένο ένα τραγούδι και διάλεξε «Σε λίστα»."
                },
                color = p.muted, fontSize = TextSizes.body, modifier = Modifier.padding(top = 20.dp),
            )
            return@Column
        }

        val density = LocalDensity.current
        val stepPx = with(density) { (TALL_ROW + ROW_GAP).toPx() }
        var dragId by remember { mutableStateOf<String?>(null) }
        var dragOffset by remember { mutableFloatStateOf(0f) }

        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 90.dp)) {
            items(songs, key = { it.videoId }) { s ->
                val dragging = dragId == s.videoId
                Box(
                    Modifier.padding(bottom = ROW_GAP).zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (dragging) dragOffset else 0f
                            if (dragging) { scaleX = 1.02f; scaleY = 1.02f }
                        }
                        .then(if (dragging) Modifier.shadow(12.dp, RoundedCornerShape(Corners.l)) else Modifier)
                ) {
                    SwipeRow(
                        label = if (filter == SongFilter.Hidden) "Διαγραφή" else "Βγάλε",
                        onSwiped = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            when {
                                list != null -> vm.removeFromList(list.id, s.videoId)
                                filter == SongFilter.Favorites -> vm.removeFromFavorites(s.videoId)
                                else -> vm.deleteSong(s.videoId)
                            }
                        },
                    ) { moving ->
                        SongRow(
                            s.thumbnail, s.title, s.artist, key = s.key, favorite = vm.isFavorite(s.videoId),
                            summary = vm.summary(s), hidden = filter != SongFilter.Hidden && vm.isHidden(s.videoId),
                            solid = moving || dragging,
                            onClick = { vm.openSaved(s) },
                            onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onLongPress(s) },
                            action = if (filter == SongFilter.Hidden) ("Επαναφορά" to { vm.showInAll(s.videoId) }) else null,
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
                                    if (dragOffset > stepPx / 2 && at < ids.lastIndex) {
                                        vm.moveInList(list.id, at, at + 1); dragOffset -= stepPx
                                    } else if (dragOffset < -stepPx / 2 && at > 0) {
                                        vm.moveInList(list.id, at, at - 1); dragOffset += stepPx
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
    if (rename && list != null) {
        NameDialog("Μετονομασία λίστας", initial = list.name, confirm = "Αποθήκευση", onDismiss = { rename = false }) {
            vm.renameList(list.id, it); rename = false
        }
    }
}

// ---------------------------------------------------------------- rows

/**
 * A row that slides to the left: red to delete or take off a list, amber ([hide]) to keep the
 * song out of "Όλα". [content] gets true while the row moves, to draw itself solid.
 */
@Composable
private fun SwipeRow(label: String, hide: Boolean = false, onSwiped: () -> Unit, content: @Composable (Boolean) -> Unit) {
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { v ->
            if (v == SwipeToDismissBoxValue.EndToStart) { onSwiped(); true } else false
        },
        positionalThreshold = { it * 0.35f },
    )
    val showing = state.dismissDirection == SwipeToDismissBoxValue.EndToStart
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            val bg = if (hide) Color(0xFF78350F) else Color(0xFF7F1D1D)
            val fg = if (hide) Color(0xFFFDE68A) else Color(0xFFFECACA)
            Row(
                Modifier.fillMaxSize().clip(RoundedCornerShape(Corners.l))
                    .background(if (showing) bg else Color.Transparent)
                    .padding(horizontal = 22.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showing) {
                    AppIcon(if (hide) AppIconName.Hide else AppIconName.Trash, fg, 18.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(label, color = fg, fontWeight = FontWeight.Bold, fontSize = TextSizes.small)
                }
            }
        },
    ) { content(showing) }
}

@Composable
private fun SongRow(
    thumb: String?, title: String, sub: String,
    key: String? = null, favorite: Boolean = false,
    /** When set, the song's chords show under the title. */
    summary: ChordSummary? = null,
    /** Marks a song kept out of "Όλα". */
    hidden: Boolean = false,
    /** Draw the card solid, while it moves over a coloured background. */
    solid: Boolean = false,
    onClick: () -> Unit, onLongClick: (() -> Unit)? = null,
    /** A text button at the end, such as "Επαναφορά". */
    action: Pair<String, () -> Unit>? = null,
    /** When set, a drag handle is shown at the end, with this gesture. */
    handle: Modifier? = null,
    handleActive: Boolean = false,
) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(Corners.l)
    Row(
        Modifier.fillMaxWidth().height(if (summary != null) TALL_ROW else ROW_HEIGHT)
            .then(if (solid) Modifier.clip(shape).background(p.panel2) else Modifier.glass(p, shape))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = 10.dp, end = if (handle != null) 2.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(Corners.m)).background(p.panel2)) {
            if (thumb != null) AsyncImage(thumb, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = p.text, fontSize = TextSizes.body, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (hidden) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "κρυμμένο", color = Color(0xFFFDE68A), fontSize = TextSizes.caption, fontWeight = FontWeight.Bold, maxLines = 1,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xFF78350F)).padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                }
            }
            if (sub.isNotEmpty()) Text(sub, color = p.muted, fontSize = TextSizes.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (summary != null && summary.count > 0) ChordStrip(summary, key)
        }
        if (favorite) {
            Spacer(Modifier.width(6.dp))
            AppIcon(AppIconName.Heart, p.accent, 15.dp, filled = true)
        }
        if (!key.isNullOrEmpty() && (summary == null || summary.count == 0)) {
            Spacer(Modifier.width(8.dp))
            Text(
                key.replace("#", "♯"), color = p.accent, fontSize = TextSizes.caption, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(Corners.s)).background(p.accentSoft).padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        if (action != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                action.first, color = p.accent, fontSize = TextSizes.small, fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.clip(RoundedCornerShape(Corners.m)).background(p.accentSoft).clickable(onClick = action.second)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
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

/** The key, then the first chords of the song; on the right how many chords and how hard. */
@Composable
private fun ChordStrip(summary: ChordSummary, key: String?) {
    val p = LocalPalette.current
    val chips = (listOfNotNull(key?.takeIf { it.isNotEmpty() }) + summary.first.filter { it != key }).take(5)
    Row(Modifier.fillMaxWidth().padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).horizontalScroll(rememberScrollState(), enabled = false),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            chips.forEachIndexed { i, c ->
                val isKey = i == 0 && key != null && c == key
                Text(
                    c.replace("#", "♯"), fontSize = TextSizes.caption, fontWeight = FontWeight.ExtraBold, maxLines = 1,
                    color = if (isKey) p.accent else p.text,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp))
                        .background(if (isKey) p.accentSoft else p.text.copy(alpha = 0.08f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Text("${summary.count}", color = p.dim, fontSize = TextSizes.caption)
        Spacer(Modifier.width(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            repeat(3) { i ->
                Box(
                    Modifier.size(width = 4.dp, height = 10.dp).clip(RoundedCornerShape(2.dp))
                        .background(if (i < summary.difficulty) p.accent else p.line)
                )
            }
        }
    }
}


@Composable
private fun SortMenu(vm: MainViewModel) {
    val p = LocalPalette.current
    var open by remember { mutableStateOf(false) }
    Box {
        Text(
            vm.sort.label + " ▾", color = p.muted, fontSize = TextSizes.caption,
            modifier = Modifier.clip(RoundedCornerShape(Corners.s)).clickable { open = true }.padding(horizontal = 6.dp, vertical = 6.dp),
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
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(Corners.m)).background(p.panel2)) {
                    if (song.thumbnail != null) AsyncImage(song.thumbnail, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(song.title, color = p.text, fontSize = TextSizes.body, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOf(song.artist, song.key.replace("#", "♯"), "%.0f BPM".format(song.bpm)).filter { it.isNotBlank() }.joinToString(" · "),
                        color = p.muted, fontSize = TextSizes.small, maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                SheetAction(AppIconName.Heart, if (fav) "Αγαπημένο" else "Αγαπημένο", on = fav) { vm.toggleFavorite(song.videoId) }
                SheetAction(AppIconName.Plus, "Σε λίστα") { pickList = true }
                SheetAction(AppIconName.Share, "Μοίρασε") {
                    val text = if (MicSongs.isMic(song)) MicSongs.shareText(song.title, song.chords)
                        else "${song.title}${if (song.artist.isNotBlank()) " – " + song.artist else ""}\nhttps://youtu.be/${song.videoId}"
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
                    onClose()
                }
                SheetAction(AppIconName.Pdf, "PDF") { onClose(); vm.requestPdf(song, 0, 0) }
            }
            Spacer(Modifier.height(10.dp))
            if (!MicSongs.isMic(song)) SheetItem(AppIconName.Refresh, "Ανάλυση ξανά" + if (song.editCount > 0) " (κρατά τις διορθώσεις)" else "") {
                onClose(); vm.reanalyze(song, keepEdits = song.editCount > 0, show = false)
            }
            if (list != null) {
                SheetItem(AppIconName.Close, "Βγάλε από τη λίστα «${list.name}»") { onClose(); vm.removeFromList(list.id, song.videoId) }
            }
            if (vm.isHidden(song.videoId)) {
                SheetItem(AppIconName.Show, "Δείξε ξανά στα «Όλα»") { onClose(); vm.showInAll(song.videoId) }
            } else if (vm.isKept(song.videoId)) {
                SheetItem(AppIconName.Hide, "Κρύψε από τα «Όλα»", note = "μένει σε ♥ και λίστες") { onClose(); vm.hideFromAll(song.videoId) }
            }
            SheetItem(AppIconName.Trash, "Διαγραφή από το κινητό", color = deleteColor(p)) { onClose(); vm.deleteSong(song.videoId) }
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
        Modifier.width(76.dp).clip(RoundedCornerShape(Corners.m)).clickable(onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(54.dp).clip(RoundedCornerShape(Corners.l)).background(if (on) p.accentSoft else p.panel2),
            contentAlignment = Alignment.Center,
        ) { AppIcon(icon, if (on) p.accent else p.text, 22.dp, filled = on) }
        Spacer(Modifier.height(6.dp))
        Text(label, color = p.muted, fontSize = TextSizes.caption, textAlign = TextAlign.Center, maxLines = 1)
    }
}

@Composable
private fun SheetItem(icon: AppIconName, text: String, color: Color = LocalPalette.current.text, note: String? = null, onClick: () -> Unit) {
    val p = LocalPalette.current
    Column {
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(icon, color, 20.dp)
            Spacer(Modifier.width(14.dp))
            Text(text, color = color, fontSize = TextSizes.body, modifier = Modifier.weight(1f, fill = false))
            if (note != null) {
                Spacer(Modifier.width(8.dp))
                Text(
                    note, color = p.muted, fontSize = TextSizes.caption, maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(p.panel2).padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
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
                        l.name, color = p.text, fontSize = TextSizes.body,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.s)).clickable { onPick(l.id) }.padding(vertical = 12.dp, horizontal = 4.dp),
                    )
                }
                Text(
                    "+ Νέα λίστα", color = p.accent, fontSize = TextSizes.body, fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.s)).clickable { creating = true }.padding(vertical = 12.dp, horizontal = 4.dp),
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

private fun deleteColor(p: Palette): Color = p.danger

fun formatTime(sec: Float): String {
    val s = sec.toInt().coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}
