package io.github.bmpapad81.akordio

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.bmpapad81.akordio.data.SavedSong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * The analysis that is running, kept by the app and not by a screen: it goes on when the user
 * leaves the app with "back", and the screen that opens next picks it up.
 */
object AnalysisRunner {
    val state = MutableStateFlow(AnalysisState())
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    var job: Job? = null

    /** Set by the screen that is open now: what to do with a finished song, and with "Ακύρωση". */
    var onDone: ((SavedSong) -> Unit)? = null
    var onCancel: (() -> Unit)? = null

    fun cancel() {
        val live = onCancel
        if (live != null) live() else {
            job?.cancel()
            job = null
            state.value = AnalysisState()
        }
    }
}

/**
 * Keeps the phone from closing the app while a song is analysed, with a notification that shows
 * how far it is and a button to stop it. When it ends, a notification says the song is ready.
 */
class AnalysisService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var watching: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) {
            AnalysisRunner.cancel()
            stop()
            return START_NOT_STICKY
        }
        channel(this)
        val first = progress(this, AnalysisRunner.state.value)
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID, first, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            else startForeground(ID, first)
        } catch (_: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (watching == null) watching = scope.launch {
            var lastPercent = -1
            AnalysisRunner.state.collect { st ->
                when {
                    st.done != null -> { stop(); ready(this@AnalysisService, st.done.title, true) }
                    st.error != null -> { stop(); ready(this@AnalysisService, st.title, false) }
                    st.item == null -> stop()
                    else -> {
                        val percent = (overall(st) * 100).toInt()
                        if (percent != lastPercent) {
                            lastPercent = percent
                            show(this@AnalysisService, ID, progress(this@AnalysisService, st))
                        }
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun stop() {
        watching?.cancel()
        watching = null
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else @Suppress("DEPRECATION") stopForeground(true)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "akordio-analysis"
        private const val ID = 3
        private const val ID_READY = 4
        private const val ACTION_CANCEL = "akordio.analysis.cancel"

        /** Starts the service for the analysis that has just begun. */
        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, AnalysisService::class.java))
            } catch (_: Exception) {
                // the phone refused (e.g. the app is not on screen): the analysis still runs while it can
            }
        }

        private fun channel(context: Context) {
            if (Build.VERSION.SDK_INT >= 26) {
                val nm = context.getSystemService(NotificationManager::class.java)
                nm.createNotificationChannel(NotificationChannel(CHANNEL, "Ανάλυση τραγουδιών", NotificationManager.IMPORTANCE_LOW))
            }
        }

        /** 0..1 over the four steps of the analysis screen. */
        private fun overall(st: AnalysisState): Float = ((st.step.coerceIn(0, 3) + st.fraction.coerceIn(0f, 1f)) / 4f)

        private fun openApp(context: Context): PendingIntent {
            val intent = Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(Notify.EXTRA_OPEN, Notify.OPEN_ANALYSIS)
            return PendingIntent.getActivity(context, 30, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }

        private fun progress(context: Context, st: AnalysisState) =
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_note)
                .setContentTitle("Ανάλυση: " + st.title.ifEmpty { "τραγούδι" })
                .setContentText(
                    when (st.step) {
                        0 -> "Ανάγνωση ήχου από το YouTube"
                        1 -> "Εύρεση ρυθμού"
                        2 -> "Αναγνώριση συγχορδιών"
                        else -> "Τονικότητα"
                    }
                )
                .setProgress(100, (overall(st) * 100).toInt(), false)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(openApp(context))
                .addAction(
                    0, "Ακύρωση",
                    PendingIntent.getService(
                        context, 31, Intent(context, AnalysisService::class.java).setAction(ACTION_CANCEL),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    ),
                )
                .build()

        private fun show(context: Context, id: Int, n: android.app.Notification) {
            if (!Notify.allowed(context)) return
            try {
                NotificationManagerCompat.from(context).notify(id, n)
            } catch (_: SecurityException) {
            }
        }

        private fun ready(context: Context, title: String, ok: Boolean) {
            channel(context)
            show(
                context, ID_READY,
                NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_stat_note)
                    .setContentTitle(if (ok) "Έτοιμο: $title" else "Η ανάλυση σταμάτησε")
                    .setContentText(if (ok) "Πάτησε για να δεις τις συγχορδίες." else "$title · πάτησε για να δοκιμάσεις ξανά.")
                    .setContentIntent(openApp(context))
                    .setAutoCancel(true)
                    .build(),
            )
        }
    }
}
