package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OwnDeviceTest {
    private fun row(name: String, address: String, places: List<Pair<String, String>> = emptyList()) =
        DeviceRow(name, address, "family", "crumble", "home", false, places, false)

    @Test
    fun `a VPN taken from a scanned code finds its device by its address`() {
        val rows = listOf(row("laptop", "10.10.3.2"), row("pixel", "10.10.3.3", listOf("crumble" to "10.10.3.3", "crumble-b" to "10.11.3.3")))
        assertEquals("pixel", Devices.ownOf(rows, listOf("10.10.3.3/16", "10.11.3.3/16")))
        // by its place on the second master alone
        assertEquals("pixel", Devices.ownOf(rows, listOf("10.11.3.3")))
        // nobody there, or not one alone: no name guessed
        assertNull(Devices.ownOf(rows, listOf("10.10.9.9")))
        assertNull(Devices.ownOf(rows + row("tablet", "10.10.3.3"), listOf("10.10.3.3")))
        assertNull(Devices.ownOf(rows, emptyList()))
    }
}
