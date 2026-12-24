package io.github.derlocke_ng.kiwi.ui

import io.github.derlocke_ng.kiwi.vpn.MasterSeen
import io.github.derlocke_ng.kiwi.vpn.VpnSeen
import org.junit.Assert.assertEquals
import org.junit.Test

/** Connected or not, in one word: a master that answered lately says it, not that the switch is on. */
class VpnStandsTest {
    private val now = 1_800_000_000_000L
    private fun seen(vararg heard: Long?, on: Boolean = true, busy: Boolean = false) =
        VpnSeen(has = true, on = on, busy = busy, masters = heard.map { MasterSeen("192.0.2.1:51820", it) })

    @Test
    fun `an answer of the last minutes is connected, of any master`() {
        assertEquals(Stands.Connected, stands(seen(now - 60_000), now, 60_000))
        assertEquals(Stands.Connected, stands(seen(null, now - 1_000), now, 60_000))
        assertEquals(Stands.Off, stands(seen(now - 1_000, on = false), now, 60_000))
    }

    @Test
    fun `unanswered now is not connected, however fresh the last answer`() {
        assertEquals(Stands.Silent, stands(seen(now - 5_000).copy(quiet = true), now, 60_000))
        assertEquals(Stands.Off, stands(seen(now - 5_000, on = false).copy(quiet = true), now, 60_000))
    }

    @Test
    fun `at home the node carries the phone, whatever the masters last said`() {
        val home = seen(now - 600_000).copy(atHome = MasterSeen("192.168.1.2:51830", now, "mango"), quiet = true)
        assertEquals(Stands.Connected, stands(home, now, 60_000))
        assertEquals(Stands.Off, stands(home.copy(on = false), now, 60_000))
    }

    @Test
    fun `without one it connects for a while, then nobody answers`() {
        assertEquals(Stands.Connecting, stands(seen(null, null), now, 5_000))
        assertEquals(Stands.Connecting, stands(seen(null, busy = true), now, 60_000))
        assertEquals(Stands.Silent, stands(seen(null, null), now, 60_000))
        assertEquals(Stands.Silent, stands(seen(now - 600_000), now, 60_000))
    }
}
