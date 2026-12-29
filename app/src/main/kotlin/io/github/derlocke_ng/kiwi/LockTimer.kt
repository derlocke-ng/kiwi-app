package io.github.derlocke_ng.kiwi

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/**
 * Kiwi out of sight for as long as its owner set ([minutes], five at first) is locked then, whether or not somebody comes back to it: its key does not wait in
 * memory for that. A plain timer where Kiwi still runs; and an alarm, as Android freezes what is out of sight within
 * seconds, its timers too (seen on Android 16, 27 Dec 2026). Coming back asks the same question once more (MainActivity),
 * so a late one opens nothing.
 */
object LockTimer {
    const val AFTER_MS = 5 * 60 * 1000L

    /** The owner's setting, in minutes out of sight: 0 as the phone's screen locks, below 0 never (only [now] and the end of Kiwi). */
    fun minutes(context: Context): Int = prefs(context).getInt("minutes", (AFTER_MS / 60_000).toInt())

    fun setMinutes(context: Context, minutes: Int) = prefs(context).edit().putInt("minutes", minutes).apply()

    private fun prefs(context: Context) = context.getSharedPreferences("auto-lock", Context.MODE_PRIVATE)
    private val hand by lazy { Handler(Looper.getMainLooper()) }

    fun start(context: Context, ms: Long) {
        stop(context)
        hand.postAtTime({ now(context) }, TOKEN, SystemClock.uptimeMillis() + ms)
        context.getSystemService(AlarmManager::class.java)
            ?.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + early(ms), alarm(context))
    }

    /**
     * When to set the alarm that is to come within [ms]: Android lets one that is not exact come late by three quarters of
     * the time it was set for. One that comes early finds time left, and is set anew for the rest.
     */
    internal fun early(ms: Long): Long = (ms * 4 / 7).coerceAtLeast(5_000L)

    fun stop(context: Context) {
        hand.removeCallbacksAndMessages(TOKEN)
        context.getSystemService(AlarmManager::class.java)?.cancel(alarm(context))
    }

    internal fun now(context: Context) {
        (context.applicationContext as? KiwiApplication)?.lockAway?.invoke()
    }

    private fun alarm(context: Context): PendingIntent =
        PendingIntent.getBroadcast(context, 0, Intent(context, LockReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private val TOKEN = Any()
}

/** The alarm of [LockTimer]. Where Android started Kiwi anew for it, there is no session and nothing to lock. */
class LockReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = LockTimer.now(context)
}
