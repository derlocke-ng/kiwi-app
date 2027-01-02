package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AdoptKeyTest {
    private fun loggedIn(node: FakeControlNode): ControlApi {
        val invite = Invite.parse(node.newInvite())
        val key = AgeKey.new()
        return Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
    }

    private val ed = "SHA256:5p1vTn7cJ0eW3uQkZ8mR2xYbL9dHsA4fGtKwNqE6oUi (ED25519)"
    private val ec = "SHA256:" + "B".repeat(42) + "+ (ECDSA)"

    private fun ended(error: String, keys: List<String> = listOf(ed, ec), state: String = "failed") =
        AdoptKey.of(Job("20270101-180000-ab12", "adopt-debian", listOf("lime"), "pixel", state, error = error, hostKeys = keys))

    @Test
    fun `the question says why it is asked and no more, however the control node words it`() {
        assertEquals(AdoptKey("", listOf(ed, ec)), ended("Compare the SSH host key SHA256:5p1v and send it again."))
        assertEquals("It shows another key now.", ended("It shows another key now. Compare the SSH host key SHA256:5p1v and send it again.")?.why)
        assertEquals("Kiwi knew another key at this address.", ended("Compare it with the one on the machine. Kiwi knew another key at this address.")?.why)
        assertEquals("", ended("Compare it with the one on the machine.")?.why)
        assertNull(ended("Wrong password.", emptyList()))
        assertNull(ended("", state = "running"))
        assertEquals("ED25519" to "SHA256:5p1vTn7cJ0eW3uQkZ8mR2xYbL9dHsA4fGtKwNqE6oUi", AdoptKey.kind(ed) to AdoptKey.sent(ed))
    }

    @Test
    fun `a job's host keys are read only with the reason, and only as fingerprints look`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            node.jobs["20270101-180000-ab12"] = FakeControlNode.FakeJob("adopt-debian", listOf("lime"), "failed", hostKeys = listOf(ed, "SHA256:short (RSA)", "<b>", ec), error = "Compare")
            assertEquals(listOf(ed, ec), Jobs.get(api, "20270101-180000-ab12").hostKeys)
            node.jobs["20270101-180001-ab12"] = FakeControlNode.FakeJob("apply", listOf("lime"), "failed")
            assertEquals(emptyList<String>(), Jobs.get(api, "20270101-180001-ab12").hostKeys)
        }
    }
}
