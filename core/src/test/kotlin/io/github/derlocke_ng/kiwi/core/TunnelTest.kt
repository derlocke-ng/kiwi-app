package io.github.derlocke_ng.kiwi.core

import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket
import java.net.UnknownHostException
import java.security.KeyStore
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

class TunnelTest {
    private val name = "cloud.papaya.home"

    /** The phone's resolver does not know the name; the app's own lookup does. */
    private val lookup = Lookup(own = { host ->
        if (host == name) arrayOf(InetAddress.getByName("127.0.0.1")) else throw UnknownHostException(host)
    })

    /** A page view: goes through the tunnel, and takes only what the CA signed for the name. */
    private fun browser(tunnel: Tunnel, ca: TestCa): OkHttpClient {
        val store = KeyStore.getInstance(KeyStore.getDefaultType()).apply { load(null, null); setCertificateEntry("ca", ca.cert) }
        val trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(store) }
        val sockets = SSLContext.getInstance("TLS").apply { init(null, trust.trustManagers, null) }.socketFactory
        return OkHttpClient.Builder()
            .proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", tunnel.port)))
            .sslSocketFactory(sockets, trust.trustManagers[0] as X509TrustManager)
            .build()
    }

    private fun page(node: FakeControlNode) = Request.Builder().url(node.url.replace("localhost", name) + "/api/ca").build()

    @Test
    fun `a page of the network is reached by the app's own lookup, secured end to end`() {
        val ca = TestCa()
        FakeControlNode(ca, tls = ca.serverContext(name)).use { node ->
            Tunnel(lookup) { host, _ -> host == name }.use { tunnel ->
                val client = browser(tunnel, ca)
                repeat(2) {
                    client.newCall(page(node)).execute().use { answer ->
                        assertEquals(200, answer.code)
                        assertTrue(answer.body.string().contains("BEGIN CERTIFICATE"))
                    }
                }
                // a server that is not the network's is not taken, tunnel or not
                assertThrows(IOException::class.java) { browser(tunnel, TestCa("someone else")).newCall(page(node)).execute() }
            }
        }
    }

    @Test
    fun `an address where nothing answers does not stand in the way of one that does`() {
        val ca = TestCa()
        // the first address refuses, the second is the server
        val two = Lookup(own = { arrayOf(InetAddress.getByName("127.0.0.2"), InetAddress.getByName("127.0.0.1")) })
        FakeControlNode(ca, tls = ca.serverContext(name)).use { node ->
            Tunnel(two) { host, _ -> host == name }.use { tunnel ->
                browser(tunnel, ca).newCall(page(node)).execute().use { assertEquals(200, it.code) }
                assertEquals(null, tunnel.trouble(name))
            }
        }
    }

    @Test
    fun `the tunnel leads only to the names of the network`() {
        val ca = TestCa()
        FakeControlNode(ca, tls = ca.serverContext(name)).use { node ->
            Tunnel(lookup) { _, port -> port == 443 }.use { tunnel ->
                assertThrows(IOException::class.java) { browser(tunnel, ca).newCall(page(node)).execute() }
                assertEquals(emptyList<String>(), node.requests)
            }
        }
    }

    @Test
    fun `a linked network's page comes through the tunnel too, and nothing else does`() {
        val ca = TestCa()
        val theirs = "photos.mango.home"
        val names = PageNames({ it == name || it.endsWith(".papaya.home") }, { listOf("mango.home") })
        FakeControlNode(ca, tls = ca.serverContext(theirs)).use { node ->
            val port = java.net.URI(node.url).port
            Tunnel(Lookup(own = { arrayOf(InetAddress.getByName("127.0.0.1")) })) { host, at -> names.through(host, at, port) }.use { tunnel ->
                val url = node.url.replace("localhost", theirs) + "/api/ca"
                browser(tunnel, ca).newCall(Request.Builder().url(url).build()).execute().use { assertEquals(200, it.code) }
            }
        }
        for (ok in listOf("cloud.papaya.home", "photos.mango.home", "PHOTOS.Mango.home.")) assertTrue(ok, names.through(ok, 443))
        // another network's, one that only ends alike, the bare domain, and a machine's SSH
        for (no in listOf("photos.lemon.home", "evilmango.home", "mango.home", "mango.home.example.com")) assertTrue(no, !names.through(no, 443))
        assertTrue(!names.through(theirs, 22) && !names.through(name, 22))
        // no network linked, or one without a domain: nothing more than its own names
        for (none in listOf(emptyList(), listOf(""))) assertTrue(!PageNames({ it == name }, { none }).has("a.example.com"))
    }

    private fun said(tunnel: Tunnel, ask: String): String =
        Socket("127.0.0.1", tunnel.port).use { socket ->
            socket.soTimeout = 5000
            socket.getOutputStream().write(ask.toByteArray())
            socket.getInputStream().bufferedReader().readLine().orEmpty()
        }

    @Test
    fun `it is no proxy for anything else`() {
        Tunnel(lookup) { _, _ -> true }.use { tunnel ->
            assertEquals("HTTP/1.1 405 Method Not Allowed", said(tunnel, "GET http://$name/ HTTP/1.1\r\nHost: $name\r\n\r\n"))
            assertEquals("HTTP/1.1 405 Method Not Allowed", said(tunnel, "CONNECT $name HTTP/1.1\r\n\r\n"))
            // a name nobody knows, and a port where nothing is
            assertEquals("HTTP/1.1 502 Bad Gateway", said(tunnel, "CONNECT nowhere.home:443 HTTP/1.1\r\n\r\n"))
            assertEquals("HTTP/1.1 502 Bad Gateway", said(tunnel, "CONNECT $name:1 HTTP/1.1\r\n\r\n"))
            // and it says what stood in the way
            assertTrue(tunnel.trouble("nowhere.home").orEmpty(), tunnel.trouble("nowhere.home").orEmpty().startsWith("no address"))
            assertTrue(tunnel.trouble(name).orEmpty(), tunnel.trouble(name).orEmpty().startsWith("127.0.0.1: "))
        }
    }

    @Test
    fun `it listens where it says, whatever the system calls its loopback address`() {
        Tunnel(lookup) { _, _ -> true }.use { tunnel ->
            assertEquals("127.0.0.1:${tunnel.port}", tunnel.address)
            val (host, port) = tunnel.address.split(":")
            // reached by the address as it is written, with no name looked up
            Socket(InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)), port.toInt()).use { assertTrue(it.isConnected) }
            assertEquals("127.0.0.1", host)
        }
    }

    @Test
    fun `closed, it answers no more`() {
        val tunnel = Tunnel(lookup) { _, _ -> true }
        val port = tunnel.port
        tunnel.close()
        // (what is said ends a connection the system itself forgot half made: see below)
        assertThrows(IOException::class.java) { Socket("127.0.0.1", port).use { it.getOutputStream().write(1); it.getInputStream().read() } }
    }

    /**
     * As a web view does: it says something first. Who only listens may wait for ever, whatever is done here: one connection in a hundred
     * made while a door closes is dropped by Linux without a word (plain Java too; 31 Dec 2026, a test that waited for half an hour).
     */
    @Test
    fun `whoever knocks while it closes is let go`() {
        repeat(400) { round ->
            val tunnel = Tunnel(lookup) { _, _ -> true }
            val port = tunnel.port
            val waits = java.util.concurrent.atomic.AtomicBoolean()
            val knocks = List(4) {
                kotlin.concurrent.thread {
                    try {
                        // (the system can give a socket the very port it knocks at: then it speaks to itself)
                        Socket("127.0.0.1", port).use { if (it.localPort != port) { it.soTimeout = 2_000; it.getOutputStream().write(1); it.getInputStream().read() } }
                    } catch (e: java.net.SocketTimeoutException) {
                        waits.set(true)
                    } catch (e: IOException) {
                        // refused, or ended: both are fine
                    }
                }
            }
            tunnel.close()
            knocks.forEach { it.join() }
            assertFalse("round $round: somebody still waits", waits.get())
        }
    }

    /** Whether the tunnel ends [knock] by itself within [ms]. */
    private fun ended(knock: Socket, ms: Int): Boolean {
        knock.soTimeout = ms
        return try {
            knock.getInputStream().read() < 0
        } catch (e: java.net.SocketTimeoutException) {
            false
        } catch (e: IOException) {
            true
        }
    }

    @Test
    fun `an app that knocks without end takes only so many places, and gives them back`() {
        val ca = TestCa()
        FakeControlNode(ca, tls = ca.serverContext(name)).use { node ->
            Tunnel(lookup, Tunnel.Limits(clients = 3, headMs = 60_000)) { host, _ -> host == name }.use { tunnel ->
                val held = List(3) { Socket("127.0.0.1", tunnel.port) }
                // one after the other: the three are taken in before the fourth
                Thread.sleep(300)
                Socket("127.0.0.1", tunnel.port).use { assertTrue("one too many is closed at once", ended(it, 3_000)) }
                held.forEach { it.close() }
                Thread.sleep(300)
                browser(tunnel, ca).newCall(page(node)).execute().use { assertEquals(200, it.code) }
            }
        }
    }

    @Test
    fun `one that says its request a byte at a time is ended`() {
        Tunnel(lookup, Tunnel.Limits(headMs = 600)) { _, _ -> true }.use { tunnel ->
            Socket("127.0.0.1", tunnel.port).use { slow ->
                val until = System.nanoTime() + 5_000_000_000
                var cut = false
                while (!cut && System.nanoTime() < until) {
                    cut = runCatching { slow.getOutputStream().write('C'.code) }.isFailure || ended(slow, 100)
                }
                assertTrue(cut)
            }
        }
    }

    @Test
    fun `a tunnel nobody uses any more is closed`() {
        val ca = TestCa()
        FakeControlNode(ca, tls = ca.serverContext(name)).use { node ->
            Tunnel(lookup, Tunnel.Limits(idleMs = 400)) { host, _ -> host == name }.use { tunnel ->
                Socket("127.0.0.1", tunnel.port).use { s ->
                    s.getOutputStream().write("CONNECT $name:${java.net.URI(node.url).port} HTTP/1.1\r\n\r\n".toByteArray())
                    s.soTimeout = 3_000
                    val said = ByteArray(39)
                    var n = 0
                    while (n < said.size) n += s.getInputStream().read(said, n, said.size - n).also { check(it > 0) }
                    assertTrue(said.decodeToString().startsWith("HTTP/1.1 200"))
                    assertTrue(ended(s, 4_000))
                }
            }
        }
    }
}
