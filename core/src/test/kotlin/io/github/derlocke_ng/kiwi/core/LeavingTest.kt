package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import kotlin.concurrent.thread

/** A master that stops on purpose says so 35 seconds before (kiwi-stack 0.9.85): the phone moves in that time. */
class LeavingTest {
    private val ask = listOf(Wire.Ask("10.10.0.1", "10.10.0.7"), Wire.Ask("10.10.3.1", "10.10.3.7"))
    private val never: (Wire.Ask) -> Boolean? = { throw AssertionError("asked for its name though it answered the ping") }

    @Test
    fun `a master that answers the ping is asked nothing more`() {
        val l = Leaving()
        assertTrue(l.due(0))
        assertNull(l.look(0, 0, ask, { true }, never))
        assertFalse(l.due(9_999))
        assertTrue(l.due(10_000))
    }

    @Test
    fun `one that stops is left for one that answers and does not stop`() {
        val stops = setOf("10.10.0.1")
        assertEquals(1, Leaving().look(0, 0, ask, { false }) { it.server in stops })
        // the other one silent, or stopping as well: nowhere to go
        assertNull(Leaving().look(0, 0, ask, { false }) { if (it.server in stops) true else null })
        assertNull(Leaving().look(0, 0, ask, { false }) { true })
        // no name server to ask it by
        assertNull(Leaving().look(0, 0, listOf(null, ask[1]), { false }, never))
    }

    @Test
    fun `no answer to pings and no word of stopping is asked ever more rarely`() {
        val l = Leaving()
        var now = 0L
        val waits = (1..9).map {
            assertNull(l.look(now, 0, ask, { false }) { false })
            val from = now
            while (!l.due(now)) now += 1_000
            now - from
        }
        assertEquals(listOf(20_000L, 40_000L, 80_000L, 160_000L, 320_000L, 600_000L, 600_000L, 600_000L, 600_000L), waits)
        // it answers again: as at first
        assertNull(l.look(now, 0, ask, { true }, never))
        assertTrue(l.due(now + 10_000))
    }

    /** A name server that answers [flags] and, where [address], one A record; null: it says nothing. */
    private fun server(flags: Int?, address: Boolean): Pair<DatagramSocket, Wire.Ask> {
        val socket = DatagramSocket(0, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) {
            runCatching {
                val p = DatagramPacket(ByteArray(512), 512)
                socket.receive(p)
                if (flags == null) return@thread
                val q = p.data.copyOf(p.length)
                q[2] = (flags shr 8).toByte()
                q[3] = flags.toByte()
                if (address) q[7] = 1
                val record = byteArrayOf(0xc0.toByte(), 12, 0, 1, 0, 1, 0, 0, 0, 30, 0, 4, 192.toByte(), 0, 2, 1)
                val out = if (address) q + record else q
                socket.send(DatagramPacket(out, out.size, p.address, p.port))
            }
        }
        return socket to Wire.Ask("127.0.0.1", "127.0.0.1")
    }

    @Test
    fun `the name server's answer, its no and its silence are told apart`() {
        for ((flags, address, expected) in listOf(Triple(0x8180, true, true), Triple(0x8183, false, false), Triple(null, false, null))) {
            val (socket, ask) = server(flags, address)
            socket.use { assertEquals(expected, Leaving.says(ask, "home", it.localPort)) }
        }
    }

    @Test
    fun `the domain rests beside the config`() {
        fun key(n: Int) = java.util.Base64.getEncoder().encodeToString(ByteArray(32) { n.toByte() })
        val config = "[Interface]\nPrivateKey = ${key(1)}\nAddress = 10.10.0.7/32\n[Peer]\nPublicKey = ${key(2)}\nAllowedIPs = 10.10.0.0/24\nEndpoint = 192.0.2.1:51820\n"
        val kept = VpnKept(config, name = "pixel", domain = "home")
        assertEquals("home", VpnKept.parse(kept.json())?.domain ?: "unread")
    }
}
