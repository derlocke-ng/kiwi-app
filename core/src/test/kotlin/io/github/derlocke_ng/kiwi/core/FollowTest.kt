package io.github.derlocke_ng.kiwi.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import kotlin.concurrent.thread

class FollowTest {
    @Test
    fun `a silent master's name is asked every ten seconds at most`() {
        val f = Follow()
        assertTrue(f.due("home.example.org", 0))
        assertFalse(f.due("home.example.org", 5_000))
        assertTrue(f.due("other.example.org", 5_000))
        assertTrue(f.due("home.example.org", 10_000))
    }

    @Test
    fun `an answer that holds the address in use changes nothing`() {
        val f = Follow()
        assertNull(f.take("home.example.org", "198.51.100.7", listOf("198.51.100.7"), 0))
        assertNull(f.take("home.example.org", "198.51.100.7", listOf("203.0.113.9", "198.51.100.7"), 0))
        assertNull(f.take("home.example.org", "198.51.100.7", emptyList(), 0))
        assertTrue(f.due("home.example.org", 0))
    }

    @Test
    fun `a new address is taken, the same one whatever the order`() {
        assertEquals("203.0.113.9", Follow().take("home.example.org", "198.51.100.7", listOf("203.0.113.9"), 0))
        assertEquals("203.0.113.5", Follow().take("home.example.org", "198.51.100.7", listOf("203.0.113.9", "203.0.113.5"), 0))
        assertEquals("203.0.113.5", Follow().take("home.example.org", "198.51.100.7", listOf("203.0.113.5", "203.0.113.9"), 0))
    }

    @Test
    fun `two answers that alternate move it once a minute at most`() {
        val f = Follow()
        val name = "home.example.org"
        var inUse = "198.51.100.7"
        var moves = 0
        // two servers, one with the old address and one with the new, asked in turn for ten minutes while nothing answers
        for (t in 0L until 600_000L step 1_000L) {
            if (!f.due(name, t)) continue
            val said = if ((t / 10_000) % 2 == 0L) listOf("203.0.113.9") else listOf("198.51.100.7")
            f.take(name, inUse, said, t)?.let { inUse = it; moves++ }
        }
        assertTrue(moves <= 10, "moved $moves times")
    }

    @Test
    fun `nothing is asked right after a move`() {
        val f = Follow()
        assertTrue(f.due("home.example.org", 0))
        f.take("home.example.org", "198.51.100.7", listOf("203.0.113.9"), 0)
        assertFalse(f.due("home.example.org", 30_000))
        assertTrue(f.due("home.example.org", 60_000))
    }

    @Test
    fun `the master left through is silent at once by its answers, another by its handshakes`() {
        val now = 1_000_000L
        val heard = listOf<Long?>(now - 5_000, now - 200_000)
        assertTrue(Follow.silent(0, current = 0, quiet = true, heard = heard, now = now, started = now - 1_000))
        assertFalse(Follow.silent(0, current = 0, quiet = false, heard = heard, now = now, started = 0))
        assertTrue(Follow.silent(1, current = 0, quiet = false, heard = heard, now = now, started = 0))
        // not in the first half minute of a tunnel: the handshakes are still on their way
        assertFalse(Follow.silent(1, current = 0, quiet = false, heard = listOf(null, null), now = now, started = now - 10_000))
        assertTrue(Follow.silent(1, current = 0, quiet = false, heard = listOf(null, null), now = now, started = now - 40_000))
    }

    @Test
    fun `only a name is followed, never an address`() {
        assertEquals("home.example.org", Follow.nameOf("Home.Example.org.:51820"))
        assertEquals("", Follow.nameOf("198.51.100.7:51820"))
        assertEquals("", Follow.nameOf("[2001:db8::1]:51820"))
    }

    @Test
    fun `the first way that knows the name counts`() {
        val asked = mutableListOf<String>()
        val ways = listOf<(String) -> List<String>>(
            { asked += "through the other master"; throw java.io.IOException("silent") },
            { asked += "Wi-Fi"; emptyList() },
            { asked += "mobile data"; listOf("203.0.113.9", "203.0.113.9") },
            { asked += "never"; listOf("192.0.2.1") },
        )
        assertEquals(listOf("203.0.113.9"), Follow.first("home.example.org", ways))
        assertEquals(listOf("through the other master", "Wi-Fi", "mobile data"), asked)
    }

    @Test
    fun `a DNS server is asked for the name's IPv4 addresses`() {
        val server = DatagramSocket(0, InetAddress.getLoopbackAddress())
        val serving = thread {
            server.use { s ->
                val p = DatagramPacket(ByteArray(512), 512)
                s.receive(p)
                val q = p.data.copyOf(p.length)
                // the question back, as an answer with one A record that points to the question's name
                val answer = q.copyOf() + byteArrayOf(0xc0.toByte(), 12, 0, 1, 0, 1, 0, 0, 0, 60, 0, 4, 203.toByte(), 0, 113, 9)
                answer[2] = 0x81.toByte(); answer[3] = 0x80.toByte(); answer[7] = 1
                s.send(DatagramPacket(answer, answer.size, p.socketAddress))
            }
        }
        assertEquals(listOf("203.0.113.9"), Follow.ask("home.example.org", InetAddress.getLoopbackAddress(), port = server.localPort).also { serving.join() })
    }
}
