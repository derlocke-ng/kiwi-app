package io.github.derlocke_ng.kiwi.vpn

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.derlocke_ng.kiwi.KiwiApplication
import io.github.derlocke_ng.kiwi.MainActivity
import io.github.derlocke_ng.kiwi.R

/**
 * Kiwi's VPN as a Quick Settings tile: on and off with a tap. Where a tap could not be undone
 * by itself (the phone blocks everything without a VPN, it is on by itself, the owner was never
 * asked whether Kiwi may be the phone's VPN, or there is no place on the VPN yet), the tap opens
 * Kiwi's VPN screen instead.
 */
class VpnTile : TileService() {
    private val vpn: KiwiVpn? get() = (application as? KiwiApplication)?.vpn

    override fun onStartListening() {
        super.onStartListening()
        show()
    }

    override fun onClick() {
        super.onClick()
        // on a locked phone the owner unlocks first: whoever holds it cannot turn the VPN off
        if (isLocked) unlockAndRun { tap() } else tap()
    }

    private fun tap() {
        val v = vpn ?: return
        val seen = v.seen
        when {
            !switchesByItself(v.loaded, seen, asks = v.consent() != null) -> openKiwi()
            else -> {
                v.switch(!seen.on)
                // the switch takes a moment: the tile shows where it goes at once (the shade binds it anew when opened)
                show(on = !seen.on)
                return
            }
        }
        show()
    }

    private fun show(on: Boolean? = null) {
        val tile = qsTile ?: return
        val seen = vpn?.takeIf { it.loaded }?.seen?.let { s -> on?.let { s.copy(on = it) } ?: s }
        // no config yet is inactive, not unavailable: a tap on it still opens Kiwi's VPN screen
        tile.state = if (seen?.on == true) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.vpn_tile)
        if (Build.VERSION.SDK_INT >= 29) {
            tile.subtitle = when {
                seen == null -> ""
                !seen.has -> getString(R.string.vpn_none)
                seen.auto -> getString(R.string.vpn_auto)
                seen.on -> getString(R.string.vpn_on)
                else -> getString(R.string.vpn_off)
            }
        }
        tile.updateTile()
    }

    /** Kiwi's VPN screen, with the notification shade closed. */
    private fun openKiwi() {
        val intent = Intent(this, MainActivity::class.java).putExtra(MainActivity.OPEN, MainActivity.OPEN_VPN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else {
            @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
            startActivityAndCollapse(intent)
        }
    }

    companion object {
        /**
         * Whether a tap may turn it on or off by itself. Not without a config, under Auto-connect, while it changes, where Android
         * [asks] first, nor off on a phone that blocks everything without a VPN: Kiwi's screen says what that means.
         */
        internal fun switchesByItself(loaded: Boolean, seen: VpnSeen, asks: Boolean): Boolean =
            loaded && seen.has && !seen.auto && !seen.busy && !asks && !(seen.on && seen.blocks)

        /** The VPN changed: the tile shows it, where the system takes the request (it binds the tile anew whenever the shade opens). */
        fun refresh(context: Context) {
            runCatching { requestListeningState(context, ComponentName(context, VpnTile::class.java)) }
        }
    }
}
