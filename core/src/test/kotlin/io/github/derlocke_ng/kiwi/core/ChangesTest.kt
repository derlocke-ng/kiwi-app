package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ChangesTest {
    private fun problem(block: () -> Unit): KiwiException = assertThrows(KiwiException::class.java) { block() }

    private fun loggedIn(node: FakeControlNode): ControlApi {
        val invite = Invite.parse(node.newInvite())
        val key = AgeKey.new()
        return Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
    }

    @Test
    fun `each change's mark is heard, and the quiet between them is nothing`() {
        FakeControlNode().use { node ->
            node.events = "event: change\ndata: {\"mark\": \"a1\"}\n\n: still here\n\nevent: change\ndata: {\"mark\": \"b2\"}\n\n"
            val marks = mutableListOf<String>()
            Changes(loggedIn(node)).watch { marks += it }
            assertEquals(listOf("a1", "b2"), marks)
        }
    }

    @Test
    fun `the login that ended is told`() {
        FakeControlNode().use { node ->
            node.events = "event: change\ndata: {\"mark\": \"a1\"}\n\nevent: gone\ndata: {}\n\n"
            val api = loggedIn(node)
            assertEquals(Problem.LoggedOut, problem { Changes(api).watch {} }.problem)
            api.token = "gone"
            assertEquals(Problem.LoggedOut, problem { Changes(api).watch {} }.problem)
        }
    }

    @Test
    fun `closed before it began, it hears nothing`() {
        FakeControlNode().use { node ->
            node.events = "event: change\ndata: {\"mark\": \"a1\"}\n\n"
            val changes = Changes(loggedIn(node))
            changes.close()
            val marks = mutableListOf<String>()
            changes.watch { marks += it }
            assertTrue(marks.isEmpty())
        }
    }

    @Test
    fun `an emergency is read with the look, and taken`() {
        FakeControlNode().use { node ->
            node.status = """{"hosts": [], "time": 5, "emergencies": [{"key": "machine:gate", "text": "gate does not answer", "since": 1795000000, "by": ""},
                {"key": "service:cloud.papaya", "text": "", "since": 0, "by": "pixel"}]}"""
            val api = loggedIn(node)
            val look = Reading.look(api)!!
            assertEquals(listOf(Emergency("machine:gate", "gate does not answer", 1795000000L, ""), Emergency("service:cloud.papaya", "service:cloud.papaya", null, "pixel")), look.emergencies)
            haveIt(api, "machine:gate")
            assertEquals(listOf("machine:gate"), node.acked)
            assertEquals("which emergency?", problem { haveIt(api, "nothing") }.detail)
        }
    }
}
