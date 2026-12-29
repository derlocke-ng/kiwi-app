package io.github.derlocke_ng.kiwi

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import io.github.derlocke_ng.kiwi.ui.sizeWords

/**
 * A big download under way (a board's image, install media: gigabytes): a foreground service with its progress in a
 * notification, so Android keeps Kiwi alive while the screen is off or another app is in front. The download itself is
 * Kiwi's own (`SessionViewModel.fetchInto`): this only keeps it running and shows how far it is, with Stop.
 */
class FetchService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            stopAsked = true
            // (a note left over from a download that ended: nothing else would end this)
            if (over) stopSelf()
            return START_NOT_STICKY
        }
        val note = note(this, intent?.getStringExtra(FILE).orEmpty(), 0, intent?.getLongExtra(TOTAL, 0) ?: 0)
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else startForeground(ID, note)
        } catch (e: RuntimeException) {
            // (Android may refuse it, once the six hours of the day are used up: then the download goes on while Kiwi is on the
            // screen, as before. A service that was asked for has to come to the front once all the same, or Android ends Kiwi)
            if (Build.VERSION.SDK_INT >= 34) runCatching { startForeground(ID, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE) }
            stopSelf()
        }
        begun = true
        // the download ended before Android came to start this
        if (over) stopSelf()
        return START_NOT_STICKY
    }

    // Android 15 gives a data sync six hours a day: then it is stopped, and the download goes on where it stopped
    override fun onTimeout(startId: Int, fgsType: Int) {
        stopAsked = true
        stopSelf()
    }

    companion object {
        private const val ID = 7301
        private const val CHANNEL = "downloads"
        private const val FILE = "file"
        private const val TOTAL = "total"
        private const val STOP = "io.github.derlocke_ng.kiwi.STOP_FETCH"

        /** Stop from the notification: the download looks at it between its pieces. */
        @Volatile
        var stopAsked = false

        /** Whether the service came up for this download, and whether the download is over: one ended before the other began. */
        @Volatile
        private var begun = false

        @Volatile
        private var over = true

        private fun note(context: Context, file: String, done: Long, total: Long): Notification {
            val notes = context.getSystemService(NotificationManager::class.java)
            notes.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.fetch_channel), NotificationManager.IMPORTANCE_LOW))
            val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
            val stop = PendingIntent.getService(context, 1, Intent(context, FetchService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
            val percent = if (total > 0) (done * 100 / total).toInt().coerceIn(0, 100) else 0
            return Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle(context.getString(R.string.fetch_running, file))
                .setContentText(if (total > 0) context.getString(R.string.fetch_how_far, sizeWords(done), sizeWords(total)) else "")
                .setProgress(100, percent, total <= 0)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(open)
                .addAction(Notification.Action.Builder(null, context.getString(R.string.media_stop), stop).build())
                .build()
        }

        /** The download begins: kept alive from now on. */
        fun begin(context: Context, file: String, total: Long) {
            stopAsked = false
            begun = false
            over = false
            runCatching {
                context.startForegroundService(Intent(context, FetchService::class.java).putExtra(FILE, file).putExtra(TOTAL, total))
            }
        }

        /** How far it is: the notification only, never the service started again (Android forbids that from behind). */
        fun progress(context: Context, file: String, done: Long, total: Long) {
            runCatching { context.getSystemService(NotificationManager::class.java).notify(ID, note(context, file, done, total)) }
        }

        fun end(context: Context) {
            over = true
            // (stopped before it came to the front, Android would end Kiwi: it then stops itself as it comes up)
            if (begun) runCatching { context.stopService(Intent(context, FetchService::class.java)) }
            runCatching { context.getSystemService(NotificationManager::class.java).cancel(ID) }
        }

    }
}
