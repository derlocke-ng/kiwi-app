package io.github.derlocke_ng.kiwi.vpn

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import java.util.concurrent.atomic.AtomicReference

/**
 * Has Android run the VPN's [service], with Kiwi out of sight too. An older Android refuses to start one then, after a
 * start of the phone or an update of Kiwi ("Background start not allowed", 8.0 on an emulator, 27 Dec 2026): the VPN stayed
 * off, and nothing said so. Bound to it may always be. Once the tunnel is up Android itself holds the service and Kiwi counts
 * as in use: it is started as ever then, and the binding goes.
 */
internal class ServiceStart(private val app: Context, private val service: Intent) {
    private val held = AtomicReference<ServiceConnection?>()

    fun begin() {
        if (started()) return
        val hold = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) = Unit
            override fun onServiceDisconnected(name: ComponentName?) = Unit
        }
        app.bindService(service, hold, Context.BIND_AUTO_CREATE)
        // (Android wants it let go of even where it said no)
        held.getAndSet(hold)?.let(::unbind)
    }

    /** The tunnel is up. Where Android still refuses, the binding stays until [letGo]. */
    fun carried() {
        if (held.get() != null && started()) letGo()
    }

    fun letGo() {
        held.getAndSet(null)?.let(::unbind)
    }

    private fun started(): Boolean = try {
        app.startService(service) != null
    } catch (e: IllegalStateException) {
        false
    }

    private fun unbind(hold: ServiceConnection) {
        runCatching { app.unbindService(hold) }
    }
}
