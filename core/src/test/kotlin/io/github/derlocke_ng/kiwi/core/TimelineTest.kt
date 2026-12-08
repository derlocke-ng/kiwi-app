package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineTest {
    private fun loggedIn(node: FakeControlNode): ControlApi {
        val invite = Invite.parse(node.newInvite())
        val fleet = Controller.fleetOf(invite)
        val key = AgeKey.new(combined = fleet.combined)
        return Controller.login(Controller.join(invite, fleet, "phone", key), key)
    }

    private fun problem(block: () -> Unit) = assertThrows(KiwiException::class.java) { block() }.problem

    @Test
    fun `the Audit log by day, with the page's filters`() {
        FakeControlNode().use { node ->
            val t = Timelines.read(loggedIn(node), "problems")
            assertEquals("problems", t.show)
            assertEquals(listOf("all" to "All", "changes" to "Changes", "backups" to "Backups", "problems" to "Problems"), t.filters)
            val i = t.days.single().items.single()
            assertEquals(listOf("Apply", "20261208-1", "failed", "10:02", "owner", "papaya"), listOf(i.what, i.job, i.badge, i.clock, i.who, i.machines.single()))
            assertTrue(t.ownAnswered)
        }
    }

    @Test
    fun `a machine's Audit log says when the machine did not answer`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            assertFalse(Timelines.read(api, machine = "papaya").ownAnswered)
            assertEquals(Problem.Refused, problem { Timelines.read(api, machine = "nope") })
            assertEquals(Problem.BadName, problem { Timelines.read(api, machine = "../x") })
            assertEquals(Problem.BadName, problem { Timelines.read(api, show = "a&b") })
        }
    }

    @Test
    fun `an older control node is told apart`() {
        FakeControlNode(old = true).use { node -> assertEquals(Problem.OldControlNode, problem { Timelines.read(loggedIn(node)) }) }
    }
}
