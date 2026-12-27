package io.github.bmpapad81.akordio

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.bmpapad81.akordio.ui.AUTHOR
import io.github.bmpapad81.akordio.ui.AkordioTheme
import io.github.bmpapad81.akordio.ui.AnalysisScreen
import io.github.bmpapad81.akordio.ui.BottomBar
import io.github.bmpapad81.akordio.ui.HomeScreen
import io.github.bmpapad81.akordio.ui.glowBackground
import io.github.bmpapad81.akordio.ui.LocalPalette
import io.github.bmpapad81.akordio.ui.PdfDialogs
import io.github.bmpapad81.akordio.ui.PdfPreviewScreen
import io.github.bmpapad81.akordio.ui.PlayerScreen
import io.github.bmpapad81.akordio.ui.SettingsScreen
import io.github.bmpapad81.akordio.ui.SplashScreen
import io.github.bmpapad81.akordio.ui.ToolsScreen
import io.github.bmpapad81.akordio.ui.UpdateDialogs
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        vm.checkForUpdates()
        vm.checkBackupReminder()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        val firstStart = savedInstanceState == null
        if (firstStart) {
            if (Build.VERSION.SDK_INT >= 33 && !Notify.allowed(this) &&
                getSharedPreferences("settings", MODE_PRIVATE).getBoolean("askedNotifications", false).not()
            ) {
                getSharedPreferences("settings", MODE_PRIVATE).edit().putBoolean("askedNotifications", true).apply()
                askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                vm.checkForUpdates()
                vm.checkBackupReminder()
            }
        }
        // no start screen when the app opens from "Κοινοποίηση" of another app
        val shared = intent?.action == Intent.ACTION_SEND
        setContent {
            AkordioTheme(vm.settings) {
                val p = LocalPalette.current
                var splash by remember { mutableStateOf(firstStart && !shared) }
                LaunchedEffect(Unit) { delay(1200); splash = false }
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(p.bg)
                        .safeDrawingPadding()
                ) {
                    when (val s = vm.screen) {
                        Screen.Home -> Column(Modifier.fillMaxSize().glowBackground(p)) {
                            Box(Modifier.weight(1f)) {
                                when (vm.tab) {
                                    Tab.Home -> HomeScreen(vm)
                                    Tab.Tools -> ToolsScreen(vm)
                                    Tab.Settings -> SettingsScreen(vm)
                                }
                            }
                            // back from another tab goes to Τραγούδια first
                            BackHandler(enabled = vm.tab != Tab.Home) { vm.tab = Tab.Home }
                            // the search on Τραγούδια takes the place of the bar while it is open
                            if (!(vm.tab == Tab.Home && vm.searchOpen)) BottomBar(vm.tab) { vm.tab = it }
                        }
                        is Screen.Analyzing -> {
                            BackHandler { vm.back() }
                            AnalysisScreen(vm, s.item)
                        }
                        is Screen.Player -> {
                            BackHandler { vm.back() }
                            val id = s.song.videoId
                            val covered = vm.preview != null || vm.settingsOverlay
                            // a new player for each song, so the next song of a list loads its own video
                            key(id) {
                                PlayerScreen(
                                    s.song,
                                    onBack = vm::back,
                                    onReanalyze = { keep, method -> vm.reanalyze(s.song, keep, method) },
                                    isFavorite = vm.isFavorite(id),
                                    onToggleFavorite = { vm.toggleFavorite(id) },
                                    lists = vm.library.lists,
                                    onAddToList = { vm.addToList(it, id) },
                                    onCreateListAndAdd = { vm.createList(it, id) },
                                    onExportPdf = { t, c -> vm.requestPdf(s.song, t, c) },
                                    onSaveChords = { vm.saveChords(s.song, it) },
                                    onResetEdits = { vm.resetEdits(s.song) },
                                    settings = vm.settings,
                                    onSettings = vm::updateSettings,
                                    onOpenAllSettings = { vm.settingsOverlay = true },
                                    keepScreenOn = vm.settings.keepScreenOn && !covered,
                                    autoPlay = vm.autoPlay,
                                    onEnded = vm::songEnded,
                                    upNext = vm.upNext,
                                    countdown = vm.countdown,
                                    onNextNow = vm::playNext,
                                    onNextOther = vm::otherNext,
                                    onCancelCountdown = vm::cancelCountdown,
                                    queue = vm.queueName?.takeIf { vm.playingList }?.let { name ->
                                        io.github.bmpapad81.akordio.ui.PlayQueue(
                                            name, vm.queuePos, vm.queue.indices.mapNotNull { vm.songAt(it) },
                                            onJump = vm::jumpTo, onShuffle = vm::shuffleRest,
                                        )
                                    },
                                    onPrev = if (vm.hasPrev) vm::prevSong else null,
                                    onNext = if (vm.hasNextInQueue || vm.upNext != null) vm::nextSong else null,
                                    nextMissing = vm.nextMissing,
                                    related = vm.related,
                                    onPickNext = vm::pickNext,
                                    onRetryNext = vm::retryNext,
                                )
                            }
                            if (vm.settingsOverlay) {
                                BackHandler { vm.settingsOverlay = false }
                                Box(
                                    Modifier.fillMaxSize().background(p.bg)
                                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                                ) { SettingsScreen(vm, onBack = { vm.settingsOverlay = false }) }
                            }
                        }
                    }
                    // the chord sheet opens from the song screen or from a song's sheet on Τραγούδια
                    PdfDialogs(vm)
                    vm.preview?.let { pv ->
                        BackHandler { vm.closePreview() }
                        PdfPreviewScreen(vm, pv)
                    }
                    UpdateDialogs(vm)
                    if (splash) {
                        Box(
                            Modifier.fillMaxSize()
                                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { splash = false }
                        ) { SplashScreen(vm.versionName) }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        when (intent?.getStringExtra(Notify.EXTRA_OPEN)) {
            Notify.OPEN_UPDATE -> {
                vm.updateDialog = true
                if (vm.update == null) vm.checkForUpdates(manual = true)
            }
            Notify.OPEN_BACKUP -> { vm.tab = Tab.Settings }
            Notify.OPEN_ANALYSIS -> vm.openAnalysis()
        }
        // "Share" from the YouTube app straight into Akordio
        if (intent?.action != Intent.ACTION_SEND) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
        vm.openShared(text)
    }
}
