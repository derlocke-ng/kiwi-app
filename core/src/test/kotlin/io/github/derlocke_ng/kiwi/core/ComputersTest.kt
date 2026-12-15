package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ComputersTest {
    private fun loggedIn(node: FakeControlNode): ControlApi {
        val invite = Invite.parse(node.newInvite())
        val key = AgeKey.new()
        return Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
    }

    @Test
    fun `a desktop's clock is read`() {
        FakeControlNode().use { node ->
            node.clients = """{"clients": [
                {"name": "a", "state": "away", "seen": 1795000000, "facts": {"clock": "no"}, "clock_off": 1400},
                {"name": "b", "state": "never", "seen": null, "facts": {}, "clock_off": -400},
                {"name": "c", "state": "on", "seen": 1795000000, "facts": {"clock": "no"}},
                {"name": "d", "state": "on", "seen": 1795000000, "facts": {"clock": "yes"}}]}"""
            val read = Computers.read(loggedIn(node))
            assertEquals(listOf(ClockOff(true, 23, ClockOff.Span.Minutes), ClockOff(false, 6, ClockOff.Span.Minutes), null, null), read.map { it.clock })
            // where its reports are refused or old, what the last one said of its clock is not of now
            assertEquals(listOf(false, false, true, false), read.map { it.unsynced })
        }
    }

    @Test
    fun `people's computers are read, ordered and given a join code`() {
        FakeControlNode().use { node ->
            node.clients = """{"clients": [
                {"name": "annas-laptop", "state": "on", "seen": 1795000000, "facts": {"os": "Fedora Silverblue 43", "agent": "14"}, "box_of": null, "kind": "managed", "where": "office"},
                {"name": "ben-pc", "state": "never", "seen": null, "facts": {}, "box_of": null, "kind": ""}]}"""
            val api = loggedIn(node)
            assertEquals(
                listOf(Computer("annas-laptop", "on", 1795000000L, "Fedora Silverblue 43", "14", true, "", "office"), Computer("ben-pc", "never", null, "", "", false, "")),
                Computers.read(api),
            )
            Computers.order(api, "annas-laptop", "update")
            Computers.order(api, "annas-laptop", "profile")
            assertEquals(listOf("annas-laptop update", "annas-laptop profile"), node.orders)
            // no other order is handed over
            assertEquals(Problem.BadName, assertThrows(KiwiException::class.java) { Computers.order(api, "annas-laptop", "rm") }.problem)
            assertEquals("control.gate.home/7K2QX-M0PD9", Computers.joinCode(api, "ben-pc")!!.value)
            assertEquals("no such machine: nobody", assertThrows(KiwiException::class.java) { Computers.joinCode(api, "nobody") }.detail)
            assertTrue(Computers.invite(api).contains("#join="))
            node.ordersAnswer = """{"orders": [{"id": "1", "host": "annas-laptop", "what": "update", "target": "-", "at": 1795000000, "by": "pixel",
                "state": "failed", "rc": 1, "said": "no network", "client": true}, {"host": "", "what": "x"}]}"""
            assertEquals(listOf(Order("annas-laptop", "update", "failed", "no network", 1795000000L)), Computers.orders(api))
        }
    }
}
