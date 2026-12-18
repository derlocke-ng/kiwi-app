package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchTest {
    private fun joined(node: FakeControlNode): Pair<Membership, AgeKey> {
        val invite = Invite.parse(node.newInvite())
        val key = AgeKey.new()
        return Controller.join(invite, Controller.fleetOf(invite), "phone", key) to key
    }

    @Test
    fun `a watch token reads which machines wait, and nothing else`() {
        FakeControlNode().use { node ->
            val (membership, key) = joined(node)
            val token = Watch.token(Controller.login(membership, key))!!
            val watch = ControlApi(membership.url, membership.caPem, token)
            assertEquals(emptyList<Wait>(), Watch.waiting(watch))

            node.waiting = """{"waiting": [{"name": "quince", "since": 1766000000}, {"name": "Not a name!", "since": 1}]}"""
            assertEquals(listOf(Wait("quince", 1766000000)), Watch.waiting(watch))

            // it is no controller's token: the machines stay closed to it
            assertEquals(401, watch.call("GET", "/api/machines").status)

            // withdrawn (the controller removed): nothing more to ask
            node.watchTokens.clear()
            assertNull(Watch.waiting(watch))
        }
    }

    @Test
    fun `an older control node gives no watch token`() {
        FakeControlNode(old = true).use { node ->
            val (membership, _) = joined(node)
            val api = ControlApi(membership.url, membership.caPem, "some token")
            assertNull(Watch.token(api))
        }
    }

    @Test
    fun `each wait is told once, and a new wait of the same machine again`() {
        val first = listOf(Wait("quince", 100))
        val (news, told) = Watch.news(first, emptySet())
        assertEquals(first, news)
        // asked again: the same wait, nothing new
        val (again, stillTold) = Watch.news(first, told)
        assertTrue(again.isEmpty())
        // it started and waits again: a new wait; medlar too
        val later = listOf(Wait("quince", 900), Wait("medlar", 950))
        val (fresh, nowTold) = Watch.news(later, stillTold)
        assertEquals(later, fresh)
        assertEquals(setOf("quince@900", "medlar@950"), nowTold)
        // nothing waits: nothing kept
        assertEquals(emptySet<String>(), Watch.news(emptyList(), nowTold).second)
    }
}
