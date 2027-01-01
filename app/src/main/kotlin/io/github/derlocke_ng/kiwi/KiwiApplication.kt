package io.github.derlocke_ng.kiwi

import android.app.Application
import android.os.Build
import android.os.SystemClock
import io.github.derlocke_ng.kiwi.core.PhoneClock
import io.github.derlocke_ng.kiwi.vpn.Engine
import io.github.derlocke_ng.kiwi.vpn.KiwiVpn

/** Holds what outlives every screen: the phone's VPN. */
class KiwiApplication : Application() {
    lateinit var vpn: KiwiVpn
        private set

    /** The session's lock, where there is a session: called when Kiwi was out of sight for long enough ([LockTimer]). */
    var lockAway: (() -> Unit)? = null

    /** The phone's screen went off: for a Kiwi that locks at once. */
    var screenOff: (() -> Unit)? = null

    override fun onCreate() {
        super.onCreate()
        // a test build says what reads or writes storage on the screen's thread (the emulator's trial counts it)
        if (BuildConfig.DEBUG) {
            android.os.StrictMode.setThreadPolicy(android.os.StrictMode.ThreadPolicy.Builder().detectDiskReads().detectDiskWrites().penaltyLog().build())
        }
        // what a Kiwi that was ended in the middle of a write left lying: a page's file on its way, half a kept one
        val begun = System.currentTimeMillis()
        Thread { runCatching { sweep(filesDir, cacheDir, begun) } }.start()
        PhoneClock.steady = SystemClock::elapsedRealtime
        // Android's own network time (13 and newer): there without the VPN, and with a clock set by hand
        if (Build.VERSION.SDK_INT >= 33) PhoneClock.network = { runCatching { SystemClock.currentNetworkTimeClock().millis() }.getOrNull() }
        vpn = atStart { KiwiVpn(this) }
        androidx.core.content.ContextCompat.registerReceiver(
            this,
            object : android.content.BroadcastReceiver() {
                override fun onReceive(context: android.content.Context, intent: android.content.Intent) {
                    if (intent.action == android.content.Intent.ACTION_SCREEN_ON) vpn.used() else screenOff?.invoke()
                }
            },
            android.content.IntentFilter(android.content.Intent.ACTION_SCREEN_OFF).apply { addAction(android.content.Intent.ACTION_SCREEN_ON) },
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        // the system starts the VPN by itself: always-on, or after the app was stopped
        Engine.alwaysOn = { vpn.alwaysOn() }
    }
}

/** Half-written files of a Kiwi that was ended meanwhile: all from before this one had [begun]; what is newer is its own. */
internal fun sweep(files: java.io.File, cache: java.io.File, begun: Long) {
    val left: List<java.io.File> = files.listFiles().orEmpty().filter { it.name.endsWith(".new") } + java.io.File(cache, "save.part")
    left.filter { it.isFile && it.lastModified() < begun }.forEach { it.delete() }
}
