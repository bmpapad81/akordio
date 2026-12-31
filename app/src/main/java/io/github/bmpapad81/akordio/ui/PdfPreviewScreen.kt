package io.github.bmpapad81.akordio.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.bmpapad81.akordio.MainViewModel
import io.github.bmpapad81.akordio.PdfPreview
import io.github.bmpapad81.akordio.data.ChordSheetPdf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/** Shows the chord sheet before it is saved, printed or shared. */
@Composable
fun PdfPreviewScreen(vm: MainViewModel, pv: PdfPreview) {
    val p = LocalPalette.current
    val context = LocalContext.current
    var file by remember { mutableStateOf<File?>(null) }
    var pages by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var busy by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var pasteOpen by remember { mutableStateOf(false) }

    LaunchedEffect(pv) {
        busy = true
        error = null
        try {
            val (f, bmps) = withContext(Dispatchers.IO) {
                val f = ChordSheetPdf.create(context, pv.song, pv.transpose, pv.capo, pv.lyrics, pv.options)
                f to render(f)
            }
            file = f
            pages = bmps
        } catch (e: Exception) {
            error = "Δεν έγινε το PDF: ${e.message ?: e.javaClass.simpleName}"
        }
        busy = false
    }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val f = file
        if (uri != null && f != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out -> f.inputStream().use { it.copyTo(out) } }
            }.onSuccess { Toast.makeText(context, "Αποθηκεύτηκε", Toast.LENGTH_SHORT).show() }
                .onFailure { Toast.makeText(context, "Δεν αποθηκεύτηκε", Toast.LENGTH_SHORT).show() }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(p.bg)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // top bar
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clip(RoundedCornerShape(Corners.xl)).clickable { vm.closePreview() }.padding(8.dp)) { AppIcon(AppIconName.Back, p.text) }
            Column(Modifier.weight(1f)) {
                Text("Προεπισκόπηση", color = p.text, fontSize = TextSizes.title, fontWeight = FontWeight.Bold)
                val t = pv.transpose
                Text(
                    pv.song.title + (if (t != 0) " · τόνος ${if (t > 0) "+" else ""}$t" else "") + (if (pv.capo > 0) " · capo ${pv.capo}" else ""),
                    color = p.muted, fontSize = TextSizes.caption, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        // what to show
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Δείξε", color = p.muted, fontSize = TextSizes.caption, modifier = Modifier.width(40.dp))
            val o = pv.options
            val hasLyrics = pv.lyrics != null
            PdfOption("Στίχοι", o.lyrics && hasLyrics, enabled = hasLyrics) {
                // keep at least one of lyrics / bars
                vm.setPreviewOptions { it.copy(lyrics = !it.lyrics, bars = if (it.lyrics) true else it.bars) }
            }
            PdfOption("Διαγράμματα", o.diagrams) { vm.setPreviewOptions { it.copy(diagrams = !it.diagrams) } }
            val barsOn = o.bars || (!(o.lyrics && hasLyrics) && !o.tab && !o.staff)
            PdfOption("Μπάρες", barsOn) { vm.setPreviewOptions { it.copy(bars = !barsOn) } }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Νότες", color = p.muted, fontSize = TextSizes.caption, modifier = Modifier.width(40.dp))
            val o = pv.options
            PdfOption("Ταμπλατούρα", o.tab) { vm.setPreviewOptions { it.copy(tab = !it.tab) } }
            PdfOption("Πλήκτρα", o.staff) { vm.setPreviewOptions { it.copy(staff = !it.staff) } }
        }
        // the pages
        Box(
            Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(Corners.m)).background(p.panel2),
            contentAlignment = Alignment.Center,
        ) {
            when {
                error != null -> Text(error!!, color = p.muted, modifier = Modifier.padding(20.dp))
                pages.isEmpty() -> CircularProgressIndicator(color = p.accent)
                else -> {
                    val pager = rememberPagerState { pages.size }
                    HorizontalPager(pager, Modifier.fillMaxSize()) { i -> ZoomPage(pages[i]) }
                    Text(
                        "Σελίδα ${pager.currentPage + 1} / ${pages.size} · τσίμπημα ή διπλό πάτημα για ζουμ",
                        color = p.muted, fontSize = TextSizes.caption,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp),
                    )
                    if (busy) CircularProgressIndicator(color = p.accent, modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).size(20.dp), strokeWidth = 2.dp)
                }
            }
        }
        // lyrics source
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                pv.lyrics?.let { "Στίχοι: ${it.source}" } ?: "Χωρίς στίχους",
                color = p.muted, fontSize = TextSizes.caption, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (pv.lyrics != null) "Άλλαξε στίχους" else "Πρόσθεσε στίχους",
                color = p.accent, fontSize = TextSizes.small, fontWeight = FontWeight.Medium,
                modifier = Modifier.clickable { pasteOpen = true }.padding(6.dp),
            )
        }
        // actions
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val ready = file != null && !busy
            Action("⤓", "Αποθήκευση", false, ready, Modifier.weight(1f)) { save.launch(ChordSheetPdf.fileName(pv.song)) }
            Action("⎙", "Εκτύπωση", false, ready, Modifier.weight(1f)) { file?.let { print(context, it, pv.song.title) } }
            Action("", "Κοινοποίηση", true, ready, Modifier.weight(1f)) {
                file?.let { context.startActivity(ChordSheetPdf.shareIntent(context, it, pv.song.title)) }
            }
        }
    }
    if (pasteOpen) PasteDialog(onDismiss = { pasteOpen = false }, onDone = { pasteOpen = false; vm.replaceLyrics(it) })
}

@Composable
private fun PdfOption(label: String, on: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(Corners.l))
            .background(if (on) p.accent else p.panel)
            .border(1.dp, if (on) p.accent else p.line, RoundedCornerShape(Corners.l))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            (if (on) "✓ " else "") + label,
            color = when { on -> p.onAccent; enabled -> p.text; else -> p.dim },
            fontSize = TextSizes.small, fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun Action(glyph: String, label: String, primary: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    val fg = if (primary) p.onAccent else p.text
    Column(
        modifier
            .height(56.dp)
            .clip(RoundedCornerShape(Corners.m))
            .background(if (primary) p.accent else p.panel)
            .border(1.dp, if (primary) p.accent else p.line, RoundedCornerShape(Corners.m))
            .clickable(enabled = enabled, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (glyph.isEmpty()) Icon(Icons.Filled.Share, null, tint = fg, modifier = Modifier.size(18.dp))
        else Text(glyph, color = fg, fontSize = TextSizes.title)
        Spacer(Modifier.height(2.dp))
        Text(label, color = fg, fontSize = TextSizes.caption, fontWeight = FontWeight.Medium)
    }
}

/** One page; pinch or double-tap to zoom, drag to move when zoomed. */
@Composable
private fun ZoomPage(bmp: Bitmap) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    fun clamp(o: Offset): Offset {
        val mx = size.width * (scale - 1f) / 2f
        val my = size.height * (scale - 1f) / 2f
        return Offset(o.x.coerceIn(-mx, mx), o.y.coerceIn(-my, my))
    }
    val state = rememberTransformableState { zoom, pan, _ ->
        scale = (scale * zoom).coerceIn(1f, 4f)
        offset = if (scale <= 1f) Offset.Zero else clamp(offset + pan * scale)
    }
    Image(
        bitmap = remember(bmp) { bmp.asImageBitmap() },
        contentDescription = "Σελίδα του PDF",
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .fillMaxSize()
            .padding(10.dp)
            .onSizeChanged { size = it }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = {
                    if (scale > 1f) { scale = 1f; offset = Offset.Zero } else scale = 2.5f
                })
            }
            .transformable(state, canPan = { scale > 1f })
            .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y),
    )
}

private fun render(file: File): List<Bitmap> {
    val out = ArrayList<Bitmap>()
    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
        PdfRenderer(fd).use { r ->
            for (i in 0 until r.pageCount) {
                r.openPage(i).use { page ->
                    val w = 1240
                    val h = (w.toFloat() * page.height / page.width).toInt()
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    out.add(bmp)
                }
            }
        }
    }
    return out
}

private fun print(context: Context, file: File, title: String) {
    val pm = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
    val adapter = object : PrintDocumentAdapter() {
        override fun onLayout(
            oldAttributes: PrintAttributes?, newAttributes: PrintAttributes, cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback, extras: Bundle?,
        ) {
            if (cancellationSignal?.isCanceled == true) { callback.onLayoutCancelled(); return }
            callback.onLayoutFinished(
                PrintDocumentInfo.Builder(file.name).setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).build(), true,
            )
        }

        override fun onWrite(
            pages: Array<out PageRange>?, destination: ParcelFileDescriptor, cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback,
        ) {
            try {
                FileInputStream(file).use { i -> FileOutputStream(destination.fileDescriptor).use { o -> i.copyTo(o) } }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                callback.onWriteFailed(e.message)
            }
        }
    }
    pm.print(title.ifBlank { "Akordio" }, adapter, null)
}
