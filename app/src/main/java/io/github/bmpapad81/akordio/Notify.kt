package io.github.bmpapad81.akordio

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** Phone notifications: a new version, and the monthly backup reminder. */
object Notify {
    const val EXTRA_OPEN = "akordio.open"
    const val OPEN_UPDATE = "update"
    const val OPEN_BACKUP = "backup"
    const val OPEN_ANALYSIS = "analysis"
    private const val CHANNEL = "akordio"

    fun allowed(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun channel(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Ενημερώσεις και υπενθυμίσεις", NotificationManager.IMPORTANCE_DEFAULT))
        }
    }

    private fun show(context: Context, id: Int, title: String, text: String, open: String) {
        if (!allowed(context)) return
        channel(context)
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(EXTRA_OPEN, open)
        val pi = PendingIntent.getActivity(context, id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_note)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, n)
        } catch (_: SecurityException) {
        }
    }

    fun update(context: Context, version: String) =
        show(context, 1, "Νέα έκδοση $version", "Πάτησε για να δεις τι άλλαξε και να ενημερώσεις.", OPEN_UPDATE)

    fun backup(context: Context) =
        show(context, 2, "Αντίγραφο ασφαλείας", "Έχει περάσει ένας μήνας. Κάνε ένα νέο αντίγραφο των τραγουδιών και των λιστών σου.", OPEN_BACKUP)
}
