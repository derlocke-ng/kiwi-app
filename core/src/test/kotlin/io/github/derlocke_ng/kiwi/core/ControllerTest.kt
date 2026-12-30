package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class ControllerTest {
    private fun problem(block: () -> Unit): Problem = assertThrows(KiwiException::class.java) { block() }.problem

    @Test
    fun joinsAndLogsIn() {
        FakeControlNode().use { node ->
            val invite = Invite.parse(node.newInvite())
            val key = AgeKey.new()
            val fleet = Controller.fleetOf(invite)
            assertEquals(node.ca.pem, fleet.caPem)
            val me = Controller.join(invite, fleet, "phone", key)
            assertEquals("phone", me.name)
            assertEquals("0123456789abcdef", me.store)
            assertEquals(key.public, node.controllers["phone"])

            val api = Controller.login(me, key)
            val answer = api.call("GET", "/api/fleet/revision")
            assertEquals(200, answer.status)
            assertEquals("rev-for-phone", answer.text("revision"))
        }
    }

    @Test
    fun aStoreOfCombinedKeysGetsACombinedKey() {
        FakeControlNode().use { node ->
            node.combined = true
            val invite = Invite.parse(node.newInvite())
            val fleet = Controller.fleetOf(invite)
            assertTrue(fleet.combined)
            // a classic key is refused, and the invite stays
            val refused = assertThrows(KiwiException::class.java) { Controller.join(invite, fleet, "phone", AgeKey.new()) }
            assertEquals(Problem.InviteRefused, refused.problem)
            assertEquals("that key is classic and this store's keys are post-quantum", refused.detail)
            val key = AgeKey.new(combined = fleet.combined)
            val me = Controller.join(invite, fleet, "phone", key)
            assertEquals(key.public, node.controllers["phone"])
            assertEquals(200, Controller.login(me, key).call("GET", "/api/fleet/revision").status)
        }
        FakeControlNode().use { node -> assertFalse(Controller.fleetOf(Invite.parse(node.newInvite())).combined) }
    }

    @Test
    fun aTakenNameGetsANumber() {
        FakeControlNode().use { node ->
            node.controllers["phone"] = AgeKey.new().public
            val invite = Invite.parse(node.newInvite())
            val me = Controller.join(invite, Controller.fleetOf(invite), "phone", AgeKey.new())
            assertEquals("phone-2", me.name)
        }
    }

    @Test
    fun anInviteWorksOnce() {
        FakeControlNode().use { node ->
            val invite = Invite.parse(node.newInvite())
            val fleet = Controller.fleetOf(invite)
            Controller.join(invite, fleet, "phone", AgeKey.new())
            assertEquals(Problem.InviteRefused, problem { Controller.join(invite, fleet, "tablet", AgeKey.new()) })
        }
    }

    @Test
    fun sendsNothingToAnotherFleet() {
        // the address answers with another CA than the invite names
        FakeControlNode().use { node ->
            val other = TestCa("someone else")
            val link = node.newInvite().substringBeforeLast('.') + "." + sha256Hex(other.pem.toByteArray()).take(32)
            assertEquals(Problem.WrongFleet, problem { Controller.fleetOf(Invite.parse(link)) })
            assertEquals(listOf("GET /api/ca"), node.requests)
        }
    }

    @Test
    fun doesNotJoinThroughACertificateOfAnotherCa() {
        // the right CA is shown, but the connection is not the fleet's: the key and the code stay here
        val real = TestCa()
        FakeControlNode(ca = real, tlsFrom = TestCa("man in the middle")).use { node ->
            val invite = Invite.parse(node.newInvite())
            val fleet = Controller.fleetOf(invite)
            val e = assertThrows(KiwiException::class.java) { Controller.join(invite, fleet, "phone", AgeKey.new()) }
            assertEquals(Problem.NotTrusted, e.problem)
            assertTrue(e.detail, e.detail!!.contains("Exception"))
            assertFalse(node.requests.contains("POST /api/join"))
            assertTrue(node.controllers.isEmpty())
        }
    }

    @Test
    fun checksTheNameOfTheCertificate() {
        FakeControlNode().use { node ->
            val byAddress = node.url.replace("localhost", "127.0.0.1")
            val e = assertThrows(KiwiException::class.java) { ControlApi(byAddress, node.ca.pem).call("GET", "/api/ca") }
            assertEquals(Problem.NotTrusted, e.problem)
            assertEquals(200, ControlApi(node.url, node.ca.pem).call("GET", "/api/ca").status)
        }
    }

    @Test
    fun anExpiredCertificateIsNotTrusted() {
        val ca = TestCa()
        FakeControlNode(ca = ca, tls = ca.serverContext("localhost", expired = true)).use { node ->
            val e = assertThrows(KiwiException::class.java) { ControlApi(node.url, ca.pem).call("GET", "/api/ca") }
            assertEquals(Problem.NotTrusted, e.problem)
        }
    }

    @Test
    fun aCertificateNotMadeForAServerIsNotTrusted() {
        val ca = TestCa()
        FakeControlNode(ca = ca, tls = ca.serverContext("localhost", forServers = false)).use { node ->
            val e = assertThrows(KiwiException::class.java) { ControlApi(node.url, ca.pem).call("GET", "/api/ca") }
            assertEquals(Problem.NotTrusted, e.problem)
        }
    }

    @Test
    fun aCaThatIsNoCertificateIsNoControlNode() {
        assertEquals(Problem.NotAControlNode, problem { ControlApi("https://localhost:1", "not a certificate") })
        assertEquals(Problem.NotAControlNode, problem { ControlApi("https://localhost:1", "") })
    }

    @Test
    fun aNodeWithoutACaIsNoControlNode() {
        FakeControlNode(shownCa = null).use { node ->
            assertEquals(Problem.NotAControlNode, problem { Controller.fleetOf(Invite.parse(node.newInvite())) })
        }
    }

    @Test
    fun nothingAnswers() {
        val invite = Invite.parse("https://localhost:1/#join=abc.0123456789abcdef0123456789abcdef")
        val e = assertThrows(KiwiException::class.java) { Controller.fleetOf(invite) }
        assertEquals(Problem.NoAnswer, e.problem)
        assertTrue(e.detail, e.detail!!.startsWith("ConnectException"))
    }

    @Test
    fun aNameThePhoneDoesNotFind() {
        // .invalid never resolves (RFC 6761)
        val invite = Invite.parse("https://control.gate.invalid/#join=abc.0123456789abcdef0123456789abcdef")
        val e = assertThrows(KiwiException::class.java) { Controller.fleetOf(invite) }
        assertEquals(Problem.NoName, e.problem)
        assertTrue(e.detail, e.detail!!.contains("control.gate.invalid"))
    }

    @Test
    fun aBlankAddressIsToldApart() {
        // what a phone's resolver gave for a name of the network, and no DNS server to ask instead
        val blank = Lookup(own = { arrayOf(InetAddress.getByName("0.0.0.0")) })
        val e = assertThrows(KiwiException::class.java) { Controller.fleetOf(Invite.parse("https://control.gate.test/#join=abc.0123456789abcdef0123456789abcdef"), blank) }
        assertEquals(Problem.BlankAddress, e.problem)
    }

    @Test
    fun problemsOfTheAppItselfHaveNoDetail() {
        assertEquals(null, KiwiException(Problem.BadName).detail)
    }

    @Test
    fun refusesABadNameBeforeSending() {
        FakeControlNode().use { node ->
            val invite = Invite.parse(node.newInvite())
            val fleet = Controller.fleetOf(invite)
            assertEquals(Problem.BadName, problem { Controller.join(invite, fleet, "My Phone", AgeKey.new()) })
            assertFalse(node.requests.contains("POST /api/join"))
        }
    }

    @Test
    fun aRemovedControllerCannotLogIn() {
        FakeControlNode().use { node ->
            val invite = Invite.parse(node.newInvite())
            val key = AgeKey.new()
            val me = Controller.join(invite, Controller.fleetOf(invite), "phone", key)
            node.controllers.remove("phone")
            assertEquals(Problem.UnknownController, problem { Controller.login(me, key) })
        }
    }

    @Test
    fun `a closed store that keeps the list of controllers says nothing of this phone`() {
        FakeControlNode().use { node ->
            val invite = Invite.parse(node.newInvite())
            val key = AgeKey.new()
            val me = Controller.join(invite, Controller.fleetOf(invite), "phone", key)
            node.helloClosed = true
            assertEquals(Problem.StoreClosed, problem { Controller.login(me, key) })
            // a join that waits for its yes goes on waiting
            assertEquals(Hold.Waits, Controller.hold(me, Fingerprint.of(key.public)))
            node.helloClosed = false
            Controller.login(me, key)
        }
    }

    @Test
    fun `turned away before the control page is no removed controller and no ended login`() {
        FakeControlNode().use { node ->
            val invite = Invite.parse(node.newInvite())
            val key = AgeKey.new()
            val me = Controller.join(invite, Controller.fleetOf(invite), "phone", key)
            val api = Controller.login(me, key)
            node.vpnOnly = true
            assertEquals(Problem.VpnOnly, problem { Controller.login(me, key) })
            assertEquals(Problem.VpnOnly, problem { Reading.network(api) })
            assertEquals(Problem.VpnOnly, problem { api.form("/api/act", emptyList()) })
            assertEquals(Problem.VpnOnly, problem { api.text("/api/jobs/1/log?text=1") })
            assertEquals(Problem.VpnOnly, problem { api.stream("/api/v1/events", {}) { true } })
            // kiwi-server 2.366's page, by its mark alone, after a style of its own
            node.door = "<!doctype html><html><head><style>${"p{margin:0}".repeat(800)}</style><meta name='kiwi' content='vpn-only'></head><body>This page opens on the VPN only</body></html>"
            assertEquals(Problem.VpnOnly, problem { Controller.login(me, key) })
            node.door = "<!doctype html><html lang='en'><meta charset='utf-8'><title>Opens on the VPN only</title><h1>This page opens on the VPN only</h1></html>"
            assertEquals(Problem.VpnOnly, problem { Controller.login(me, key) })
            // any other refusal is none of it
            node.door = "<html><body>no</body></html>"
            assertEquals(Problem.BadAnswer, problem { Controller.login(me, key) })
            // on the VPN the same login goes on
            node.vpnOnly = false
            api.afresh()
            Reading.network(api)
        }
    }

    /** After a restart of the control node: its tokens are gone, and what a new one is asked of is not up yet. */
    @Test
    fun `a control node that starts is no ended login and no unknown phone`() {
        FakeControlNode().use { node ->
            val invite = Invite.parse(node.newInvite())
            val key = AgeKey.new()
            val me = Controller.join(invite, Controller.fleetOf(invite), "phone", key)
            val api = Controller.login(me, key)
            node.starting = true
            assertEquals(Problem.NoAnswer, problem { Controller.login(me, key) })
            assertEquals(Problem.NoAnswer, problem { Reading.network(api) })
            assertEquals(Problem.NoAnswer, problem { api.form("/api/act", emptyList()) })
            node.starting = false
            // the old token refused, and the login for a new one not answered yet
            node.forgetTokens()
            node.helloStarting = true
            assertEquals(Problem.NoAnswer, problem { Reading.network(api) })
            assertEquals(Problem.NoAnswer, problem { api.stream("/api/v1/events", {}) { true } })
            // up again: a new token, and nobody asked for anything
            node.helloStarting = false
            Reading.network(api)
            // this phone removed there: the login has ended
            node.forgetTokens()
            node.controllers.remove("phone")
            assertEquals(Problem.LoggedOut, problem { Reading.network(api) })
        }
    }

    /** kiwi-server 2.410 turns a login away when too many come at once: it knows this phone all the same. */
    @Test
    fun `a busy control node is asked again, and ends no login`() {
        FakeControlNode().use { node ->
            val invite = Invite.parse(node.newInvite())
            val key = AgeKey.new()
            val me = Controller.join(invite, Controller.fleetOf(invite), "phone", key)
            node.hellosTurnedAway = 1
            val api = Controller.login(me, key)
            // the same where a token is renewed
            node.forgetTokens()
            node.hellosTurnedAway = 1
            Reading.network(api)
            // busy for longer: said as it is, and the login is still there after it
            node.forgetTokens()
            node.hellosTurnedAway = 4
            assertEquals(Problem.Refused, problem { Reading.network(api) })
            Reading.network(api)
        }
    }

    @Test
    fun theWrongKeyDoesNotLogIn() {
        FakeControlNode().use { node ->
            val invite = Invite.parse(node.newInvite())
            val me = Controller.join(invite, Controller.fleetOf(invite), "phone", AgeKey.new())
            assertEquals(Problem.WrongKey, problem { Controller.login(me, AgeKey.new()) })
        }
    }

    @Test
    fun withoutATokenTheNodeAsksWho() {
        FakeControlNode().use { node ->
            assertEquals(401, ControlApi(node.url, node.ca.pem).call("GET", "/api/fleet/revision").status)
        }
    }

    @Test
    fun `an invite with an older kiwi-server's short mark is refused before anything is asked`() {
        FakeControlNode().use { node ->
            val link = node.newInvite().let { it.substringBeforeLast('.') + "." + it.substringAfterLast('.').take(8) }
            val e = assertThrows(KiwiException::class.java) { Controller.fleetOf(Invite.parse(link)) }
            assertEquals(Problem.OldInvite, e.problem)
            assertEquals(emptyList<String>(), node.requests)
        }
    }

    @Test
    fun `a login takes nothing but a token`() {
        FakeControlNode().use { node ->
            val phone = Phone(java.io.File(java.nio.file.Files.createTempDirectory("kiwi").toFile(), "controller.json"), FakeVault())
            val (me, key) = phone.join(node.newInvite(), "phone")
            for (other in listOf("""{"not":"a token"}""", "neither:this", "two\nlines", "")) {
                node.instead = other
                val asked = node.requests.size
                val e = org.junit.Assert.assertThrows(KiwiException::class.java) { Controller.login(me, key) }
                org.junit.Assert.assertEquals(Problem.BadAnswer, e.problem)
                org.junit.Assert.assertTrue(node.requests.drop(asked).none { "a token" in it.toString() })
            }
            node.instead = null
            Controller.login(me, key)
        }
    }

    @Test
    fun `a token with a line break is never sent`() {
        FakeControlNode().use { node ->
            val (me, key) = Phone(java.io.File(java.nio.file.Files.createTempDirectory("kiwi").toFile(), "controller.json"), FakeVault()).join(node.newInvite(), "phone")
            val api = Controller.login(me, key)
            val asked = node.requests.size
            api.token = "one\ntwo\nZm9vYmFy"
            val e = org.junit.Assert.assertThrows(Exception::class.java) { api.call("GET", "/api/machines") }
            org.junit.Assert.assertEquals(asked, node.requests.size)
            org.junit.Assert.assertFalse("Zm9vYmFy" in generateSequence<Throwable>(e) { it.cause }.joinToString { it.toString() })
        }
    }
}
