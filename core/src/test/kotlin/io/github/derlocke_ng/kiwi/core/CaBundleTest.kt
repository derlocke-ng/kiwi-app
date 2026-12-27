package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.cert.X509Certificate
import java.util.Base64

/** A rotation of the network's CA as kiwi-server's pull request 591 does it: overlap, Finish, Undo. */
class CaBundleTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun pem(cert: X509Certificate) = "-----BEGIN CERTIFICATE-----\n" +
        Base64.getMimeEncoder(64, "\n".toByteArray()).encodeToString(cert.encoded) + "\n-----END CERTIFICATE-----\n"

    private fun joined(node: FakeControlNode): Pair<Membership, AgeKey> {
        val invite = Invite.parse(node.newInvite())
        val key = AgeKey.new()
        return Controller.join(invite, Controller.fleetOf(invite), "phone", key) to key
    }

    /** The overlap: machines' chains end in the cross certificate, `/api/ca` shows the new CA, then the old one. */
    private fun begin(node: FakeControlNode, next: TestCa): String {
        node.serveWith(next.serverContext("localhost", above = listOf(node.ca.vouchFor(next))))
        node.shownCa = next.pem + node.ca.pem
        return node.shownCa!!
    }

    @Test
    fun `a phone follows the CA through a rotation, and after Finish trusts the new one alone`() {
        FakeControlNode().use { node ->
            val (me, key) = joined(node)
            val old = node.ca
            // the same name, as a rotation keeps it
            val next = TestCa()
            val bundle = begin(node, next)

            // the overlap: a phone that knows only the old CA still logs in, by the cross certificate
            val api = Controller.login(me, key)
            assertEquals(bundle, CaBundle.fresh(api, me.caPem))
            val during = me.copy(caPem = bundle)
            assertNull(CaBundle.fresh(Controller.login(during, key), during.caPem))

            // Finish: the new CA alone
            node.serveWith(next.serverContext("localhost"))
            node.shownCa = next.pem
            val stale = assertThrows(KiwiException::class.java) { Controller.login(me, key) }
            assertEquals(Problem.NotTrusted, stale.problem)
            val after = Controller.login(during, key)
            assertEquals(next.pem, CaBundle.fresh(after, during.caPem))
            Controller.login(during.copy(caPem = next.pem), key)

            // a session's trust changes in place: connections made after it are checked against the bundle
            val session = ControlApi(me.url, old.pem)
            session.trust(bundle)
            assertEquals(200, session.call("GET", "/api/ca").status)
        }
    }

    @Test
    fun `Undo leaves the old CA alone again, and the phone follows`() {
        FakeControlNode().use { node ->
            val (me, key) = joined(node)
            val bundle = begin(node, TestCa())
            node.serveWith(node.ca.serverContext("localhost"))
            node.shownCa = node.ca.pem
            assertEquals(node.ca.pem, CaBundle.fresh(Controller.login(me.copy(caPem = bundle), key), bundle))
        }
    }

    @Test
    fun `a CA put in place of the network's, one the old CA did not vouch for, or anything but CA certificates, is not taken`() {
        val old = TestCa()
        val next = TestCa()
        val other = TestCa("someone else's CA")
        val vouched = listOf(old.vouchFor(next))
        assertTrue(CaBundle.takes(old.pem, next.pem + old.pem, vouched))
        // the new CA without the old one's cross certificate, or with someone else's
        assertFalse(CaBundle.takes(old.pem, next.pem + old.pem, emptyList()))
        assertFalse(CaBundle.takes(old.pem, next.pem + old.pem, listOf(other.vouchFor(next))))
        assertFalse(CaBundle.takes(old.pem, other.pem + old.pem, vouched))
        // Finish and Undo bring in nothing new: nothing to vouch for
        assertTrue(CaBundle.takes(next.pem + old.pem, next.pem, emptyList()))
        assertTrue(CaBundle.takes(next.pem + old.pem, old.pem, emptyList()))
        assertFalse(CaBundle.takes(old.pem, other.pem, vouched))
        assertFalse(CaBundle.takes(old.pem, old.pem, vouched))
        // a server's certificate is no CA, even beside the trusted one
        assertFalse(CaBundle.takes(old.pem, pem(old.leaf("localhost")) + old.pem, vouched))
        assertFalse(CaBundle.takes(old.pem, "not a certificate", vouched))
        assertFalse(CaBundle.takes(old.pem, List(4) { TestCa().pem }.joinToString("") + old.pem, vouched))
    }

    @Test
    fun `whoever holds the control node's certificate still cannot bring in a CA of their own`() {
        FakeControlNode().use { node ->
            val (me, key) = joined(node)
            node.shownCa = TestCa().pem + node.ca.pem
            assertNull(CaBundle.fresh(Controller.login(me, key), me.caPem))
        }
    }

    @Test
    fun `after Finish a machine not applied yet still sends the cross certificate, and the new CA alone takes it`() {
        FakeControlNode().use { node ->
            val (me, key) = joined(node)
            // kiwi-server names a rotated CA anew
            val next = TestCa("kiwi test CA 2026-12-09")
            val bundle = begin(node, next)
            val during = me.copy(caPem = CaBundle.fresh(Controller.login(me, key), me.caPem)!!)
            assertEquals(bundle, during.caPem)
            // Finish: /api/ca shows the new CA alone, the control node still serves leaf and cross certificate
            node.shownCa = next.pem
            val after = during.copy(caPem = CaBundle.fresh(Controller.login(during, key), during.caPem)!!)
            assertEquals(next.pem, after.caPem)
            Controller.login(after, key)
            assertTrue(isOfFleet(next.pem, listOf(next.leaf("localhost"), node.ca.vouchFor(next)), "localhost"))
        }
    }

    @Test
    fun `served by someone else, the bundle is not even asked for`() {
        FakeControlNode().use { node ->
            val (me, key) = joined(node)
            val api = Controller.login(me, key)
            FakeControlNode(ca = TestCa("someone else's CA")).use { other ->
                val e = assertThrows(KiwiException::class.java) { CaBundle.fresh(ControlApi(other.url, me.caPem), me.caPem) }
                assertEquals(Problem.NotTrusted, e.problem)
            }
            assertNull(CaBundle.fresh(api, me.caPem))
        }
    }

    @Test
    fun `a page or a site during the overlap counts by the cross certificate in its chain, the new leaf alone only once the bundle is known`() {
        val old = TestCa()
        val next = TestCa()
        val leaf = next.leaf("cloud.papaya.home")
        val cross = old.vouchFor(next)
        assertTrue(isOfFleet(old.pem, listOf(leaf, cross), "cloud.papaya.home"))
        assertFalse(isOfFleet(old.pem, leaf, "cloud.papaya.home"))
        assertTrue(isOfFleet(next.pem + old.pem, leaf, "cloud.papaya.home"))
        assertFalse(isOfFleet(next.pem + old.pem, leaf, "vault.papaya.home"))
        // someone else's cross certificate vouches for nothing
        assertFalse(isOfFleet(old.pem, listOf(leaf, TestCa("someone else's CA").vouchFor(next)), "cloud.papaya.home"))
    }

    /** kiwi-server writes the domain a CA may sign for with a dot before it, which Java's and Android's own check refuses. */
    @Test
    fun `a cross certificate for one domain vouches for its names, with the dot or without, and for no others`() {
        val old = TestCa("old")
        val next = TestCa("next")
        val leaf = next.leaf("cloud.papaya.home")
        for (only in listOf(".papaya.home", "papaya.home")) {
            assertTrue(only, isOfFleet(old.pem, listOf(leaf, old.vouchFor(next, only)), "cloud.papaya.home"))
            // (Java's own check takes the dot by now, so this one is asked by itself)
            assertTrue(only, CrossPath.holds(listOf(leaf, old.vouchFor(next, only)), listOf(old.cert)))
            for (bad in listOf(
                listOf(next.leaf("cloud.elsewhere.example"), old.vouchFor(next, only)),
                listOf(next.leaf("cloudpapaya.home"), old.vouchFor(next, only)),
                listOf(leaf, TestCa("someone else's CA").vouchFor(next, only)),
                listOf(TestCa("third").leaf("cloud.papaya.home"), old.vouchFor(next, only)),
                listOf(next.leaf("cloud.papaya.home", expired = true), old.vouchFor(next, only)),
                listOf(leaf, old.leaf("next")),
                listOf(old.vouchFor(next, only)),
                emptyList(),
            )) assertFalse("$only $bad", CrossPath.holds(bad, listOf(old.cert)))
            val other = next.leaf("cloud.elsewhere.example")
            assertFalse(only, isOfFleet(old.pem, listOf(other, old.vouchFor(next, only)), "cloud.elsewhere.example"))
            // a name that only ends in the same letters is another domain
            val near = next.leaf("cloudpapaya.home")
            assertFalse(only, isOfFleet(old.pem, listOf(near, old.vouchFor(next, only)), "cloudpapaya.home"))
            // vouched for by a CA nobody trusts, or run out: nothing
            assertFalse(only, isOfFleet(old.pem, listOf(leaf, TestCa("someone else's CA").vouchFor(next, only)), "cloud.papaya.home"))
            assertFalse(only, isOfFleet(old.pem, listOf(next.leaf("cloud.papaya.home", expired = true), old.vouchFor(next, only)), "cloud.papaya.home"))
        }
    }

    @Test
    fun `the people's part keeps the bundle the status name shows`() {
        FakeControlNode().use { node ->
            val visitor = Visitor(File(folder.root, "network.json"))
            val visit = Visit(node.url, node.ca.pem)
            assertNull(visitor.fresh(visit))
            val bundle = begin(node, TestCa())
            val fresh = visitor.fresh(visit)!!
            assertEquals(bundle, fresh.caPem)
            // kept only when the network is still the one used
            assertNull(visitor.visit())
            visitor.keep(fresh)
            assertEquals(fresh, visitor.visit())
        }
    }
}
