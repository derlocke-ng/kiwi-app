package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

/** The way home and back: the masters keep the phone until the node proved itself and each of them took its ticket. */
class HomingTest {
    private fun key(n: Int): String = Base64.getEncoder().encodeToString(ByteArray(32) { n.toByte() })
    private val now = 1766617200L
    private val a = MasterAt(key(2), "10.8.0.1", "10.8.0.1")
    private val b = MasterAt(key(4), "10.8.0.2", "10.9.0.2")
    private val wire = Wire.parse(
        """
        [Interface]
        PrivateKey = ${key(1)}
        Address = 10.8.3.4/16
        DNS = 10.8.0.1, 10.9.0.2

        [Peer]
        PublicKey = ${key(2)}
        PresharedKey = ${key(3)}
        AllowedIPs = 10.8.0.0/16
        Endpoint = vpn.example.org:51820

        [Peer]
        PublicKey = ${key(4)}
        AllowedIPs = 10.9.0.0/16
        Endpoint = vpn-b.example.org:51820
        """.trimIndent(),
    ).with(OneAddress("10.8.0.0/16", listOf(a, b), "10.8.254.53"))
    private val node = HomeNode("mango", key(11), key(12), "10.8.0.5", "192.168.1.2:51830")
    private fun ticket(ask: String) = Ticket(ask, "10.8.3.4", now + 3600, listOf("10.8.0.5"), "5f".repeat(32))
    private val tickets = listOf(ticket("10.8.0.1"), ticket("10.9.0.2"))

    private inner class Ways(val silent: Set<String> = emptySet(), val silentAtHome: Set<String> = emptySet(), val refuses: String = "") : HomeWays {
        val did = mutableListOf<String>()
        private var home = false
        override fun up(text: String) {
            home = text == wire.athome(node)
            did += if (home) "home" else if (text == wire.trying(node, 1)) "trying" else if (text == wire.text(1)) "masters" else "?"
        }
        override fun there(address: String, full: Boolean) = address !in if (home) silentAtHome else silent
        override fun hand(server: String, ticket: Ticket, node: HomeNode): Handed {
            did += "ticket $server"
            return if (server == refuses) Handed(no = "signature") else Handed(seconds = 3600)
        }
    }

    @Test
    fun `the node is tried, each master has its ticket, the one in use last, then the node carries the phone`() {
        val ways = Ways()
        assertEquals(setOf(0, 1), Homing(ways).arrive(wire, 1, node, tickets, now))
        assertEquals(listOf("trying", "ticket 10.8.0.1", "ticket 10.8.0.2", "home"), ways.did)
    }

    @Test
    fun `whatever fails, the masters have the phone again`() {
        val nobody = Ways(silent = setOf("10.8.0.5"))
        assertNull(Homing(nobody).arrive(wire, 1, node, tickets, now))
        assertEquals(listOf("trying", "masters"), nobody.did)
        val refused = Ways(refuses = "10.8.0.2")
        assertNull(Homing(refused).arrive(wire, 1, node, tickets, now))
        assertEquals("masters", refused.did.last())
        assertFalse("home" in refused.did)
        val stuck = Ways(silentAtHome = setOf("10.8.0.1", "10.8.0.2"))
        assertNull(Homing(stuck).arrive(wire, 1, node, tickets, now))
        assertEquals(listOf("home", "masters"), stuck.did.takeLast(2))
        val cut = Ways(silent = setOf("10.8.0.1", "10.8.0.2"))
        assertNull(Homing(cut).arrive(wire, 1, node, tickets, now))
        assertEquals(listOf("trying", "masters"), cut.did)
    }

    @Test
    fun `a master that is silent holds nobody up, a ticket that is missing does`() {
        val ways = Ways(silent = setOf("10.8.0.1"))
        assertEquals(setOf(1), Homing(ways).arrive(wire, 1, node, tickets, now))
        assertEquals(listOf("trying", "ticket 10.8.0.2", "home"), ways.did)
        val none = Ways()
        assertNull(Homing(none).arrive(wire, 1, node, tickets.take(1), now))
        assertEquals(emptyList<String>(), none.did)
    }

    @Test
    fun `a newer ticket goes to those that took one, and one that says no is come to anew`() {
        val ways = Ways()
        assertTrue(Homing(ways).renew(wire, node, tickets, setOf(1), now))
        assertEquals(listOf("ticket 10.8.0.2"), ways.did)
        assertFalse(Homing(Ways(refuses = "10.8.0.2")).renew(wire, node, tickets, setOf(0, 1), now))
    }

    @Test
    fun `sent and nothing back is asked, and after five seconds the node is in doubt`() {
        val s = HomeSilence()
        assertEquals(HomeSilence.Said.Fine, s.note(100, 100, 0))
        assertEquals(HomeSilence.Said.Fine, s.note(132, 100, 500))
        assertEquals(HomeSilence.Said.Ask, s.note(400, 100, 1_000))
        assertEquals(HomeSilence.Said.Ask, s.note(500, 100, 3_000))
        assertEquals(HomeSilence.Said.Ask, s.note(500, 100, 5_500))
        assertEquals(HomeSilence.Said.Doubt, s.note(500, 100, 6_000))
        var asked = 0
        assertTrue(s.gone { asked++; false })
        assertEquals(2, asked)
        assertEquals(HomeSilence.Said.Fine, s.note(600, 300, 6_500))
        // slept in between: asked before it is given up
        assertEquals(HomeSilence.Said.Ask, s.note(900, 300, 7_000))
        assertEquals(HomeSilence.Said.Ask, s.note(900, 300, 90_000))
    }

    @Test
    fun `traffic that goes one way only does not leave a node that answers a ping`() {
        val s = HomeSilence()
        var sent = 0L
        var got = 0L
        s.note(sent, got, 0)
        // every look sends more; the pings asked meanwhile get lost, all but the last word
        for (at in 500L..60_000L step 500L) {
            sent += 1_000
            if (s.note(sent, got, at) == HomeSilence.Said.Doubt) assertFalse(s.gone { got += 128; true })
        }
        assertTrue(got > 0)
        // the first of the two may be lost as well
        var second = false
        assertFalse(s.gone { second.also { second = true } })
    }

    @Test
    fun `the question is signed, and an answer counts only for it`() {
        val ask = NearAsk.of(wire)!!
        val mine = NearAsk(WireKey.publicOf(key(1)), key(3)) { 1766617200 }
        val head = mine.headers("ab".repeat(16))
        assertEquals("1766617200", head["X-Kiwi-Time"])
        assertEquals(WireKey.publicOf(key(1)), head["X-Kiwi-Key"])
        // worked out with the protocol's own words, beside the code
        fun mac(k: ByteArray, text: String) = javax.crypto.Mac.getInstance("HmacSHA256").apply { init(javax.crypto.spec.SecretKeySpec(k, "HmacSHA256")) }.doFinal(text.toByteArray())
        fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
        val p = ByteArray(32) { 3 }
        val k = mac(p, "kiwi-near")
        assertEquals(hex(mac(k, "kiwi-near-ask\n${head["X-Kiwi-Key"]}\n1766617200\n" + "ab".repeat(16))), head["X-Kiwi-Sign"])
        assertEquals(Base64.getEncoder().encodeToString(mac(p, "kiwi-near-psk\n" + key(11))), ask.psk(key(11)))
        val body = "mango".toByteArray()
        val sign = hex(mac(k, "kiwi-near-answer\n" + "ab".repeat(16) + "\n" + hex(java.security.MessageDigest.getInstance("SHA-256").digest(body))))
        assertTrue(ask.signed(body, sign, "ab".repeat(16)))
        assertFalse(ask.signed(body, sign, "cd".repeat(16)))
        assertFalse(ask.signed("lychee".toByteArray(), sign, "ab".repeat(16)))
        assertFalse(ask.signed(body, "", "ab".repeat(16)))
    }

    /** The control node's signature over [body], worked out beside the code. */
    private fun answered(headers: Map<String, String>, body: String): Signed {
        fun mac(k: ByteArray, text: String) = javax.crypto.Mac.getInstance("HmacSHA256").apply { init(javax.crypto.spec.SecretKeySpec(k, "HmacSHA256")) }.doFinal(text.toByteArray())
        fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
        val sum = hex(java.security.MessageDigest.getInstance("SHA-256").digest(body.toByteArray()))
        return Signed(200, body.toByteArray(), hex(mac(mac(ByteArray(32) { 3 }, "kiwi-near"), "kiwi-near-answer\n${headers["X-Kiwi-Nonce"]}\n$sum")))
    }

    private val said = "mango ${key(11)} - 10.8.0.5 192.168.1.2:51830 -\nhome 10.8.0.1 10.8.3.4 1766620800 10.8.0.5 ${"5f".repeat(32)}\n"

    /** Asked with [first] at the control node's name and a good answer at its spare's: how it ended, and who was asked. */
    private fun asked(first: () -> Signed): Pair<NearAsked, List<String>> {
        val who = mutableListOf<String>()
        val got = NearAsk.of(wire)!!.ask(NearAsk.urls("gate.home")) { url, headers ->
            who += url
            if (url == "https://control.gate.home") first() else answered(headers, said)
        }
        return got to who
    }

    @Test
    fun `a control node that was replaced, or does not answer, leads on to the spare`() {
        val both = listOf("https://control.gate.home", "https://control-spare.gate.home")
        listOf({ Signed(421) }, { throw KiwiException(Problem.NoAnswer) }).forEach { first ->
            val (got, who) = asked(first)
            assertEquals(both, who)
            assertEquals(listOf("mango"), got.said?.nodes?.map { it.name })
            assertEquals(1, got.said?.tickets?.size)
            assertEquals(NearAsk.EVERY_MS, got.againMs)
        }
        // nobody at all: soon again, and what is known stays
        assertEquals(NearAsked(null, NearAsk.SOON_MS), NearAsk.of(wire)!!.ask(both) { _, _ -> Signed(421) })
    }

    @Test
    fun `a closed store and too many questions keep what is known, and are asked later`() {
        listOf(Signed(503) to 60_000L, Signed(429, retryAfter = 60) to 60_000L, Signed(429, retryAfter = 120) to 120_000L, Signed(429) to 60_000L).forEach { (first, again) ->
            val (got, who) = asked { first }
            assertEquals(NearAsked(null, again), got)
            assertEquals(1, who.size)
        }
    }

    @Test
    fun `only a signed answer says something, an empty one that nothing is at home`() {
        assertEquals(NearAsked(null, NearAsk.EVERY_MS), asked { Signed(403) }.first)
        assertEquals(NearAsked(null, NearAsk.EVERY_MS), asked { Signed(200, said.toByteArray(), "00".repeat(32)) }.first)
        val none = NearAsk.of(wire)!!.ask(listOf("https://control.gate.home")) { _, headers -> answered(headers, "") }
        assertEquals(NearAsked(NearSaid(emptyList(), emptyList()), NearAsk.EVERY_MS), none)
    }
}
