package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.InetSocketAddress

/** The control page got another name (kiwi-server 2.433, `page` in the answer to hello): the phone goes there, and joins nothing again. */
class PageAddressTest {
    private val ca = TestCa()
    private val key = AgeKey.new()
    private val lookup = Lookup(own = { name -> arrayOf(InetAddress.getByName(if (name == "page.kiwi.test") "127.0.0.2" else "127.0.0.1")) })

    /** The control node at its former name, and what serves the new one: itself once applied, here a server of its own. */
    private fun both(newCa: TestCa = ca, block: (old: FakeControlNode, new: FakeControlNode, me: Membership) -> Unit) {
        FakeControlNode(ca, tls = ca.serverContext("control.kiwi.test")).use { old ->
            FakeControlNode(newCa, tls = newCa.serverContext("page.kiwi.test"), at = InetSocketAddress("127.0.0.2", old.port)).use { new ->
                old.controllers["phone"] = key.public
                block(old, new, Membership("https://control.kiwi.test:${old.port}", "phone", "", ca.pem))
            }
        }
    }

    private fun FakeControlNode.there() = "https://page.kiwi.test:$port"

    @Test
    fun `an address and nothing else is taken`() {
        assertEquals("https://page.kiwi.test", PageAddress.of("https://page.kiwi.test/"))
        assertEquals("https://page.kiwi.test:8443", PageAddress.of("https://page.kiwi.test:8443"))
        listOf(null, "", "page.kiwi.test", "http://page.kiwi.test", "https://page.kiwi.test/login", "https://a@page.kiwi.test", "https://page.kiwi.test?x=1", "https://").forEach {
            assertNull(it, PageAddress.of(it))
        }
    }

    @Test
    fun `the new name is said at a login, taken once it answers there, and kept for later until then`() = both { old, new, me ->
        assertNull(Controller.login(me, key, lookup).page)
        old.page = new.there()
        val said = Controller.login(me, key, lookup).page
        assertEquals(new.there(), said)
        // not applied yet: nothing in charge answers there
        new.starting = true
        val waits = PageAddress.follow(me, said, lookup)!!
        assertEquals(me.copy(next = new.there()), waits)
        assertNull(PageAddress.follow(waits, said, lookup))
        assertNull(PageAddress.since(waits, lookup))
        new.starting = false
        assertEquals(me.copy(url = new.there()), PageAddress.follow(waits, said, lookup))
        assertEquals(me.copy(url = new.there()), PageAddress.since(waits, lookup))
        // there already, or back at the name before
        assertNull(PageAddress.follow(me.copy(url = new.there()), said, lookup))
        assertEquals(me, PageAddress.follow(waits, me.url, lookup))
        assertNull(PageAddress.follow(me, "", lookup))
    }

    @Test
    fun `a machine that is not in charge there, or has no certificate of the network, is no control page`() {
        both { _, new, me ->
            new.chargeAt = me.url
            assertFalse(PageAddress.answers(new.there(), me, lookup))
            new.chargeAt = null
            assertTrue(PageAddress.answers(new.there(), me, lookup))
            // a first machine's page: its setup steps say where it goes
            assertNull(PageAddress.follow(me.copy(pin = "x"), new.there(), lookup))
        }
        both(TestCa()) { _, new, me -> assertFalse(PageAddress.answers(new.there(), me, lookup)) }
    }

    @Test
    fun `a renewed token says the address anew`() = both { old, new, me ->
        val api = Controller.login(me, key, lookup)
        old.page = new.there()
        old.tokens.clear()
        assertEquals(200, api.call("GET", "/api/fleet/revision").status)
        assertEquals(new.there(), api.page)
    }

    @Test
    fun `the names a page may have by now are the network's own, above the one it had`() {
        assertEquals(listOf("https://control.internal", "https://control-spare.internal"), PageAddress.others("https://control.damson.internal"))
        assertEquals(
            listOf("https://control.b.home:8443", "https://control-spare.b.home:8443", "https://control.home:8443", "https://control-spare.home:8443"),
            PageAddress.others("https://page.b.home:8443"),
        )
        // a domain on the Internet: whoever holds it, never everybody under com
        assertEquals(listOf("https://control.example.com", "https://control-spare.example.com"), PageAddress.others("https://control.damson.example.com"))
        listOf("https://control.example.com", "https://192.168.1.5", "https://[fd00::5]", "https://control", "nothing").forEach { assertEquals(it, emptyList<String>(), PageAddress.others(it)) }
    }

    /** The page under `control.test` now, its former name gone from the network's DNS. */
    private fun renamed(newCa: TestCa = ca, block: (new: FakeControlNode, me: Membership) -> Unit) {
        FakeControlNode(newCa, tls = newCa.serverContext("control.test")).use { new ->
            new.controllers["phone"] = key.public
            block(new, Membership("https://control.kiwi.test:${new.port}", "phone", "", ca.pem))
        }
    }

    private fun only(name: String?) = Lookup(own = { if (it == name) arrayOf(InetAddress.getByName("127.0.0.1")) else throw java.net.UnknownHostException(it) })

    @Test
    fun `a phone that was off while the page got another name finds it, and logs in`() = renamed { new, me ->
        val names = only("control.test")
        assertEquals(Problem.NoName, org.junit.Assert.assertThrows(KiwiException::class.java) { Controller.login(me, key, names) }.problem)
        val found = PageAddress.find(me, names)
        assertEquals(me.copy(url = "https://control.test:${new.port}"), found)
        Controller.login(found!!, key, names)
        // at home, where only its address there is known
        val home = only(null).apply { beside.set("control.kiwi.test", listOf("127.0.0.1")) }
        assertEquals(found, PageAddress.find(me, home))
        // the one said before counts as well, wherever it is
        val said = me.copy(next = "https://control.test:${new.port}", url = "https://control.gone.example:${new.port}")
        assertEquals(said.copy(url = said.next!!, next = null), PageAddress.find(said, names))
        // not in charge there, a first machine, or nothing there
        new.chargeAt = me.url
        assertNull(PageAddress.find(me, names))
        new.chargeAt = null
        assertNull(PageAddress.find(me.copy(pin = "x"), names))
        assertNull(PageAddress.find(me, only(null)))
    }

    @Test
    fun `another network under that name is not taken`() = renamed(TestCa()) { _, me -> assertNull(PageAddress.find(me, only("control.test"))) }

    @Test
    fun `a closed Kiwi hears the new name while the former one still answers`() = both { old, new, me ->
        assertNull(PageAddress.heard(me, lookup))
        old.page = new.there()
        assertEquals(me.copy(url = new.there()), PageAddress.heard(me, lookup))
        assertTrue("without a login", old.requests.none { it.contains("hello") })
        new.starting = true
        assertEquals(me.copy(next = new.there()), PageAddress.heard(me, lookup))
        // the spare's name stands in for a while only
        old.page = Spare.other(me.url)
        assertNull(PageAddress.heard(me, lookup))
    }

    @Test
    fun `only the word that there is no such name counts as one`() {
        fun server(flags: Int, block: (java.net.InetAddress, Int) -> Unit) = java.net.DatagramSocket(0, InetAddress.getByName("127.0.0.1")).use { s ->
            Thread {
                runCatching {
                    val p = java.net.DatagramPacket(ByteArray(512), 512)
                    s.receive(p)
                    val back = p.data.copyOf(p.length).also { it[2] = 0x81.toByte(); it[3] = flags.toByte() }
                    s.send(java.net.DatagramPacket(back, back.size, p.socketAddress))
                }
            }.start()
            block(s.localAddress, s.localPort)
        }
        server(0x83) { at, port -> assertTrue(DnsQuery.noSuch("control.kiwi.test", at, port)) }
        server(0x80) { at, port -> assertFalse(DnsQuery.noSuch("control.kiwi.test", at, port)) }
        server(0x82) { at, port -> assertFalse("it failed, that says nothing", DnsQuery.noSuch("control.kiwi.test", at, port)) }
        // asked only of a server inside a network
        val asked = mutableListOf<String>()
        fun at(vararg servers: String) = Lookup(servers = { servers.map { InetAddress.getByName(it) } }, noSuch = { _, server -> asked += server.hostAddress; true })
        assertFalse(at("9.9.9.9").gone("control.kiwi.test"))
        assertTrue(at("9.9.9.9", "10.8.0.1").gone("control.kiwi.test"))
        assertEquals(listOf("10.8.0.1"), asked)
    }

    @Test
    fun `an address is taken as a person types it`() {
        for (typed in listOf("control.papaya.home", " https://Control.papaya.home/ ", "https://control.papaya.home/hosts/quince?tab=services", "http://control.papaya.home")) {
            assertEquals(typed, "https://control.papaya.home", PageAddress.typed(typed))
        }
        assertEquals("https://control.papaya.home:8443", PageAddress.typed("control.papaya.home:8443"))
        listOf("", "papaya", "a b.home", "someone@control.papaya.home", "control..home:x", "-control.home").forEach { assertNull(it, PageAddress.typed(it)) }
    }

    /** Both names lead to the control node, and the spare's answers first: a closed Kiwi kept that one (the trial, 30 Dec 2026). */
    @Test
    fun `the spare's name is taken only where no other one answers`() {
        FakeControlNode(ca, tls = ca.serverContext("control.test")).use { page ->
            FakeControlNode(ca, tls = ca.serverContext("control-spare.test"), at = InetSocketAddress("127.0.0.2", page.port)).use {
                val me = Membership("https://control.kiwi.test:${page.port}", "phone", "", ca.pem)
                fun names(control: Boolean) = Lookup(own = { name ->
                    when {
                        name == "control-spare.test" -> arrayOf(InetAddress.getByName("127.0.0.2"))
                        name == "control.test" && control -> { Thread.sleep(700); arrayOf(InetAddress.getByName("127.0.0.1")) }
                        else -> throw java.net.UnknownHostException(name)
                    }
                })
                assertEquals("https://control.test:${page.port}", PageAddress.find(me, names(control = true))?.url)
                assertEquals("https://control-spare.test:${page.port}", PageAddress.find(me, names(control = false))?.url)
            }
        }
    }
}
