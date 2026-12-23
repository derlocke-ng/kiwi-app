package io.github.derlocke_ng.kiwi.ui

import io.github.derlocke_ng.kiwi.core.SetupCard
import io.github.derlocke_ng.kiwi.core.StepAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
    fun `Set it up asks first while this phone is not on the VPN`() {
        val confirms = { steps: List<SetupCard>, vpn: PhoneVpn? -> asksFirst(steps, vpn, "anyway?").single().actions.map { it.confirm } }
        assertEquals(listOf("anyway?"), confirms(next, PhoneVpn.None))
        assertEquals(listOf("anyway?"), confirms(next, PhoneVpn.Off))
        assertEquals(listOf("Set up papaya now?"), confirms(next, null))
        // the control node says itself whether something may open it, and asks in its own words
        assertEquals(listOf("Set up papaya now?"), confirms(listOf(next.single().copy(reached = false)), PhoneVpn.None))
        // another machine's step moves nothing
        assertEquals(listOf("Set up papaya now?"), confirms(listOf(card(false, null, listOf(setUp))), PhoneVpn.None))
    }

    @Test
    fun `a step's settings are Kiwi's own`() {
        assertEquals("papaya", stepSettings("/hosts/papaya/settings"))
        for (other in listOf("/hosts/papaya", "/settings", "/hosts/papaya/settings/x", "/devices")) assertNull(stepSettings(other))
        // Take SITE on a machine's page saves its settings: Kiwi stays on that page
        assertTrue(savedFrom("/hosts/papaya/settings?saved=1", "/hosts/papaya"))
        assertTrue(savedFrom("/hosts/papaya/settings?saved=0", "/hosts/papaya?tab=overview"))
        assertFalse(savedFrom("/hosts/papaya/settings", "/hosts/papaya"))
        assertTrue(savedFrom("/hosts/papaya/settings", "/hosts/papaya", "Nothing was changed."))
        assertFalse(savedFrom("/hosts/papaya/settings?saved=1", "/hosts/medlar"))
        assertFalse(savedFrom("/hosts/papaya/settings?saved=1", "/settings"))
    }
}
