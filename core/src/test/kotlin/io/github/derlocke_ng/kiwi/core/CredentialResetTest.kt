package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The network password and the recovery key both lost, and this phone is an admin's controller: `/api/credential-reset`. */
class CredentialResetTest {
    private val waiting = """{"state": "waiting", "can": ["stop"], "closed": false, "hours": 24, "last": null, "by": "pixel", "person": "Mira", "at": 1798600000, "left": 80000,
        "confirmed": "", "mine": true, "begun": false}"""

    private fun with(block: (node: FakeControlNode, api: ControlApi) -> Unit) = FakeControlNode().use { node -> block(node, ControlApi(node.url, node.ca.pem)) }

    @Test
    fun `how it stands is read, and an older control node has none`() = with { node, api ->
        node.answerAs["/api/credential-reset"] = 200 to """{"state": "none", "can": ["ask"], "closed": true, "hours": 24, "last": null}"""
        assertEquals(ResetSeen("none", setOf("ask"), closed = true, hours = 24), CredentialReset.read(api))
        node.answerAs["/api/credential-reset"] = 200 to waiting
        assertEquals(ResetSeen("waiting", setOf("stop"), false, 24, "pixel", "Mira", 1798600000, 80000, "", true), CredentialReset.read(api))
        node.answerAs["/api/credential-reset"] = 200 to """{"state": "none", "can": [], "closed": false, "hours": 24, "why": "no-password"}"""
        assertEquals(ResetSeen("none", emptySet(), false, 24, why = "no-password"), CredentialReset.read(api))
        node.answerAs["/api/credential-reset"] = 404 to "{}"
        assertNull(CredentialReset.read(api))
    }

    @Test
    fun `stop and confirm name the request that was shown`() = with { node, api ->
        val seen = CredentialReset.of(kotlinx.serialization.json.Json.parseToJsonElement(waiting) as kotlinx.serialization.json.JsonObject)
        for ((what, step) in listOf<Pair<String, (ControlApi, ResetSeen) -> ResetSeen>>("stop" to CredentialReset::stop, "confirm" to CredentialReset::confirm)) {
            node.answerAs["/api/credential-reset/$what"] = 200 to """{"state": "none", "can": ["ask"], "closed": false, "hours": 24}"""
            assertEquals("none", step(api, seen).state)
            assertEquals("""{"by":"pixel","at":1798600000}""", node.bodies["/api/credential-reset/$what"])
        }
        // another request came in its place meanwhile
        node.answerAs["/api/credential-reset/stop"] = 409 to """{"error": "another request is under way by now"}"""
        assertEquals("another request is under way by now", assertThrows(KiwiException::class.java) { CredentialReset.stop(api, seen) }.detail)
    }

    @Test
    fun `finishing sends no secret but the new password, and says how it ended`() = with { node, api ->
        val at = "/api/credential-reset/finish"
        val recovery = AgeKey.new()
        fun end(code: Int, body: String): Recovery.End {
            node.answerAs[at] = code to body
            return CredentialReset.finish(api, "a new long password", recovery)
        }
        assertEquals(Recovery.End.Done, end(200, """{"state": "none", "can": [], "closed": false}"""))
        val sent = node.bodies[at].orEmpty()
        assertTrue(recovery.public in sent && Rekey.copyKey(recovery.secret) in sent)
        assertFalse("the recovery key stays on the phone", recovery.secret in sent || "\"key\"" in sent)
        assertEquals(Recovery.End.NotDone("the credential reset still waits: nothing changed"), end(409, """{"error": "the credential reset still waits: nothing changed"}"""))
        assertEquals(Recovery.End.Both("the disk failed"), end(409, """{"error": "the disk failed", "begun": true}"""))
        assertEquals(Recovery.End.NotKnown, end(500, "{}"))
        assertThrows(IllegalArgumentException::class.java) { CredentialReset.finish(api, "short", recovery) }
    }
}
