package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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
    fun `a stream whose token ran out just ends, and the next one gets a new token`() {
        FakeControlNode().use { node ->
            node.events = "event: change\ndata: {\"mark\": \"a1\"}\n\nevent: gone\ndata: {}\n\n"
            val api = loggedIn(node)
            val marks = mutableListOf<String>()
            Changes(api).watch { marks += it }
            // ten minutes on the screen: the old token is refused, renewed, and heard with again
            api.token = "ended"
            Changes(api).watch { marks += it }
            assertEquals(listOf("a1", "a1"), marks)
            assertNotEquals("ended", api.token)
            // only what the control node refuses with no way to a new one ends the login
            api.token = "gone"; api.renew = null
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

    @Test
    fun `a restored network waits until it is published, once`() {
        FakeControlNode().use { node ->
            node.machines = """{"domain": "home", "hosts": [], "restored": {"at": 1765300000}}"""
            val api = loggedIn(node)
            assertEquals(Restored(1765300000L), Reading.network(api).restored)
            assertTrue(publishRestored(api))
            assertEquals(listOf("phone"), node.published)
            assertEquals(null, Reading.network(api).restored)
            // published already (by the page, another controller): nothing waited
            assertEquals(false, publishRestored(api))
            assertEquals(listOf("phone"), node.published)
        }
    }

    @Test
    fun `a controller removed since the network backup is left out as it is published`() {
        FakeControlNode().use { node ->
            node.machines = """{"domain": "home", "hosts": [], "restored": {"at": 1765300000, "controllers": ["laptop", "old-phone"]}}"""
            val api = loggedIn(node)
            assertEquals(listOf("laptop", "old-phone"), Reading.network(api).restored?.controllers)
            assertTrue(publishRestored(api, listOf("old-phone")))
            assertEquals(listOf("old-phone"), node.leftOut)
        }
    }

    @Test
    fun `a restored network without its time still waits, none or an older control node does not`() {
        FakeControlNode().use { node ->
            node.machines = """{"domain": "home", "hosts": [], "restored": {}}"""
            val api = loggedIn(node)
            assertEquals(Restored(null), Reading.network(api).restored)
            node.machines = """{"domain": "home", "hosts": [], "restored": null}"""
            assertEquals(null, Reading.network(api).restored)
            node.machines = """{"domain": "home", "hosts": []}"""
            assertEquals(null, Reading.network(api).restored)
        }
    }

    @Test
    fun `publishing needs the login`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            api.token = "gone"; api.renew = null
            assertEquals(Problem.LoggedOut, problem { publishRestored(api) }.problem)
        }
    }
}
