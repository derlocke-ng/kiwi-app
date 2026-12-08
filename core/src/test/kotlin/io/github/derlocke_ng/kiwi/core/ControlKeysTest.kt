package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ControlKeysTest {
    private fun loggedIn(node: FakeControlNode): ControlApi {
        val invite = Invite.parse(node.newInvite())
        val fleet = Controller.fleetOf(invite)
        val key = AgeKey.new(combined = fleet.combined)
        return Controller.login(Controller.join(invite, fleet, "phone", key), key)
    }

    private fun refused(block: () -> Unit) = assertThrows(KiwiException::class.java) { block() }.let { it.problem to it.detail }

    @Test
    fun `the control page password is changed, and a wrong one said in the control node's words`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            assertEquals(Problem.Refused to "the current password is not right", refused { ControlKeys.changePassword(api, "no", "a new long password", "a new long password") })
            ControlKeys.changePassword(api, "the control password", "a new long password", "a new long password")
            assertEquals("a new long password", node.controlPassword)
        }
    }

    @Test
    fun `the SSH CA is made once, and a key signed for days`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            assertFalse(ControlKeys.sshCa(api).made)
            assertEquals(Problem.Refused, refused { ControlKeys.signSshKey(api, "ssh-ed25519 AAAA me@pc", 30) }.first)
            assertEquals(SshCa(true, "SHA256:abc"), ControlKeys.createSshCa(api))
            assertEquals(Problem.Refused, refused { ControlKeys.createSshCa(api) }.first)
            val cert = ControlKeys.signSshKey(api, " ssh-ed25519 AAAA me@pc\n", 7)
            assertEquals(7, cert.days)
            assertTrue(cert.certificate.startsWith("ssh-ed25519-cert-v01@openssh.com "))
            assertEquals(Problem.Refused, refused { ControlKeys.signSshKey(api, "ssh-ed25519 AAAA me@pc", 400) }.first)
        }
    }

    @Test
    fun `the secret store is closed`() {
        FakeControlNode().use { node ->
            ControlKeys.closeStore(loggedIn(node))
            assertTrue(node.storeClosed)
        }
    }
}
