package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class JobsTest {
    private fun problem(block: () -> Unit): KiwiException = assertThrows(KiwiException::class.java) { block() }

    private fun loggedIn(node: FakeControlNode): ControlApi {
        val invite = Invite.parse(node.newInvite())
        val key = AgeKey.new()
        return Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
    }

    @Test
    fun `an action runs as a job on the control node, and its log is followed`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            val id = Jobs.start(api, "apply", listOf("papaya"))
            assertTrue(id, Jobs.isJobId(id))
            assertEquals("apply", node.jobs.getValue(id).action)
            assertEquals(listOf("papaya"), node.jobs.getValue(id).hosts)
            assertEquals(Job(id, "apply", listOf("papaya"), "phone", "running"), Jobs.get(api, id))

            node.jobs.getValue(id).log.append("papaya: rendering\n")
            val first = Jobs.log(api, id)
            assertEquals(LogPiece("papaya: rendering\n", 18, "running"), first)
            node.jobs.getValue(id).log.append("papaya: done\n")
            node.jobs.getValue(id).state = "ok"
            val next = Jobs.log(api, id, first.offset)
            assertEquals("papaya: done\n", next.text)
            assertTrue(next.state in Jobs.ENDED)
            // nothing new: nothing
            assertEquals("", Jobs.log(api, id, next.offset).text)

            assertEquals("papaya: rendering\npapaya: done\n", Jobs.wholeLog(api, id))
            assertEquals("change", Jobs.kindOf("apply"))
            assertEquals("backup", Jobs.kindOf("save"))
            assertEquals("", Jobs.kindOf("plan"))

            // the whole network: no machine named
            val update = Jobs.start(api, "update")
            assertEquals(emptyList<String>(), node.jobs.getValue(update).hosts)
        }
    }

    @Test
    fun `what the control node does not take is told in its words`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            val refused = problem { Jobs.start(api, "dance", listOf("papaya")) }
            assertEquals(Problem.JobRefused, refused.problem)
            assertEquals("unknown action", refused.detail)
            assertEquals(Problem.BadName, problem { Jobs.start(api, "apply", listOf("../etc")) }.problem)
            assertEquals("no such job", problem { Jobs.log(api, "20261208-090000-ffffff") }.detail)
            // a name that is no job's is not even asked for
            assertEquals(Problem.BadAnswer, problem { Jobs.get(api, "../status") }.problem)
            assertTrue(node.jobs.isEmpty())

            api.token = "gone"
            assertEquals(Problem.LoggedOut, problem { Jobs.start(api, "apply", listOf("papaya")) }.problem)
        }
    }

    @Test
    fun `job names are told from anything else`() {
        assertTrue(Jobs.isJobId("20261118-054012-a1b2c3"))
        for (bad in listOf("", "20261118-054012", "20261118-054012-", "2026111-054012-a1", "20261118-054012-A1", "20261118-054012-a1/log")) {
            assertFalse(bad, Jobs.isJobId(bad))
        }
    }
}
