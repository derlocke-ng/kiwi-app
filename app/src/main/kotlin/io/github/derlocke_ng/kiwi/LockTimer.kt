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
 * Kiwi out of sight for [AFTER_MS] is locked then, whether or not somebody comes back to it: its key does not wait in
 * memory for that. A plain timer while the phone is awake, and an alarm for a phone that sleeps or put Kiwi to rest (it may
 * come some minutes late). Coming back asks the same question once more (MainActivity), so a late one opens nothing.
 */
object LockTimer {
    const val AFTER_MS = 5 * 60 * 1000L
    private val hand = Handler(Looper.getMainLooper())

    fun start(context: Context, ms: Long) {
        stop(context)
        hand.postAtTime({ now(context) }, TOKEN, SystemClock.uptimeMillis() + ms)
        context.getSystemService(AlarmManager::class.java)
            ?.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + ms, alarm(context))
    }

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
