package io.github.derlocke_ng.kiwi.core

import com.sun.net.httpserver.HttpsConfigurator
import com.sun.net.httpserver.HttpsServer
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class PageFileTest {
    private val ca = TestCa()
    private val other = TestCa("someone else's CA")
    private val servers = mutableListOf<HttpsServer>()
    private val cookies = mutableListOf<String?>()

    @After
    fun stop() = servers.forEach { it.stop(0) }

    /** A page of the network at https://localhost:PORT, signed by [by]; [answer] writes what each path gives. */
    private fun serve(by: TestCa = ca, answer: (path: String, ex: com.sun.net.httpserver.HttpExchange) -> Unit): String {
        val server = HttpsServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.httpsConfigurator = HttpsConfigurator(by.serverContext("localhost"))
        server.createContext("/") { ex ->
            cookies += ex.requestHeaders.getFirst("Cookie")
            answer(ex.requestURI.path, ex)
            ex.close()
        }
        server.start()
        servers += server
        return "https://localhost:${server.address.port}"
    }

    private fun file(ofNetwork: (String) -> Boolean = { it == "localhost" }) =
        PageFile(Lookup(), ofNetwork) { host, chain -> isOfFleet(ca.pem, chain, host) }

    @Test
    fun `a file of a page of the network comes with its name and the page's cookies`() {
        val body = ByteArray(200_000) { (it % 251).toByte() }
        val at = serve { path, ex ->
            when (path) {
                "/s/abc/download" -> {
                    ex.responseHeaders.add("Location", "/files/report.pdf")
                    ex.sendResponseHeaders(302, -1)
                }
                else -> {
                    ex.responseHeaders.add("Content-Type", "application/pdf")
                    ex.responseHeaders.add("Content-Disposition", "attachment; filename=\"report.pdf\"")
                    ex.sendResponseHeaders(200, body.size.toLong())
                    ex.responseBody.write(body)
                }
            }
        }
        val out = ByteArrayOutputStream()
        var seen: Pair<String, String>? = null
        val got = file().fetch("$at/s/abc/download", { "session=42" }, "Kiwi", { type, disposition -> seen = type to disposition; out })
        assertEquals(body.size.toLong(), got.bytes)
        assertArrayEquals(body, out.toByteArray())
        assertEquals("application/pdf" to "attachment; filename=\"report.pdf\"", seen)
        assertEquals(listOf<String?>("session=42", "session=42"), cookies)
        assertEquals("report.pdf", PageFile.nameOf(got.disposition, "$at/s/abc/download"))
    }

    @Test
    fun `a page whose certificate another CA signed gets nothing, not even the cookies`() {
        val at = serve(by = other) { _, ex -> ex.sendResponseHeaders(200, 2); ex.responseBody.write("hi".toByteArray()) }
        val refused = assertThrows(PageFile.Refused::class.java) { file().fetch("$at/x", { "session=42" }, null, { _, _ -> ByteArrayOutputStream() }) }
        assertEquals(PageFile.Why.NotTrusted, refused.why)
        assertEquals(emptyList<String?>(), cookies)
    }

    @Test
    fun `a name outside the network and plain http are never asked`() {
        assertEquals(PageFile.Why.NotOfNetwork, assertThrows(PageFile.Refused::class.java) { file { false }.fetch("https://localhost:1/x", { null }, null, { _, _ -> ByteArrayOutputStream() }) }.why)
        assertEquals(PageFile.Why.NotOfNetwork, assertThrows(PageFile.Refused::class.java) { file().fetch("http://localhost:1/x", { null }, null, { _, _ -> ByteArrayOutputStream() }) }.why)
    }

    @Test
    fun `a redirect out of the network is not followed`() {
        val at = serve { _, ex ->
            ex.responseHeaders.add("Location", "https://example.org/file")
            ex.sendResponseHeaders(302, -1)
        }
        assertEquals(PageFile.Why.NotOfNetwork, assertThrows(PageFile.Refused::class.java) { file().fetch("$at/x", { "s=1" }, null, { _, _ -> ByteArrayOutputStream() }) }.why)
    }

    @Test
    fun `an error page is no file`() {
        val at = serve { _, ex -> ex.sendResponseHeaders(404, 3); ex.responseBody.write("no!".toByteArray()) }
        var opened = false
        assertEquals(PageFile.Why.Answer, assertThrows(PageFile.Refused::class.java) { file().fetch("$at/x", { null }, null, { _, _ -> opened = true; ByteArrayOutputStream() }) }.why)
        assertEquals(false, opened)
    }

    @Test
    fun `the name is the answer's, else the address's, and never a path or a hidden file`() {
        assertEquals("Prüfung 1.pdf", PageFile.nameOf("attachment; filename*=UTF-8''Pr%C3%BCfung%201.pdf; filename=\"x.pdf\"", "https://a/b"))
        assertEquals("notes.txt", PageFile.nameOf("attachment; filename=\"../../notes.txt\"", "https://a/b"))
        assertEquals("pihole.tar.gz", PageFile.nameOf("", "https://pi.home/admin/pihole.tar.gz?x=1"))
        assertEquals("env", PageFile.nameOf("attachment; filename=\".env\"", "https://a/"))
        assertEquals("download", PageFile.nameOf("", "https://a/"))
        assertEquals("a b.txt", PageFile.nameOf("", "https://a/a%20b.txt"))
        assertNull(PageFile.hostOf("http://a/b"))
    }
}
