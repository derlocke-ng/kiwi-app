package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/** What a role may not do is refused by its own error, and never taken for an ended login (kiwi-server's roles). */
class RolesTest {
    private fun login(node: FakeControlNode): ControlApi {
        val invite = Invite.parse(node.newInvite())
        val key = AgeKey.new()
        return Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
    }

    private fun problem(block: () -> Unit): Problem = assertThrows(KiwiException::class.java) { block() }.problem

    @Test
    fun `refused for the role, the login goes on`() {
        FakeControlNode().use { node ->
            val api = login(node)
            node.needs = "admin"
            assertEquals(Problem.AdminOnly, problem { Reading.network(api) })
            assertEquals(Problem.AdminOnly, problem { Devices.get(api, "pixel") })
            assertEquals(Problem.AdminOnly, problem { api.form("/run", listOf("action" to "apply")) })
            assertEquals(Problem.AdminOnly, problem { api.text("/api/jobs/20261222-100000-a1/log") })
            node.needs = "operator"
            assertEquals(Problem.OperatorOnly, problem { Jobs.start(api, "apply", listOf("papaya")) })
            node.needs = null
            assertEquals(200, api.call("GET", "/api/fleet/revision").status)
        }
    }

    @Test
    fun `who this phone is for, nobody yet, and a control node without roles`() {
        FakeControlNode().use { node ->
            val api = login(node)
            assertNull(Me.read(api))
            node.me = """{"role": null, "may": []}"""
            assertEquals(Me(null, emptySet()), Me.read(api))
            node.me = """{"role": "operator", "may": ["jobs", "updates"]}"""
            assertEquals(Me("operator", setOf("jobs", "updates")), Me.read(api))
            // restored, its accounts not asked yet: whose it is and no role, and no network password would do on the page
            node.me = """{"role": null, "may": [], "name": "pixel", "person": "mira", "login": {"by": "controller", "name": "mira"}, "account_login": true, "password": {"taken": false, "why": ""}, "waits": "accounts"}"""
            assertEquals(Me(null, emptySet(), "mira", "mira", byAccount = true, waitsForAccounts = true), Me.read(api))
            node.me = """{"role": null, "may": [], "name": "pixel", "person": "", "login": {"by": "controller", "name": "pixel"}, "account_login": false, "password": {"taken": true, "why": "daily"}}"""
            assertEquals(Me(null, emptySet(), "pixel", "", false), Me.read(api))
        }
    }
}
