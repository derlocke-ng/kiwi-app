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
        val own = AgeKey.new()
        fun end(code: Int, body: String): Recovery.End {
            node.answerAs[at] = code to body
            return CredentialReset.finish(api, "a new long password", recovery, own, 1798600000) { }
        }
        assertEquals(Recovery.End.Done, end(200, """{"state": "none", "can": [], "closed": false}"""))
        val sent = node.bodies[at].orEmpty()
        assertTrue(recovery.public in sent && Rekey.copyKey(recovery.secret) in sent)
        assertFalse("the recovery key stays on the phone, and so does its own while the store is open", recovery.secret in sent || own.secret in sent)
        assertEquals(Recovery.End.NotDone("the credential reset still waits: nothing changed"), end(409, """{"error": "the credential reset still waits: nothing changed"}"""))
        assertEquals(Recovery.End.Both("the disk failed"), end(409, """{"error": "the disk failed", "begun": true}"""))
        assertEquals(Recovery.End.NotKnown, end(500, "{}"))
        assertThrows(IllegalArgumentException::class.java) { CredentialReset.finish(api, "short", recovery, own, 1798600000) { } }
    }

    @Test
    fun `with the store closed the phone's own key goes along, only after the control node said so`() = with { node, api ->
        val own = AgeKey.new()
        val recovery = AgeKey.new()
        node.answerAs["/api/credential-reset"] = 409 to """{"error": "the secret store is closed: this controller's key opens it", "closed": true}"""
        assertThrows(KiwiException::class.java) { CredentialReset.ask(api, own) }
        assertEquals("""{"key":"${own.secret}"}""", node.bodies["/api/credential-reset"])
        node.answerAs["/api/credential-reset/finish"] = 409 to """{"error": "the secret store is closed", "closed": true}"""
        assertEquals(Problem.StoreClosed, assertThrows(KiwiException::class.java) { CredentialReset.finish(api, "a new long password", recovery, own, 1798600000) { } }.problem)
        val sent = node.bodies["/api/credential-reset/finish"].orEmpty()
        assertTrue(own.secret in sent && recovery.public in sent)
        assertFalse(recovery.secret in sent)
        // refused for another reason: no key
        node.answerAs["/api/credential-reset"] = 409 to """{"error": "a credential reset is under way"}"""
        assertThrows(KiwiException::class.java) { CredentialReset.ask(api, own) }
        assertEquals("{}", node.bodies["/api/credential-reset"])
        // stopping never takes it
        node.answerAs["/api/credential-reset/stop"] = 409 to """{"error": "closed", "closed": true}"""
        assertThrows(KiwiException::class.java) { CredentialReset.stop(api, ResetSeen("waiting", setOf("stop"), true, 24, "pixel", at = 1)) }
        assertFalse("key" in node.bodies["/api/credential-reset/stop"].orEmpty())
    }

    private val closed = 409 to """{"error": "the secret store is closed: this controller's key opens it", "closed": true}"""
    private fun turns(vararg answers: Pair<Int, String>) = java.util.concurrent.ConcurrentLinkedQueue(answers.toList())

    @Test
    fun `the phone's own key goes out once for one tap, whatever is answered`() = with { node, api ->
        val own = AgeKey.new()
        var renewed = 0
        api.token = "old"
        api.renew = { "new-${++renewed}" }
        val answers = mapOf(
            "a job runs" to (503 to """{"error": "a job is running", "busy": true}"""),
            "led elsewhere" to (302 to "{}"),
            "its token ended" to (401 to """{"error": "who?"}"""),
            "its spare took over" to (409 to """{"error": "not-in-charge", "charge": "quince", "url": "https://control-spare.papaya.home"}"""),
            "no answer" to (0 to ""),
            "still closed" to closed,
        )
        for ((what, answer) in answers) {
            node.came.clear()
            node.inTurn["/api/credential-reset"] = turns(closed, answer)
            val e = assertThrows(what, KiwiException::class.java) { CredentialReset.ask(api, own) }
            assertFalse("$what: no ended login", e.problem == Problem.LoggedOut)
            assertEquals(what, listOf("/api/credential-reset"), node.came.filter { own.secret in it.second }.map { it.first })
        }
        assertFalse("the redirect was not followed", node.requests.any { "/elsewhere" in it })
    }

    @Test
    fun `the phone's own key goes to nobody whose certificate was not checked`() = with { node, _ ->
        val own = AgeKey.new()
        for (unproven in listOf(ControlApi(node.url, null), ControlApi(node.url, null, pin = ControlApi(node.url, null).certificateSha256()))) {
            node.came.clear()
            node.inTurn["/api/credential-reset"] = turns(closed)
            assertEquals(Problem.NotTrusted, assertThrows(KiwiException::class.java) { CredentialReset.ask(unproven, own) }.problem)
            assertEquals("asked without the key", 1, node.came.size)
            assertTrue(node.came.none { own.secret in it.second })
        }
    }

    @Test
    fun `a lost answer is asked after for half a minute, and nothing is sent again`() = with { node, api ->
        val own = AgeKey.new()
        val at = "/api/credential-reset/finish"
        var waited = 0L
        /** [now]: what each look says, the last one again and again; null: no answer. */
        fun end(vararg now: String?): Recovery.End {
            node.came.clear(); waited = 0
            node.inTurn[at] = turns(closed, 0 to "")
            node.inTurn["/api/credential-reset"] = turns(*now.map { if (it == null) 0 to "" else 200 to it }.toTypedArray())
            node.answerAs["/api/credential-reset"] = now.last()?.let { 200 to it } ?: (502 to "")
            return CredentialReset.finish(api, "a new long password", AgeKey.new(), own, 1798600000) { waited += it }.also {
                assertEquals("without the key, then once with it", 2, node.came.size)
            }
        }
        fun last(how: String, asked: Long) = """{"state": "none", "can": [], "closed": false, "hours": 24, "last": {"name": "pixel", "asked": $asked, "how": "$how", "by": "pixel", "at": 1798700000}}"""
        val ready = waiting.replace("\"waiting\"", "\"ready\"")
        val done = last("done", 1798600000)
        assertEquals(Recovery.End.Done, end(done))
        assertEquals("said at once where it is known", 0L, waited)
        assertEquals("it waited for a job", Recovery.End.Done, end(ready, ready, done))
        assertEquals(10_000L, waited)
        assertEquals("its control node starts", Recovery.End.Done, end(null, done))
        assertEquals(Recovery.End.Both(""), end(ready, ready.replace("\"begun\": false", "\"begun\": true")))
        // nobody knows: the new key is to be kept
        assertEquals(Recovery.End.NotKnown, end(ready))
        assertEquals(30_000L, waited)
        assertEquals(Recovery.End.NotKnown, end(null))
        assertEquals("another reset's end", Recovery.End.NotKnown, end(last("done", 1798500000)))
        assertEquals("stopped", Recovery.End.NotKnown, end(last("stopped", 1798600000)))
        // said before anything was done
        node.inTurn[at] = turns(closed, 503 to """{"error": "a job is running", "busy": true}""")
        assertEquals(Recovery.End.NotDone("a job is running"), CredentialReset.finish(api, "a new long password", AgeKey.new(), own, 1798600000) { })
    }
}
