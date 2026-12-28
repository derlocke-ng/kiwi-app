package io.github.derlocke_ng.kiwi.vpn

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Quick Settings tile switches the VPN only where nothing has to be asked or said first. */
class VpnTileTest {
    private val off = VpnSeen(has = true, on = false)

    @Test
    fun `a tap switches by itself only where nobody has to be asked`() {
        fun taps(seen: VpnSeen, loaded: Boolean = true, asks: Boolean = false) = VpnTile.switchesByItself(loaded, seen, asks)
        assertTrue(taps(off))
        assertTrue(taps(off.copy(on = true)))
        // Kiwi opens instead: not read yet, no config, Auto-connect, a change under way, Android's question
        assertFalse(taps(off, loaded = false))
        assertFalse(taps(VpnSeen()))
        assertFalse(taps(off.copy(auto = true)))
        assertFalse(taps(off.copy(busy = true)))
        assertFalse(taps(off, asks = true))
        // a phone that blocks everything without a VPN: on goes by itself, off would leave it without any network
        assertTrue(taps(off.copy(blocks = true)))
        assertFalse(taps(off.copy(on = true, blocks = true)))
    }
}
