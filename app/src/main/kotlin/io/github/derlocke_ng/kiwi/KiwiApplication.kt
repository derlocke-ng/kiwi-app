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

    override fun onCreate() {
        super.onCreate()
        // a test build says what reads or writes storage on the screen's thread (the emulator's trial counts it)
        if (BuildConfig.DEBUG) {
            android.os.StrictMode.setThreadPolicy(android.os.StrictMode.ThreadPolicy.Builder().detectDiskReads().detectDiskWrites().penaltyLog().build())
        }
        // what a Kiwi that was ended in the middle of a write left lying: a page's file on its way, half a kept one
        Thread { runCatching { sweep(filesDir, cacheDir) } }.start()
        PhoneClock.steady = SystemClock::elapsedRealtime
        // Android's own network time (13 and newer): there without the VPN, and with a clock set by hand
        if (Build.VERSION.SDK_INT >= 33) PhoneClock.network = { runCatching { SystemClock.currentNetworkTimeClock().millis() }.getOrNull() }
        vpn = atStart { KiwiVpn(this) }
        // the system starts the VPN by itself: always-on, or after the app was stopped
        Engine.alwaysOn = { vpn.alwaysOn() }
    }
}

/** Half-written files of a Kiwi that was ended meanwhile; one a minute old at most may be this Kiwi's own, and stays. */
internal fun sweep(files: java.io.File, cache: java.io.File, now: Long = System.currentTimeMillis()) {
    val old = files.listFiles { f -> f.isFile && f.name.endsWith(".new") }.orEmpty() + listOf(java.io.File(cache, "save.part")).filter { it.isFile }
    old.filter { now - it.lastModified() > 60_000 }.forEach { it.delete() }
}
