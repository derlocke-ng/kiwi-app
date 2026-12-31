package io.github.derlocke_ng.kiwi.core

import com.sun.net.httpserver.HttpServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress

/** The starter stick's page as kiwi-server 2.450.0 has it, for the questions it asks and the answers it takes. */
class StickTest {
    private class Page(var status: Int = 200, var state: String) : AutoCloseable {
        val sent = mutableListOf<String>()
        var answer = 200
        var then: (() -> Unit)? = null
        private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { x ->
                val body = x.requestBody.readBytes().decodeToString()
                val (code, text) = if (x.requestMethod == "POST") {
                    sent += x.requestURI.path + " " + body
                    then?.invoke()
                    answer to "<html>said</html>"
                } else if (x.requestURI.path == "/state") status to state else 404 to "<html>"
                x.sendResponseHeaders(code, text.toByteArray().size.toLong())
                x.responseBody.use { it.write(text.toByteArray()) }
            }
            start()
        }
        val url = "http://127.0.0.1:${server.address.port}"
        override fun close() = server.stop(0)
    }

    private fun ask(n: String = "123", disks: String = """{"d":1,"label":"sda  500 GB  Samsung SSD 870"}""") =
        """{"state":"ask","n":"$n","message":"nothing was installed yet: the one disk here is not empty.\n  sda  500 GB  Samsung SSD 870: it holds Windows.","details":"","disks":[$disks]}"""

    private val two = """{"state":"choose","n":"77","message":"2 disks here.","details":"","disks":[{"d":1,"label":"sda  500 GB  Samsung"},{"d":2,"label":"nvme0n1  1000 GB  WD"}]}"""

    @Test
    fun `its QR code is known by its address and six characters`() {
        assertEquals("a1b2c3", Stick.code("http://kiwi.local/#code=A1B2C3"))
        assertEquals("a1b2c3", Stick.code(" http://kiwi.local/#code=a1b2c3\n"))
        for (other in listOf("http://kiwi.local/", "http://kiwi.local/#code=a1b2c", "http://kiwi.local/#code=a1b2cg", "http://kiwi.local.evil.example/#code=a1b2c3", "https://kiwi.local/#fp=abc")) assertNull(other, Stick.code(other))
        assertTrue(Scanned.of("http://kiwi.local/#code=a1b2c3") is Scanned.OfStick)
    }

    @Test
    fun `one disk is asked for by its name, and erased with the code and the question's number`() {
        Page(state = ask()).use { page ->
            val seen = Stick.look(url = page.url)
            assertEquals(Stick.Asks.Erase, seen.asks)
            assertEquals(listOf(Stick.Disk(1, "sda  500 GB  Samsung SSD 870")), seen.disks)
            assertEquals("sda  500 GB  Samsung SSD 870: it holds Windows.", seen.message[1])
            assertEquals(Stick.Answered.Installs, Stick.yes(seen, "a1b2c3", url = page.url))
            // (no disk's number where nothing was chosen)
            assertEquals(listOf("/erase n=123&code=a1b2c3"), page.sent)
        }
    }

    @Test
    fun `of several disks the chosen one goes along, and none but those shown`() {
        Page(state = two).use { page ->
            val seen = Stick.look(url = page.url)
            assertEquals(Stick.Asks.Choose, seen.asks)
            assertThrows(IllegalArgumentException::class.java) { Stick.yes(seen, "a1b2c3", url = page.url) }
            assertThrows(IllegalArgumentException::class.java) { Stick.yes(seen, "a1b2c3", Stick.Disk(3, "sdx"), url = page.url) }
            assertTrue(page.sent.isEmpty())
            Stick.yes(seen, "a1b2c3", seen.disks[1], url = page.url)
            assertEquals(listOf("/erase n=77&code=a1b2c3&d=2"), page.sent)
        }
    }

    @Test
    fun `a wrong code, another question by now and a locked stick are told apart`() {
        Page(state = ask()).use { page ->
            val seen = Stick.look(url = page.url)
            page.answer = 403
            assertEquals(Stick.Answered.WrongCode, Stick.yes(seen, "000000", url = page.url))
            page.then = { page.state = ask(n = "124") }
            assertEquals(Stick.Answered.AnotherQuestion, Stick.yes(seen, "a1b2c3", url = page.url))
            page.answer = 423
            assertEquals(Stick.Answered.Locked, Stick.yes(seen, "a1b2c3", url = page.url))
            page.status = 423
            assertTrue(Stick.look(url = page.url).locked)
        }
    }

    @Test
    fun `nothing is asked where the question is not whole, or it is no stick`() {
        Page(state = ask(n = "")).use { page ->
            assertEquals(Stick.Asks.Works, Stick.look(url = page.url).asks)
            page.state = ask(disks = "")
            assertEquals(Stick.Asks.Works, Stick.look(url = page.url).asks)
            page.state = """{"state":"info","n":"","message":"the install stopped: no disk","details":"line","disks":[]}"""
            assertEquals(Stick.Asks.Stopped, Stick.look(url = page.url).asks)
            assertThrows(IllegalArgumentException::class.java) { Stick.yes(Stick.look(url = page.url), "a1b2c3", url = page.url) }
            // the installed system answers there once it started
            page.state = "<html>Set up"
            assertEquals(Problem.NotAStick, assertThrows(KiwiException::class.java) { Stick.look(url = page.url) }.problem)
        }
        assertEquals(Problem.NoAnswer, assertThrows(KiwiException::class.java) { Stick.look(url = "http://127.0.0.1:1") }.problem)
        assertEquals(Problem.StickNotFound, assertThrows(KiwiException::class.java) { Stick.look(Lookup(own = { throw java.net.UnknownHostException(it) })) }.problem)
    }
}
