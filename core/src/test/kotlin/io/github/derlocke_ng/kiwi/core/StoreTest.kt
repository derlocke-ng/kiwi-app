package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class StoreTest {
    private fun loggedIn(node: FakeControlNode): ControlApi {
        val invite = Invite.parse(node.newInvite())
        val fleet = Controller.fleetOf(invite)
        val key = AgeKey.new(combined = fleet.combined)
        return Controller.login(Controller.join(invite, fleet, "phone", key), key)
    }

    @Test
    fun `the store's keys are read, and the store from before the move deleted`() {
        FakeControlNode().use { node ->
            node.combined = true
            node.oldStore += listOf("fleet.sops.yaml.classic", "keys.classic")
            val api = loggedIn(node)
            val seen = Store.read(api)
            assertTrue(seen.combined)
            assertEquals(listOf("fleet.sops.yaml.classic", "keys.classic"), seen.old)
            assertEquals(listOf("fleet.sops.yaml.classic", "keys.classic"), Store.deleteOld(api))
            assertEquals(emptyList<String>(), Store.read(api).old)
        }
        FakeControlNode().use { node -> assertFalse(Store.read(loggedIn(node)).combined) }
    }

    @Test
    fun `an older control node and a stale token are told apart`() {
        FakeControlNode(old = true).use { node ->
            assertEquals(Problem.OldControlNode, assertThrows(KiwiException::class.java) { Store.read(loggedIn(node)) }.problem)
        }
        FakeControlNode().use { node ->
            val api = loggedIn(node).apply { token = "gone"; renew = null }
            assertEquals(Problem.LoggedOut, assertThrows(KiwiException::class.java) { Store.deleteOld(api) }.problem)
        }
    }
}
