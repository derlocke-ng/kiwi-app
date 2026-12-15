package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.Socket
import java.net.URI

class SiteTest {
    private val here = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
    private val nobody = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 2))

    /** The fake control node plays a machine at the site: its certificate is the fleet's, for `localhost`. */
    private fun isHere(
        node: FakeControlNode,
        home: Home = Home("localhost", node.ca.pem),
        servers: List<InetAddress> = emptyList(),
        gateways: List<InetAddress> = emptyList(),
        says: List<InetAddress> = emptyList(),
        inside: (InetAddress) -> Boolean = { true },
        socket: () -> Socket = { Socket() },
    ) = Site.isHere(home, servers, gateways, socket = socket, port = URI(node.url).port, ask = { _, _ -> says }, inside = inside)

    @Test
    fun `the VPN is wanted on mobile data and on any other Wi-Fi, not at a site`() {
        assertEquals(true, ByItself.wanted(Where.Mobile))
        assertEquals(true, ByItself.wanted(Where.Elsewhere))
        assertEquals(false, ByItself.wanted(Where.Site))
        // at a site too while something open needs it; nothing else changes by that
        assertEquals(true, ByItself.wanted(Where.Site, held = true))
        assertNull(ByItself.wanted(Where.Nowhere, held = true))
        // on no network it stays as it is
        assertNull(ByItself.wanted(Where.Nowhere))
    }

    @Test
    fun `a site is where a machine of the fleet answers with the fleet's certificate`() {
        FakeControlNode().use { node ->
            // where the Wi-Fi's name server points, the name server itself, the router
            assertTrue(isHere(node, servers = listOf(nobody), says = listOf(here)))
            assertTrue(isHere(node, servers = listOf(here)))
            assertTrue(isHere(node, gateways = listOf(nobody, here)))
            var made = 0
            assertTrue(isHere(node, gateways = listOf(here), socket = { made++; Socket() }))
            assertEquals(1, made)
        }
    }

    @Test
    fun `a site without the control node is known by any machine of the network`() {
        val ca = TestCa()
        // the office's name server: a machine of the fleet with its own name, not the control page's
        FakeControlNode(ca, tls = ca.serverContext("pihole.office.home")).use { node ->
            val here = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
            val port = URI(node.url).port
            fun at(home: Home) = Site.isHere(home, listOf(here), emptyList(), port = port, ask = { _, _ -> emptyList() }, inside = { true })
            assertTrue(at(Home("control.gate.home", ca.pem, domain = "home")))
            // without the domain only the control page's name counts; another domain is not the network's
            assertFalse(at(Home("control.gate.home", ca.pem)))
            assertFalse(at(Home("control.gate.home", ca.pem, domain = "lan")))
            // and a name of the network under someone else's CA counts for nothing
            assertFalse(at(Home("control.gate.home", TestCa("someone else").pem, domain = "home")))
        }
    }

    @Test
    fun `no Wi-Fi can talk the VPN off`() {
        FakeControlNode().use { node ->
            // nothing of the fleet there, or nothing at all
            assertFalse(isHere(node))
            assertFalse(isHere(node, gateways = listOf(nobody)))
            // a machine with someone else's certificate, pointed at by the Wi-Fi's name server
            assertFalse(isHere(node, home = Home("localhost", TestCa("someone else").pem), servers = listOf(nobody), says = listOf(here)))
            // the fleet's certificate, but for another name than the one asked for
            assertFalse(isHere(node, home = Home("control.gate.home", node.ca.pem), gateways = listOf(here)))
            // an address on the Internet is no site, whoever answers there
            assertFalse(isHere(node, gateways = listOf(here), inside = { it.isInside() }))
        }
        // a server with a certificate of another CA altogether
        FakeControlNode(tlsFrom = TestCa("someone else")).use { node -> assertFalse(isHere(node, gateways = listOf(here))) }
    }
}
