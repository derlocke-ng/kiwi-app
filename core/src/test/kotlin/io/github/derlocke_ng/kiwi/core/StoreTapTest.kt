package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The store opened with this phone's key: only what is meant for that goes back, and nothing else ever. */
class StoreTapTest {
    @Test
    fun `one tap opens the store, and only the opening key goes back`() {
        for (combined in listOf(false, true)) FakeControlNode().use { node ->
            val api = ControlApi(node.url, node.ca.pem)
            val key = AgeKey.new(combined)
            node.storeLocked = true
            node.tapFor = key.public
            assertEquals(StoreTap.Way.Key, StoreTap.way(api))
            assertTrue(node.tapSent.isEmpty())
            StoreTap.open(api, FakeControlNode.STORE, key)
            assertFalse(storeClosed(api))
            assertEquals(1, node.tapSent.size)
            assertFalse(key.secret in node.tapSent.single() || "kiwi-store-open" in node.tapSent.single())
        }
    }

    @Test
    fun `what is meant for something else is not answered`() {
        FakeControlNode().use { node ->
            val api = ControlApi(node.url, node.ca.pem)
            val key = AgeKey.new()
            node.tapFor = key.public
            val a = "a".repeat(64)
            for (text in listOf<(String) -> String>({ "token-of-a-login" }, { "kiwi-other\n${FakeControlNode.STORE}\n$it\n$a\n" }, { "kiwi-store-open\nanother\n$it\n$a\n" },
                { "kiwi-store-open\n${FakeControlNode.STORE}\n${it.reversed()}\n$a\n" }, { "kiwi-store-open\n${FakeControlNode.STORE}\n$it\nshort\n" }, { "kiwi-store-open\n${FakeControlNode.STORE}\n$it\n$a\nmore\n" })) {
                node.tapText = text
                assertEquals(Problem.BadAnswer, assertThrows(KiwiException::class.java) { StoreTap.open(api, FakeControlNode.STORE, key) }.problem)
            }
            assertTrue(node.tapSent.isEmpty())
            node.tapText = { "kiwi-store-open\n${FakeControlNode.STORE}\n$it\n$a\n" }
            // a phone that knows no store answers nothing: it asks for the store's id first
            assertEquals(Problem.BadAnswer, assertThrows(KiwiException::class.java) { StoreTap.open(api, "", key) }.problem)
            assertEquals(FakeControlNode.STORE, StoreTap.idOf(api))
            // another phone's key opens nothing here
            node.tapFor = AgeKey.new().public
            assertEquals(Problem.WrongKey, assertThrows(KiwiException::class.java) { StoreTap.open(api, FakeControlNode.STORE, key) }.problem)
        }
    }

    @Test
    fun `whoever may not open it is led to an admin, or to the password where there is one`() {
        for (answer in listOf("""{"error": "role", "needs": "admin"}""", """{"error": "role", "needs": "admin", "closed": true}""", """{"error": "This device cannot open the store."}""")) FakeControlNode().use { node ->
            val api = ControlApi(node.url, node.ca.pem)
            node.tapRefused = answer
            node.me = """{"role": "operator", "password": {"taken": false, "why": ""}}"""
            assertEquals(answer, StoreTap.Way.Others, StoreTap.way(api))
            node.me = """{"role": "operator", "password": {"taken": true, "why": "store-closed"}}"""
            assertEquals(answer, StoreTap.Way.Password, StoreTap.way(api))
        }
    }

    @Test
    fun `an older control node asks for the password, as ever`() {
        FakeControlNode().use { node -> assertEquals(StoreTap.Way.Password, StoreTap.way(ControlApi(node.url, node.ca.pem))) }
    }
}
