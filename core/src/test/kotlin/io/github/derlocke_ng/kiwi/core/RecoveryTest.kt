package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecoveryTest {
    private fun problem(what: () -> Unit): Problem? = try {
        what()
        null
    } catch (e: KiwiException) {
        e.problem
    }

    @Test
    fun `the recovery key sets a new network password and opens the store`() {
        FakeControlNode().use { node ->
            val api = ControlApi(node.url, node.ca.pem)
            node.storeLocked = true
            assertEquals(Problem.WrongRecoveryKey, problem { Recovery.newPassword(api, "AGE-SECRET-KEY-1NOPE", "a new password") })
            assertTrue(storeClosed(api))
            // typed from paper: lower case, in groups
            Recovery.newPassword(api, " age-secret-key-1test key ", "a new password")
            assertFalse(storeClosed(api))
            assertEquals("a new password", node.pagePassword)
        }
    }

    @Test
    fun `a recovery key is told from something else`() {
        assertTrue(Recovery.looksRight("age-secret-key-pq-1abc"))
        assertFalse(Recovery.looksRight("my password"))
    }

    @Test
    fun `a new recovery key sends its public half only`() {
        FakeControlNode().use { node ->
            val api = ControlApi(node.url, node.ca.pem)
            val key = AgeKey.new(combined = true)
            node.recoveryAnswer = 200 to """{"changed": true}"""
            assertEquals(Recovery.End.Done, Recovery.replace(api, "page-pw", key))
            assertTrue(key.public in node.recoveryAsked && Rekey.copyKey(key.secret) in node.recoveryAsked)
            assertFalse(key.secret in node.recoveryAsked)
            node.recoveryAnswer = 400 to """{"error": "the password is not right: nothing changed"}"""
            assertEquals(Recovery.End.NotDone("the password is not right: nothing changed"), Recovery.replace(api, "nope", key))
            node.recoveryAnswer = 400 to """{"error": "keep both recovery keys", "both": true}"""
            assertEquals(Recovery.End.Both("keep both recovery keys"), Recovery.replace(api, "page-pw", key))
            node.recoveryAnswer = 503 to """{"error": "starting"}"""
            assertEquals(Recovery.End.NotKnown, Recovery.replace(api, "page-pw", key))
        }
    }
}
