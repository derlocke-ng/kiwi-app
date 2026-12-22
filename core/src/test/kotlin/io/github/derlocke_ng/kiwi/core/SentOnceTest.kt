package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** What is sent once goes over a connection of its own: one kept from before may be dead, and nothing is sent again. */
class SentOnceTest {
    @Test
    fun `reads share a connection, and what changes something has its own`() {
        FakeControlNode().use { node ->
            val invite = Invite.parse(node.newInvite())
            val key = AgeKey.new()
            val api = Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
            node.ports.clear()
            api.call("GET", "/api/fleet/revision")
            api.call("GET", "/api/fleet/revision")
            api.call("POST", "/api/watch")
            api.form("/api/watch", listOf("a" to "b"))
            api.call("GET", "/api/fleet/revision")
            val (first, second, post, form) = node.ports
            assertEquals(first, second)
            assertNotEquals(first, post)
            assertNotEquals(post, form)
            assertEquals(first, node.ports[4])
        }
    }
}
