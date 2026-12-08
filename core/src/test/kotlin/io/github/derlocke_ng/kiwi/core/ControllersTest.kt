package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class ControllersTest {
    private fun problem(block: () -> Unit): KiwiException = assertThrows(KiwiException::class.java) { block() }

    private fun join(node: FakeControlNode, name: String): ControlApi {
        val invite = Invite.parse(node.newInvite())
        val key = AgeKey.new()
        return Controller.login(Controller.join(invite, Controller.fleetOf(invite), name, key), key)
    }

    @Test
    fun `the computers that manage the network are listed, and a lost one removed`() {
        FakeControlNode().use { node ->
            val api = join(node, "phone")
            join(node, "laptop")
            node.rotation = """{"pending": ["sorbet"], "last": null, "seed_pending": [], "seed_last": "2026-12-01T10:00:00",
                "rings": [{"name": "house", "pending": ["papaya"], "under_way": true, "last": null}, {"name": ""}]}"""
            val seen = Controllers.read(api)
            val rows = seen.rows
            assertEquals(Rotation(listOf("sorbet"), null, emptyList(), "2026-12-01T10:00:00", listOf(RingRotation("house", listOf("papaya"), true, null))), seen.rotation)
            assertEquals(listOf("control", "recovery", "phone", "laptop"), rows.map { it.name })
            assertEquals("your recovery key, on paper", rows[1].words)
            assertEquals(listOf(false, false, true, false), rows.map { it.me })
            assertEquals(listOf(false, false, false, true), rows.map { it.removable })

            val after = Controllers.remove(api, "laptop")
            assertEquals(listOf("control", "recovery", "phone"), after.map { it.name })
            assertFalse("laptop" in node.controllers)
            node.rotation = null
            assertEquals(null, Controllers.read(api).rotation)

            // never itself, nor the control node's own key
            assertEquals(Problem.Refused, problem { Controllers.remove(api, "phone") }.problem)
            assertEquals("that is the computer asking: remove it from another one", problem { Controllers.remove(api, "phone") }.detail)
            assertEquals(Problem.Refused, problem { Controllers.remove(api, "control") }.problem)
            assertEquals(Problem.Refused, problem { Controllers.remove(api, "gone") }.problem)
            assertEquals(Problem.BadName, problem { Controllers.remove(api, "../x") }.problem)
        }
    }

    @Test
    fun `an older control node and a stale token are told apart`() {
        FakeControlNode(old = true).use { node -> assertEquals(Problem.OldControlNode, problem { Controllers.read(join(node, "phone")) }.problem) }
        FakeControlNode().use { node ->
            val api = join(node, "phone").apply { token = "gone" }
            assertEquals(Problem.LoggedOut, problem { Controllers.read(api) }.problem)
        }
    }
}
