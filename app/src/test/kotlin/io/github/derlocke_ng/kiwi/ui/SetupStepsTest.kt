package io.github.derlocke_ng.kiwi.ui

import io.github.derlocke_ng.kiwi.core.SetupCard
import io.github.derlocke_ng.kiwi.core.StepAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SetupStepsTest {
    private val setUp = StepAction("Set it up", "setup", listOf("papaya"), true, "Set up papaya now?", null, "", "")
    private fun card(here: Boolean, movesTo: String?, actions: List<StepAction>) =
        SetupCard("papaya", "node", "install", "", emptyList(), here, actions, movesTo, false)
    private val next = listOf(card(true, "https://control.papaya.home", listOf(setUp)))

    @Test
    fun `this phone goes onto the VPN before the control page does`() {
        assertEquals(PhoneVpn.None, phoneVpnBefore(next, hasMaster = true, has = false, on = false, auto = false))
        assertEquals(PhoneVpn.Off, phoneVpnBefore(next, hasMaster = true, has = true, on = false, auto = false))
        // on, or on by itself away from home: nothing to do
        assertNull(phoneVpnBefore(next, hasMaster = true, has = true, on = true, auto = false))
        assertNull(phoneVpnBefore(next, hasMaster = true, has = true, on = false, auto = true))
        // no master, its turn not come yet, or another machine's step: not asked
        assertNull(phoneVpnBefore(next, hasMaster = false, has = false, on = false, auto = false))
        assertNull(phoneVpnBefore(listOf(card(true, null, emptyList())), hasMaster = true, has = false, on = false, auto = false))
        assertNull(phoneVpnBefore(listOf(card(false, null, listOf(setUp))), hasMaster = true, has = false, on = false, auto = false))
        assertNull(phoneVpnBefore(emptyList(), hasMaster = true, has = false, on = false, auto = false))
    }

    @Test
    fun `a step's settings are Kiwi's own`() {
        assertEquals("papaya", stepSettings("/hosts/papaya/settings"))
        for (other in listOf("/hosts/papaya", "/settings", "/hosts/papaya/settings/x", "/devices")) assertNull(stepSettings(other))
    }
}
