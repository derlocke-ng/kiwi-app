package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.InetSocketAddress

/** The spare control node (kiwi-server, docs/design/control-twice.md): two machines, two names, and Kiwi goes where the control node is. */
class SpareTest {
    private val ca = TestCa()
    private val key = AgeKey.new()
    private val lookup = Lookup(own = { name -> arrayOf(InetAddress.getByName(if (name.startsWith("control-spare.")) "127.0.0.2" else "127.0.0.1")) })

    /** `control.kiwi.test` and `control-spare.kiwi.test`, each a machine of its own that knows this phone. */
    private fun both(block: (first: FakeControlNode, second: FakeControlNode, me: Membership) -> Unit) {
        FakeControlNode(ca, tls = ca.serverContext("control.kiwi.test")).use { first ->
            FakeControlNode(ca, tls = ca.serverContext("control-spare.kiwi.test"), at = InetSocketAddress("127.0.0.2", first.port)).use { second ->
                listOf(first, second).forEach { it.controllers["phone"] = key.public }
                block(first, second, Membership("https://control.kiwi.test:${first.port}", "phone", "", ca.pem))
            }
        }
    }

    private fun FakeControlNode.spareUrl() = "https://control-spare.kiwi.test:$port"

    private fun problem(block: () -> Unit): Problem = assertThrows(KiwiException::class.java) { block() }.problem

    @Test
    fun `the two names, and nothing else`() {
        assertEquals("https://control-spare.kiwi.test", Spare.other("https://control.kiwi.test"))
        assertEquals("https://control.kiwi.test:8443", Spare.other("https://control-spare.kiwi.test:8443"))
        assertNull(Spare.other("https://192.168.1.20:8443"))
        assertNull(Spare.other("http://control.kiwi.test"))
        fun said(url: String) = """{"error": "not-in-charge", "charge": "quince", "url": "$url"}"""
        assertEquals("https://control-spare.kiwi.test", Spare.sentTo("https://control.kiwi.test", said("https://control-spare.kiwi.test/")))
        listOf("https://evil.example", "https://control-spare.kiwi.test.evil.example", "http://control-spare.kiwi.test", "https://control.kiwi.test", "https://control-spare.kiwi.test@evil.example").forEach {
            assertNull(it, Spare.sentTo("https://control.kiwi.test", said(it)))
        }
        assertNull(Spare.sentTo("https://control.kiwi.test", """{"error": "taking-over", "url": "https://control-spare.kiwi.test"}"""))
        assertNull(Spare.sentTo("https://control.kiwi.test", "<html>"))
        // it was off while the other took over, and knows no address: the other name
        assertEquals("https://control-spare.kiwi.test", Spare.sentTo("https://control.kiwi.test", said("")))
        assertNull(Spare.sentTo("https://10.0.0.7:8743", said("")))
    }

    @Test
    fun `a replaced control node is left for the one in charge, a change is made once and there`() = both { first, second, me ->
        val api = Controller.login(me, key, lookup)
        assertEquals(200, api.call("GET", "/api/fleet/revision").status)
        assertTrue(second.requests.isEmpty())
        first.chargeAt = first.spareUrl()
        val id = Jobs.start(api, "apply", listOf("papaya"))
        assertEquals(setOf(id), second.jobs.keys)
        assertTrue(first.jobs.isEmpty())
        assertEquals(first.spareUrl(), api.base)
        // from now on nothing is asked at the old one
        val before = first.requests.size
        assertEquals("apply", Jobs.get(api, id).action)
        assertEquals(before, first.requests.size)
        // the names change places: back to its own
        first.chargeAt = null
        second.chargeAt = me.url
        assertEquals(200, api.call("GET", "/api/fleet/revision").status)
        assertEquals(me.url, api.base)
    }

    @Test
    fun `the phone's own key does not go on to the other control node by itself`() = both { first, second, me ->
        val api = Controller.login(me, key, lookup)
        val at = "/api/credential-reset"
        first.inTurn[at] = java.util.concurrent.ConcurrentLinkedQueue(
            listOf(409 to """{"error": "closed", "closed": true}""", 409 to """{"error": "not-in-charge", "charge": "quince", "url": "${first.spareUrl()}"}"""),
        )
        assertEquals(Problem.NotInCharge, problem { CredentialReset.ask(api, key) })
        assertEquals(1, first.came.count { key.secret in it.second })
        assertTrue(second.came.none { it.first == at })
    }

    @Test
    fun `a login begins at the replaced one and ends at the other, its renewal too`() = both { first, second, me ->
        first.chargeAt = first.spareUrl()
        val api = Controller.login(me, key, lookup)
        assertEquals(first.spareUrl(), api.base)
        api.token = "ended"
        assertEquals(200, api.call("GET", "/api/fleet/revision").status)
        assertTrue(first.tokens.isEmpty())
        assertTrue(second.tokens.isNotEmpty())
    }

    @Test
    fun `sent elsewhere, or both not in charge, Kiwi stays and says so`() = both { first, second, me ->
        val api = Controller.login(me, key, lookup)
        first.chargeAt = "https://control-spare.evil.example"
        assertEquals(Problem.NotInCharge, problem { api.call("GET", "/api/fleet/revision") })
        assertEquals(me.url, api.base)
        assertTrue(second.requests.isEmpty())
        first.chargeAt = first.spareUrl()
        second.chargeAt = me.url
        assertEquals(Problem.NotInCharge, problem { api.call("GET", "/api/fleet/revision") })
    }

    @Test
    fun `the spare says its copy's age, takes over with the password, and is the control node then`() = both { first, second, me ->
        assertEquals(OtherName.Control, Spare.look(me, lookup))
        second.chargeAt = me.url
        assertEquals(OtherName.Waits(SpareSeen("quince", 1766398320)), Spare.look(me, lookup))
        second.copyAt = "null"
        assertEquals(OtherName.Waits(SpareSeen("quince", null)), Spare.look(me, lookup))
        second.copyAt = "1766398320.52"
        assertEquals(OtherName.Waits(SpareSeen("quince", 1766398320)), Spare.look(me, lookup))

        assertEquals(Problem.WrongPassword, problem { Spare.take(me, "wrong", false, lookup) })
        second.takeSteps += """"taking": true, "step": "Asking damson", "error": "", "busy": """""
        second.takeSteps += """"taking": false, "step": "", "error": "damson answers and does not hand over: an apply runs", "busy": "busy""""
        val going = Spare.take(me, "right", false, lookup)
        assertEquals(TakeStep("Asking damson", "", false), going.how())
        assertEquals(TakeStep("", "damson answers and does not hand over: an apply runs", true), going.how())
        val anyway = Spare.take(me, "right", true, lookup)
        assertTrue("\"anyway\":true" in second.takes.last())
        assertFalse("\"anyway\":true" in second.takes[1])
        assertNull(anyway.how())
        assertEquals(OtherName.Control, Spare.look(me, lookup))
        assertTrue(first.requests.isEmpty())
    }

    @Test
    fun `a network without a spare, or a first machine by its address, has none`() {
        FakeControlNode(ca, tls = ca.serverContext("control.kiwi.test")).use { only ->
            assertNull(Spare.look(Membership("https://control.kiwi.test:${only.port}", "phone", "", ca.pem), lookup))
            assertNull(Spare.look(Membership(only.url, "phone", "", ca.pem), lookup))
        }
    }

    @Test
    fun `one that asks first whether it was replaced is waited for`() {
        assertEquals(Problem.NoAnswer, problem {
            FakeControlNode(ca).use { node ->
                node.controllers["phone"] = key.public
                val api = Controller.login(Membership(node.url, "phone", "", ca.pem), key)
                node.asksFirst = true
                api.call("GET", "/api/fleet/revision")
            }
        })
    }
}
