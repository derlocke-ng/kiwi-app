package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.util.Base64
import kotlin.concurrent.thread

/** The phone at home: which node carries it, the ticket it hands each master, and the tunnel there. */
class AtHomeTest {
    private fun key(n: Int): String = Base64.getEncoder().encodeToString(ByteArray(32) { n.toByte() })
    private val signed = "5f".repeat(32)
    private val lines = """
        mango ${key(11)} - 10.8.0.5,10.9.0.5 192.168.1.2:51830 192.168.1.1
        quince ${key(13)} - 10.8.0.6 192.168.2.2:51830 -
        lychee ${key(15)} - 10.8.0.7 192.168.1.20:51830
        far ${key(17)} - 10.8.0.8 203.0.113.7:51830 -
        named ${key(17)} - 10.8.0.8 mango.home:51830 -
        short tooshort - 10.8.0.8 192.168.1.9:51830 -
        sent ${key(17)} ${key(18)} 10.8.0.8 192.168.1.9:51830 -
        home 10.8.0.1 10.8.3.4 1766620800 10.8.0.5,10.8.0.6 $signed
        home 10.9.0.2 10.8.3.4 1766620800 10.8.0.5,10.8.0.6 $signed
        home 10.9.0.2 10.8.3.4 soon 10.8.0.5 $signed
    """.trimIndent()
    private val psk = { node: String -> if (node == key(11)) key(12) else key(14) }
    private val mango = AtHome.nodes(lines, psk).first()
    private val tickets = AtHome.tickets(lines)

    @Test
    fun `only a gateway node at an address of a LAN carries the phone`() {
        assertEquals(listOf("mango", "quince"), AtHome.nodes(lines, psk).map { it.name })
        assertEquals(HomeNode("mango", key(11), key(12), "10.8.0.5", "192.168.1.2:51830"), mango)
        assertFalse(mango.toString().contains(key(12)))
    }

    @Test
    fun `the nodes tried are those of the subnet the phone is in`() {
        val all = AtHome.nodes(lines, psk)
        assertEquals(listOf("mango"), AtHome.near(all, listOf("fe80::1/64", "192.168.1.23/24")).map { it.name })
        assertEquals(listOf("mango", "quince"), AtHome.near(all, listOf("192.168.1.23/16")).map { it.name })
        assertEquals(emptyList<HomeNode>(), AtHome.near(all, listOf("192.168.3.23/24")))
        assertEquals(emptyList<HomeNode>(), AtHome.near(all, listOf("0.0.0.0/0")))
    }

    @Test
    fun `each master has its own ticket, for this phone and node, that still lasts`() {
        val second = MasterAt(key(4), "10.8.0.2", "10.9.0.2", "gate-b")
        val now = 1766620800L - 3600
        assertEquals(2, tickets.size)
        assertEquals("10.9.0.2", AtHome.ticketFor(tickets, second, mango, "10.8.3.4", now)?.ask)
        val newer = tickets.map { it.copy(until = it.until + 600) }
        assertEquals(1766621400L, AtHome.ticketFor(tickets + newer, second, mango, "10.8.3.4", now)?.until)
        assertNull(AtHome.ticketFor(tickets, second, mango, "10.8.3.5", now))
        assertNull(AtHome.ticketFor(tickets, second, mango.copy(address = "10.8.0.7"), "10.8.3.4", now))
        assertNull(AtHome.ticketFor(tickets, second, mango, "10.8.3.4", 1766620790L))
    }

    private fun handed(answer: String?): Pair<Handed?, String> = ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { master ->
        var heard = ""
        val t = thread {
            master.accept().use { c ->
                heard = c.getInputStream().bufferedReader().readLine().orEmpty()
                if (answer != null) c.getOutputStream().write(answer.toByteArray())
            }
        }
        val got = AtHome.hand("127.0.0.1", "127.0.0.1", tickets.first(), mango, master.localPort, 2_000)
        t.join()
        got to heard
    }

    @Test
    fun `a master is told the node and the ticket, and answers in one line`() {
        val (got, heard) = handed("ok 3580\n")
        assertEquals(Handed(seconds = 3580), got)
        assertEquals("10.8.0.5 10.8.3.4 1766620800 10.8.0.5,10.8.0.6 $signed", heard)
        assertEquals(Handed(no = "elsewhere"), handed("no elsewhere\n").first)
        assertNull(handed("ok\n").first)
        assertNull(handed("x".repeat(500)).first)
        assertNull(handed(null).first)
        // nobody there
        val port = ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { it.localPort }
        assertNull(AtHome.hand("127.0.0.1", null, tickets.first(), mango, port, 500))
    }

    private fun config(more: String) = Wire.parse(
        """
        [Interface]
        PrivateKey = ${key(1)}
        Address = 10.8.3.4/16
        DNS = 10.8.0.1, 10.9.0.2

        [Peer]
        PublicKey = ${key(2)}
        AllowedIPs = 10.8.0.0/16$more
        Endpoint = vpn.example.org:51820

        [Peer]
        PublicKey = ${key(4)}
        AllowedIPs = 10.9.0.0/16
        Endpoint = vpn-b.example.org:51820
        """.trimIndent(),
    )

    private fun one(dns: String?) = OneAddress("10.8.0.0/16", listOf(MasterAt(key(2), "10.8.0.1", "10.8.0.1"), MasterAt(key(4), "10.8.0.2", "10.9.0.2")), dns)

    private fun ranges(text: String) = Wire.parse(text).peers.map { it.publicKey to it.allowed }

    @Test
    fun `at home the node carries all, and no master is a peer`() {
        val split = config("").with(one("10.8.254.53"))
        assertEquals(listOf(key(11) to listOf("10.8.0.0/16", "10.9.0.0/16")), ranges(split.athome(mango)))
        val full = config(", 0.0.0.0/0, ::/0").with(one("10.8.254.53"))
        assertEquals(listOf(key(11) to listOf("0.0.0.0/0", "::/0")), ranges(full.athome(mango)))
        assertTrue(full.athome(mango).contains("Endpoint = 192.168.1.2:51830\n"))
    }

    @Test
    fun `the node is tried at its own address, while the master in use carries the rest`() {
        val wire = config("").with(one("10.8.254.53"))
        val trying = ranges(wire.trying(mango, 1))
        assertEquals(ranges(wire.text(1)), trying.dropLast(1))
        assertEquals(key(11) to listOf("10.8.0.5/32"), trying.last())
    }

    @Test
    fun `nothing Android is told of changes on the way home and back`() {
        listOf("", ", 0.0.0.0/0, ::/0").forEach { more ->
            val wire = config(more).with(one("10.8.254.53"))
            fun told(text: String) = text.lines().filter { it.startsWith("Address") || it.startsWith("DNS") } to Wire.outer(ranges(text).flatMap { it.second })
            val texts = listOf(wire.text(0), wire.text(1), wire.trying(mango, 0), wire.athome(mango))
            assertEquals(1, texts.map(::told).toSet().size)
        }
    }

    @Test
    fun `without one address for the names it stays with the masters`() {
        assertFalse(config("").goesHome)
        assertFalse(config("").with(one(null)).goesHome)
        assertTrue(config("").with(one("10.8.254.53")).goesHome)
    }
}
