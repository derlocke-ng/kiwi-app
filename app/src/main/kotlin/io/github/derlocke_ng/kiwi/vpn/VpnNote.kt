package io.github.derlocke_ng.kiwi.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import io.github.derlocke_ng.kiwi.MainActivity
import io.github.derlocke_ng.kiwi.R

/**
 * The VPN is to be on, and Android no longer lets Kiwi be the phone's VPN: only its owner can allow it again, so it is told
 * with Kiwi closed too. The first Android 14 forgets that yes at every start of the phone, whichever app had it (emulator,
 * 27 Dec 2026), and another VPN app takes it over: the VPN stayed off and nothing said so. Told once, until it is up again:
 * who uses another VPN on purpose is left alone.
 */
internal object VpnNote {
    private const val CHANNEL = "vpn"
    private const val TAG = "vpn-off"
    private const val TOLD = "not_allowed_told"

    private fun prefs(context: Context) = context.getSharedPreferences("vpn", Context.MODE_PRIVATE)

    fun notAllowed(context: Context) {
        if (prefs(context).getBoolean(TOLD, false)) return
        val notes = context.getSystemService(NotificationManager::class.java) ?: return
        notes.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.vpn), NotificationManager.IMPORTANCE_DEFAULT))
        // not to be shown (Kiwi may not, yet): not told either, the next start tries again
        if (!notes.areNotificationsEnabled()) return
        val open = Intent(context, MainActivity::class.java).putExtra(MainActivity.OPEN, MainActivity.OPEN_VPN).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val tap = PendingIntent.getActivity(context, TAG.hashCode(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val note = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(context.getString(R.string.vpn_note_off))
            .setContentText(context.getString(R.string.vpn_note_ask))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_STATUS)
            .build()
        runCatching { notes.notify(TAG, 1, note) }.onSuccess { prefs(context).edit().putBoolean(TOLD, true).apply() }
    }

    /** The VPN is up: what was told is over. */
    fun up(context: Context) {
        if (!prefs(context).getBoolean(TOLD, false)) return
        prefs(context).edit().remove(TOLD).apply()
        runCatching { context.getSystemService(NotificationManager::class.java)?.cancel(TAG, 1) }
    }
}
