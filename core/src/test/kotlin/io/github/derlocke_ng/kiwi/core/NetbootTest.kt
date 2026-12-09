package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class NetbootTest {
    private fun loggedIn(node: FakeControlNode): ControlApi {
        val invite = Invite.parse(node.newInvite())
        val key = AgeKey.new()
        return Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
    }

    @Test
    fun `a reinstall is asked for, waits, and is cancelled`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            val before = Netboot.state(api, "papaya")!!
            assertEquals("none", before.state)
            assertTrue(before.can)
            assertFalse(before.waits)
            assertEquals("sorbet", before.node)

            val job = Netboot.start(api, "papaya", restart = true)
            assertEquals("""{"restart":true}""", node.netbootPosted.single())
            assertEquals("netboot", node.jobs[job]!!.action)
            assertEquals("restart", node.jobs[job]!!.module)
            // the control node's job says no module (yet): its title stays neutral, not "reinstall"
            assertNull(Jobs.get(api, job).module)
            assertTrue(Netboot.state(api, "papaya")!!.waits)

            val gone = Netboot.cancel(api, "papaya")
            assertEquals("cancel", node.jobs[gone]!!.module)
            assertEquals("none", Netboot.state(api, "papaya")!!.state)
            // nothing waits any more: the control node says why not
            val e = assertThrows(KiwiException::class.java) { Netboot.cancel(api, "papaya") }
            assertEquals(Problem.Refused, e.problem)
            assertEquals("papaya waits for no reinstall over the network", e.detail)

            Netboot.start(api, "papaya", restart = false)
            assertEquals("""{"restart":false}""", node.netbootPosted.last())
            assertEquals("", node.jobs.values.last().module)
        }
    }

    @Test
    fun `where it cannot be, the reason is shown without the machine's own name, and a request is refused`() {
        FakeControlNode().use { node ->
            node.netboot["papaya"] = """{"state": "none", "until": null, "node": null, "mac": null, "why": null, "at": null,
                "job": null, "can": false, "cant_why": "papaya: no machine at its site (friend) runs the netboot app: add netboot to a node there"}"""
            val api = loggedIn(node)
            val st = Netboot.state(api, "papaya")!!
            assertFalse(st.can)
            assertEquals("No machine at its site (friend) runs the netboot app: add netboot to a node there", st.cantWhy)
            val e = assertThrows(KiwiException::class.java) { Netboot.start(api, "papaya", restart = false) }
            assertEquals(Problem.Refused, e.problem)
            assertTrue(node.jobs.isEmpty())
        }
    }

    @Test
    fun `a reinstall that waits, held or failed, is read as the control node says it`() {
        FakeControlNode().use { node ->
            node.netboot["papaya"] = """{"state": "held", "until": 1765360800.5, "node": "sorbet", "mac": "52:54:00:12:34:56",
                "why": null, "at": 1765274400, "job": "20261209-090000-n0", "can": true, "cant_why": null}"""
            node.netboot["sorbet"] = """{"state": "failed", "until": null, "node": "papaya", "why": "the installer could not be made",
                "at": 1765274400, "job": "20261209-090001-n1", "can": true, "cant_why": null}"""
            val api = loggedIn(node)
            val held = Netboot.state(api, "papaya")!!
            assertTrue(held.waits)
            assertEquals(1765360800L, held.until)
            val failed = Netboot.state(api, "sorbet")!!
            assertFalse(failed.waits)
            assertEquals("the installer could not be made", failed.why)
            assertNull(failed.until)
        }
    }

    @Test
    fun `an older control node has none, a machine it does not know or a wrong name is refused`() {
        FakeControlNode(old = true).use { node -> assertNull(Netboot.state(loggedIn(node), "papaya")) }
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            assertEquals(Problem.Refused, assertThrows(KiwiException::class.java) { Netboot.state(api, "kumquat") }.problem)
            assertEquals(Problem.BadName, assertThrows(KiwiException::class.java) { Netboot.start(api, "../x", false) }.problem)
            assertTrue(node.requests.none { "/x/" in it || it.endsWith("/x") })
        }
    }

    @Test
    fun `the time it waits until is a clock, and another day is said`() {
        val zone = ZoneId.of("Europe/Berlin")
        // 9 Dec 2026 09:00 in Berlin
        val now = 1796803200L
        assertEquals("15:30" to false, Netboot.clockAt(now + 6 * 3600 + 30 * 60, now, zone))
        assertEquals("09:00" to true, Netboot.clockAt(now + 24 * 3600, now, zone))
        // a time gone by (a clock that differs) is no "tomorrow"
        assertEquals("08:00" to false, Netboot.clockAt(now - 3600, now, zone))
        assertEquals("09:00" to false, Netboot.clockAt(now - 24 * 3600, now, zone))
    }
}
