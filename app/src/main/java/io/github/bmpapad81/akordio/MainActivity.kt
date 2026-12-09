package io.github.bmpapad81.akordio

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.Modifier
import io.github.bmpapad81.akordio.ui.AkordioTheme
import io.github.bmpapad81.akordio.ui.AnalysisScreen
import io.github.bmpapad81.akordio.ui.HomeScreen
import io.github.bmpapad81.akordio.ui.LocalPalette
import io.github.bmpapad81.akordio.ui.PlayerScreen
import io.github.bmpapad81.akordio.ui.LibraryScreen
import io.github.bmpapad81.akordio.ui.ListDetailScreen
import io.github.bmpapad81.akordio.ui.ToolsScreen
import io.github.bmpapad81.akordio.ui.BottomBar
import io.github.bmpapad81.akordio.data.ChordSheetPdf
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.LaunchedEffect
import io.github.bmpapad81.akordio.ui.PdfDialogs

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleShare(intent)
        setContent {
            AkordioTheme {
                val p = LocalPalette.current
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(p.bg)
                        .safeDrawingPadding()
                ) {
                    when (val s = vm.screen) {
                        Screen.Home -> Column(Modifier.fillMaxSize()) {
                            Box(Modifier.weight(1f)) {
                                when (vm.tab) {
                                    Tab.Home -> HomeScreen(vm)
                                    Tab.Library -> LibraryScreen(vm)
                                    Tab.Tools -> ToolsScreen()
                                }
                            }
                            BottomBar(vm.tab) { vm.tab = it }
                        }
                        is Screen.ListDetail -> {
                            BackHandler { vm.back() }
                            ListDetailScreen(vm, s.listId)
                        }
                        is Screen.Analyzing -> {
                            BackHandler { vm.back() }
                            AnalysisScreen(vm, s.item)
                        }
                        is Screen.Player -> {
                            BackHandler { vm.back() }
                            val id = s.song.videoId
                            PlayerScreen(
                                s.song,
                                onBack = vm::back,
                                onReanalyze = { vm.reanalyze(s.song) },
                                isFavorite = vm.isFavorite(id),
                                onToggleFavorite = { vm.toggleFavorite(id) },
                                lists = vm.library.lists,
                                onAddToList = { vm.addToList(it, id) },
                                onCreateListAndAdd = { vm.createList(it, id) },
                                onExportPdf = { t -> vm.requestPdf(s.song, t) },
                                onExportPdfOwnLyrics = { t -> vm.pastePdf(s.song, t) },
                            )
                            PdfDialogs(vm)
                            val pdf = vm.pdf
                            LaunchedEffect(pdf) {
                                if (pdf is PdfState.Ready) {
                                    vm.pdfDone()
                                    ChordSheetPdf.share(this@MainActivity, pdf.song, pdf.transpose, pdf.lyrics)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    /** "Share" from the YouTube app straight into Akordio. */
    private fun handleShare(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
        val link = Regex("https?://\\S+").find(text)?.value ?: return
        vm.openLink(link)
    }
}
