package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertNull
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
            fun refused(key: String) = try { Recovery.newPassword(api, key, "a new password"); null } catch (e: KiwiException) { e.problem to e.detail }
            assertEquals(Problem.Refused to "that is not this network's recovery key; after five wrong tries, wait ten minutes", refused("AGE-SECRET-KEY-1NOPE"))
            // the right one, not looked at: never called wrong
            node.recoverRefused = "Five wrong tries from here. The key was not looked at. Wait ten minutes."
            assertEquals(Problem.Refused to node.recoverRefused, refused(node.recoveryKey))
            assertTrue(storeClosed(api))
            node.recoverRefused = null
            Recovery.newPassword(api, " age-secret-key-1test key ", "a new password")
            assertFalse(storeClosed(api))
            assertEquals("a new password", node.pagePassword)
        }
    }

    @Test
    fun `a new password by the recovery key is an emergency login too, asked for its person where nobody knows it`() {
        FakeControlNode().use { node ->
            val api = ControlApi(node.url, node.ca.pem)
            val asked = mutableListOf<String>()
            Recovery.newPassword(api, node.recoveryKey, "a new password") { asked += it }
            assertEquals(emptyList<String>(), asked)
            node.emergencyOnly = true
            Recovery.newPassword(api, node.recoveryKey, "a new password") { asked += it }
            node.emergencyBy = "mira"
            Recovery.newPassword(api, node.recoveryKey, "a new password") { asked += it }
            assertEquals(listOf("e1"), asked)
        }
    }

    @Test
    fun `an older control node takes the recovery key by its page's form`() {
        FakeControlNode().use { node ->
            node.recoverByForm = true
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

    @Test
    fun `a printed key is known by its own checksum, and one wrong character is said`() {
        for (key in listOf(AgeKey.new().secret, AgeKey.new(true).secret)) {
            assertEquals(key, Recovery.scanned(" $key\n"))
            // read from paper in its groups of four, in small letters
            assertTrue(Recovery.whole(Recovery.grouped(key).lowercase()))
            val wrong = key.dropLast(1) + if (key.last() == 'Q') 'P' else 'Q'
            assertFalse(Recovery.whole(wrong))
            assertTrue(Recovery.mistyped(wrong))
            assertNull(Recovery.scanned(wrong))
            // not whole yet is not wrong yet
            assertFalse(Recovery.mistyped(key.dropLast(1)))
        }
        assertNull(Recovery.scanned("https://control.papaya.home/#join=A"))
    }
}
