package io.github.derlocke_ng.kiwi

import android.app.Application
import com.wireguard.android.backend.GoBackend
import io.github.derlocke_ng.kiwi.vpn.KiwiVpn

/** Holds what outlives every screen: the phone's VPN. */
class KiwiApplication : Application() {
    lateinit var vpn: KiwiVpn
        private set

    override fun onCreate() {
        super.onCreate()
        vpn = KiwiVpn(this)
        // the system starts the VPN by itself: always-on, or after the app was stopped
        GoBackend.setAlwaysOnCallback { vpn.alwaysOn() }
    }
}
