package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountsTest {
    private fun problem(block: () -> Unit): KiwiException = assertThrows(KiwiException::class.java) { block() }

    private fun loggedIn(node: FakeControlNode): ControlApi {
        val invite = Invite.parse(node.newInvite())
        val key = AgeKey.new()
        return Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
    }

    // as kiwi-server's accounts_view gives it, shortened
    private val view = """
        {"available": true,
         "people": [{"name": "anna", "display": "Anna", "jabber": false, "games": true, "admin": true, "computers": false},
                    {"name": "ben", "display": "", "jabber": true, "games": false, "admin": false, "computers": true},
                    {"name": "", "display": "nobody"}],
         "invites": [{"hint": "GH", "note": "for Clara", "used": 0, "uses": 1, "until": 1796000000.5, "live": true},
                     {"hint": "XY", "note": "", "used": 2, "uses": 2, "until": 1790000000, "live": false}],
         "waiting": [{"hint": "r1", "name": "dora", "why": "Ben's sister", "at": 1795000000, "state": "waiting"}],
         "jabber": {"waiting": [{"hint": "j1", "name": "eve", "why": "a friend", "at": 1795000100, "state": "waiting"}],
                    "invites": [{"hint": "JK", "note": "", "used": 1, "uses": 3, "live": true}]},
         "error": null}
    """

    @Test
    fun `the Accounts page is read`() {
        FakeControlNode().use { node ->
            node.accounts = view
            val seen = Accounts.read(loggedIn(node))
            assertTrue(seen.available)
            assertEquals(listOf(Person("anna", "Anna", true, false, true, false), Person("ben", "ben", false, true, false, true)), seen.people)
            assertEquals(InviteCode("GH", "for Clara", 0, 1, 1796000000L, true), seen.invites[0])
            assertFalse(seen.invites[1].live)
            assertEquals(listOf(Request("r1", "dora", "Ben's sister", 1795000000L)), seen.waiting)
            assertNull(seen.error)
            assertEquals(JabberView(listOf(Request("j1", "eve", "a friend", 1795000100L)), listOf(InviteCode("JK", "", 1, 3, null, true))), seen.jabber)
        }
    }

    @Test
    fun `its buttons are the control node's, and what it shows once is handed on`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            val code = Accounts.invite(api, "for Clara", uses = 99, days = 0)!!
            assertEquals("ABCD-EFGH", code.value)
            assertEquals("It is shown this once.", code.note)
            // the code is in no text made for a log
            assertFalse(code.toString().contains("ABCD"))
            assertEquals(listOf("invite", "", "", "for Clara", "50", "1"), node.accountOps.last())

            assertNull(Accounts.accept(api, "r1"))
            assertNull(Accounts.deny(api, "r2"))
            assertNull(Accounts.withdraw(api, "GH"))
            assertEquals("https://id.gate.home/reset/x", Accounts.create(api, "clara")!!.value)
            assertEquals("https://id.gate.home/reset/x", Accounts.link(api, "anna")!!.value)
            Accounts.member(api, "admins", "ben", true)
            Accounts.member(api, "computers", "anna", false)
            Accounts.delete(api, "dora")
            assertEquals("ABCD-EFGH", Accounts.invite(api, "", 3, 30, jabber = true)!!.value)
            Accounts.accept(api, "j1", jabber = true)
            assertEquals(listOf("jabber-invite", "jabber-accept"), node.accountOps.takeLast(2).map { it[0] })
            node.accountOps.removeAt(node.accountOps.size - 1)
            node.accountOps.removeAt(node.accountOps.size - 1)
            assertEquals(
                listOf("invite", "accept r1", "deny r2", "revoke GH", "create clara", "link anna", "admins ben on", "computers anna off", "delete dora"),
                node.accountOps.map { (listOf(it[0]) + it.subList(1, 4).filter { p -> p.isNotEmpty() }).joinToString(" ") }.map { it.replace(" for Clara", "") },
            )

            val taken = problem { Accounts.create(api, "taken") }
            assertEquals(Problem.Refused, taken.problem)
            assertEquals("an account called taken exists already", taken.detail)
            assertEquals(Problem.BadName, problem { Accounts.create(api, "Anna Smith") }.problem)
        }
    }

    @Test
    fun `an older control node and a stale token are told apart`() {
        FakeControlNode(old = true).use { node -> assertEquals(Problem.OldControlNode, problem { Accounts.read(loggedIn(node)) }.problem) }
        FakeControlNode().use { node ->
            val api = loggedIn(node).apply { token = "gone" }
            assertEquals(Problem.LoggedOut, problem { Accounts.read(api) }.problem)
        }
    }
}
