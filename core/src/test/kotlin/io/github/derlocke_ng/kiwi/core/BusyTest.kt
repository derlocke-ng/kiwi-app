package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** "A job is running" (kiwi-server 1276): said at once with nothing done, so asked again after the time it names. */
class BusyTest {
    private fun loggedIn(node: FakeControlNode): ControlApi {
        val invite = Invite.parse(node.newInvite())
        val key = AgeKey.new()
        return Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
    }

    @Test
    fun `a read and a change are asked again once the control node takes them`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            node.busy = 1
            node.requests.clear()
            assertEquals(200, api.call("GET", "/api/fleet/revision").status)
            assertEquals(listOf("GET /api/fleet/revision", "GET /api/fleet/revision"), node.requests.toList())
            node.busy = 2
            node.requests.clear()
            assertEquals(200, api.call("POST", "/api/watch").status)
            assertEquals(3, node.requests.count { it == "POST /api/watch" })
        }
    }

    @Test
    fun `a job that goes on and on has its sentence in the end`() {
        val most = busyMostMs
        busyMostMs = 2_500
        try {
            FakeControlNode().use { node ->
                val api = loggedIn(node)
                node.busy = 100
                val answer = api.call("GET", "/api/fleet/revision")
                assertEquals(503, answer.status)
                assertEquals("A job is running: try again in a moment.", answer.text("error"))
                assertTrue(node.busy in 96..98)
            }
        } finally {
            busyMostMs = most
        }
    }
}
