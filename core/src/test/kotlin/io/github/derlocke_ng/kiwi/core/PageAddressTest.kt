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
}
