package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MovesTest {
    private fun problem(block: () -> Unit): KiwiException = assertThrows(KiwiException::class.java) { block() }

    private fun loggedIn(node: FakeControlNode): ControlApi {
        val invite = Invite.parse(node.newInvite())
        val key = AgeKey.new()
        return Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
    }

    @Test
    fun `a part's ways are read, a move planned, and kept ready`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            val choice = Moves.choice(api, "papaya")!!
            assertEquals(listOf("cloud", "vault"), choice.parts)
            assertEquals(listOf("sorbet"), choice.targets)
            assertEquals(listOf(Standby("vault", "sorbet", 30L), Standby("media", "sorbet", null)), choice.standby)

            val plan = Moves.plan(api, "papaya", "cloud", "sorbet", gone = true)
            assertEquals("cloud.papaya.home", plan.name)
            assertEquals(listOf("cloud stops on papaya", "its newest backup goes to sorbet"), plan.steps)
            assertTrue(plan.stops.isEmpty())
            assertTrue(node.requests.last().endsWith("/api/hosts/papaya/move"))
            assertEquals(listOf("lychee is no machine of its kind"), Moves.plan(api, "papaya", "cloud", "lychee", gone = false).stops)

            val job = Moves.keepReady(api, "papaya", "cloud", "sorbet")
            assertEquals(listOf("papaya", "sorbet"), node.jobs.getValue(job).hosts)
            assertEquals("cloud", node.jobs.getValue(job).module)

            // the move and the switch are jobs
            Jobs.start(api, "move", listOf("papaya", "sorbet"), module = "cloud")
            assertEquals("move" to "cloud", node.jobs.values.last().let { it.action to it.module })

            assertEquals(Problem.Refused, problem { Moves.choice(api, "kumquat") }.problem)
            assertEquals(Problem.BadName, problem { Moves.plan(api, "papaya", "cloud&x=1", "sorbet", false) }.problem)
            assertEquals(Problem.BadName, problem { Moves.plan(api, "papaya", "cloud", "../x", false) }.problem)
        }
    }

    @Test
    fun `an older control node offers no moves`() {
        FakeControlNode(old = true).use { node ->
            val api = loggedIn(node)
            assertNull(Moves.choice(api, "papaya"))
            assertEquals(Problem.OldControlNode, problem { Moves.keepReady(api, "papaya", "cloud", "sorbet") }.problem)
        }
    }
}
