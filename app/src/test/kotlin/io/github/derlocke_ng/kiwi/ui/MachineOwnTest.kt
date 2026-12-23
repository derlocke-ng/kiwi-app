package io.github.derlocke_ng.kiwi.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MachineOwnTest {
    @Test
    fun `the folds of a machine's page lead to Kiwi's own screens`() {
        assertEquals(MachineOwn.Rebuild("papaya"), machineOwn("/hosts/papaya#rebuild"))
        assertEquals(MachineOwn.Remove("papaya"), machineOwn("/hosts/papaya#remove"))
        assertEquals(MachineOwn.Move("papaya"), machineOwn("/hosts/papaya?tab=backups#move"))
        listOf("/hosts/papaya", "/hosts/papaya?tab=backups", "/hosts/papaya#logins", "/hosts/../x#remove", "/devices#remove", "https://x/hosts/papaya#remove").forEach { assertNull(it, machineOwn(it)) }
    }

    @Test
    fun `a move chosen on the page keeps its choice`() {
        assertEquals(MachineOwn.Move("papaya", "cloud", "quince", false), machineOwn("/hosts/papaya/move?part=cloud&to=quince"))
        assertEquals(MachineOwn.Move("papaya", "cloud", "quince", true), machineOwn("/hosts/papaya/move?part=cloud&to=quince&gone=1"))
        assertEquals("machines/papaya/move?part=home%20one&to=quince&gone=1", MachineOwn.Move("papaya", "home one", "quince", true).route)
    }
}
