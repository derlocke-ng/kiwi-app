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

            api.token = "gone"; api.renew = null
            assertEquals(Problem.LoggedOut, problem { Jobs.start(api, "apply", listOf("papaya")) }.problem)
        }
    }

    @Test
    fun `a setup that ended well but could not tell a master says so`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            val id = Jobs.start(api, "apply", listOf("papaya"))
            node.jobs.getValue(id).state = "ok"
            assertEquals("", Jobs.get(api, id).said)
            node.jobs.getValue(id).said = "papaya was added to the VPN. crumble was not told: unreachable."
            assertEquals("papaya was added to the VPN. crumble was not told: unreachable.", Jobs.get(api, id).said)
        }
    }

    @Test
    fun `the control node's own apply goes on over its restart`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            val id = Jobs.start(api, "apply", listOf("papaya"))
            assertFalse(Jobs.get(api, id).goesOn)
            node.jobs.getValue(id).goesOn = true
            assertTrue(Jobs.get(api, id).goesOn)
        }
    }

    @Test
    fun `a job in the queue says what it waits for, until it begins`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            val id = Jobs.start(api, "apply", listOf("papaya"))
            val job = node.jobs.getValue(id)
            job.state = "waiting"
            job.waits = "2 jobs before it"
            assertEquals("2 jobs before it", Jobs.get(api, id).waits)
            assertEquals(LogPiece("", 0, "waiting", "2 jobs before it"), Jobs.log(api, id))
            // left over from before: a job that runs waits for nothing
            job.state = "running"
            assertEquals("", Jobs.get(api, id).waits)
            assertEquals("", Jobs.log(api, id).waits)
            // an older control node does not say
            job.state = "waiting"
            job.waits = null
            assertEquals("", Jobs.log(api, id).waits)
        }
    }

    @Test
    fun `a running job is stopped, and ends as stopped`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            val id = Jobs.start(api, "update", listOf("crumble", "damson"))
            assertTrue(Jobs.stop(api, id))
            assertEquals("stopped", Jobs.get(api, id).state)
            assertTrue("stopped" in Jobs.ENDED)
            // not running any more: nothing to stop
            assertFalse(Jobs.stop(api, id))
            assertEquals(Problem.JobRefused, problem { Jobs.stop(api, "20261213-000000-0000") }.problem)
        }
    }

    @Test
    fun `job names are told from anything else`() {
        assertTrue(Jobs.isJobId("20261118-054012-a1b2c3"))
        for (bad in listOf("", "20261118-054012", "20261118-054012-", "2026111-054012-a1", "20261118-054012-A1", "20261118-054012-a1/log")) {
            assertFalse(bad, Jobs.isJobId(bad))
        }
    }

    @Test
    fun `a job says each machine's part, its log only its errors, and runs again where it stopped`() {
        FakeControlNode().use { node ->
            val invite = Invite.parse(node.newInvite())
            val key = AgeKey.new()
            val api = Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
            val id = Jobs.start(api, "update")
            node.jobs[id]!!.apply {
                state = "failed"
                log.append("TASK [x]\nok: crumble-b\nfatal: crumble-b: pihole does not answer\nPLAY RECAP")
                summary = """{"steps": [{"name": "crumble-b", "state": "failed", "step": "", "error": "pihole does not answer"},
                    {"name": "crumble", "state": "left", "step": "", "error": ""}], "stopped": "crumble-b failed: stopped there", "left": ["crumble", "damson"]}"""
                restartsControl = true
            }
            val job = Jobs.get(api, id)
            assertEquals("crumble-b failed: stopped there", job.summary!!.stopped)
            assertEquals(listOf("crumble", "damson"), job.summary!!.left)
            assertEquals(JobStep("crumble-b", "failed", "", "pihole does not answer"), job.summary!!.steps[0])
            assertEquals(true, job.restartsControl)
            assertEquals("fatal: crumble-b: pihole does not answer", Jobs.shownLog(api, id, "errors"))
            // Retry: the failed machine and those left; Skip: those left only
            val again = Jobs.again(api, "update", listOf("crumble-b", "crumble", "damson"))
            assertEquals(listOf("crumble-b", "crumble", "damson"), node.jobs[again]!!.hosts)
            assertEquals("action=update&host=crumble-b&host=crumble&host=damson", node.formsSent.last())
            org.junit.Assert.assertThrows(KiwiException::class.java) { Jobs.again(api, "update", listOf("bad name!")) }
            // one machine, an action that is no Apply or Update; several are refused here, not run on the last of them
            assertEquals(listOf("damson"), node.jobs[Jobs.again(api, "reboot", listOf("damson"))]!!.hosts)
            org.junit.Assert.assertThrows(KiwiException::class.java) { Jobs.again(api, "reboot", listOf("crumble", "damson")) }
        }
    }

    /** kiwi-server 2.411's own examples: what Retry is, and the job again by its id. */
    @Test
    fun `the control node says what Retry runs, with its question, and runs the job as it was asked`() {
        FakeControlNode().use { node ->
            val invite = Invite.parse(node.newInvite())
            val key = AgeKey.new()
            val api = Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
            val id = Jobs.start(api, "restore", listOf("papaya"), at = "2026-12-19T03:15:00", module = "vault")
            // an older control node says nothing of it
            assertFalse(Jobs.get(api, id).retrySaid)
            node.jobs[id]!!.retry = "null"
            assertTrue(Jobs.get(api, id).let { it.retrySaid && it.retry == null })
            val ask = "Restore vault on papaya to 2026-12-19 03:15? What it has now is replaced."
            node.jobs[id]!!.retry = """{"hosts": ["papaya"], "skip": [], "ask": "$ask"}"""
            assertEquals(Retry(listOf("papaya"), emptyList(), ask), Jobs.get(api, id).retry)
            val again = node.jobs[Jobs.again(api, id, skip = false)]!!
            assertEquals(listOf("restore", "vault", "2026-12-19T03:15:00"), listOf(again.action, again.module, again.at))
            assertEquals("no machine is left to go on with", org.junit.Assert.assertThrows(KiwiException::class.java) { Jobs.again(api, id, skip = true) }.detail)

            val update = Jobs.start(api, "update")
            node.jobs[update]!!.retry = """{"hosts": ["quince","mango"], "skip": ["mango"], "ask": ""}"""
            assertEquals(listOf("mango"), node.jobs[Jobs.again(api, update, skip = true)]!!.hosts)
            assertEquals(listOf("quince", "mango"), node.jobs[Jobs.again(api, update, skip = false)]!!.hosts)
        }
    }

    @Test
    fun `a job is its person's where one is known, else its controller's`() {
        val job = Job("20261222-100000-a1", "apply", listOf("papaya"), "pixel", "ok")
        assertEquals("pixel", job.who)
        assertEquals("anna", job.copy(person = "anna").who)
    }

    private fun ended(action: String, vararg steps: Pair<String, String>, left: List<String> = emptyList(), module: String? = null) =
        Job("20261220-100000-a1", action, steps.map { it.first }, "pixel", "failed", module, JobSummary(steps.map { JobStep(it.first, it.second, "", "") }, "", left))

    @Test
    fun `Retry is there for the last machine that failed and for a job that was cut off`() {
        // the last one failed: nothing is left, and it is the one to run again
        assertEquals(listOf("damson"), Jobs.unfinished(ended("apply", "crumble" to "ok", "damson" to "failed"), "failed"))
        assertEquals(listOf("damson"), Jobs.unfinished(ended("backup", "damson" to "failed"), "failed"))
        // the control node restarted in the middle of it: what it was at counts too
        val cut = ended("update", "crumble" to "ok", "damson" to "running", "quince" to "waiting")
        assertEquals(listOf("damson", "quince"), Jobs.unfinished(cut, "restarted"))
        assertEquals(emptyList<String>(), Jobs.unfinished(ended("apply", "crumble" to "ok"), "ok"))
        // asked with more than its machine (a snapshot, an app): its action alone would be another job
        assertEquals(emptyList<String>(), Jobs.unfinished(ended("restore", "damson" to "failed"), "failed"))
        assertEquals(emptyList<String>(), Jobs.unfinished(ended("backup", "damson" to "failed", module = "cloud"), "failed"))
        assertEquals(emptyList<String>(), Jobs.unfinished(ended("reboot", "crumble" to "failed", "damson" to "failed"), "failed"))
    }

    @Test
    fun `a key's switch that would cut devices off names them, and is done when asked for all the same`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            fun switch(at: String) = Jobs.start(api, "rotate-wireguard", at = at, module = "crumble")
            val form = listOf("action" to "rotate-wireguard", "module" to "crumble")
            // a control node that never says so
            switch("switch")
            node.switchRefused = """{"error": "a-phone has not fetched it", "reason": "switch-waits", "waits": [{"name": "a-phone", "why": "not since Monday"}, {"why": "no name"}]}"""
            for (ask in listOf<() -> Unit>({ switch("switch") }, { Places.send(api, "/run", form + ("at" to "switch")) })) {
                val e = org.junit.Assert.assertThrows(SwitchWaits::class.java) { ask() }
                assertEquals(listOf(Waiting("a-phone", "not since Monday")), e.waits)
                assertEquals("a-phone has not fetched it", e.said)
            }
            switch(SwitchWaits.ANYWAY)
            assertEquals("switch-anyway" to "crumble", node.jobs.values.last().run { at to module })
            assertTrue(Places.send(api, "/run", form + ("at" to SwitchWaits.ANYWAY)) is Sent.Job)
            // any other reason, or nobody named: the control node's own words
            for (other in listOf(""""reason": "asleep", "waits": [{"name": "a-phone"}]""", """"reason": "switch-waits", "waits": []""", """"waits": 3""")) {
                node.switchRefused = """{"error": "not now", $other}"""
                val e = org.junit.Assert.assertThrows(KiwiException::class.java) { switch("switch") }
                assertEquals(Problem.JobRefused to "not now", e.problem to e.detail)
                assertEquals(Sent.Said("not now", true), Places.send(api, "/run", form + ("at" to "switch")))
            }
        }
    }
}
