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
            assertEquals(emptyList<Wait>(), Watch.look(watch)?.waiting)

            node.waiting = """{"waiting": [{"name": "quince", "since": 1766000000}, {"name": "Not a name!", "since": 1}]}"""
            assertEquals(listOf(Wait("quince", 1766000000)), Watch.look(watch)?.waiting)

            // a laptop with a machine's name is another one; away from home it says so, and only by a true
            node.waiting = """{"waiting": [{"name": "quince", "since": 5}], "waiting_pcs": [{"name": "quince", "since": 5, "away": true},
                {"name": "desk", "since": 7}, {"name": "book", "since": 8, "away": "yes"}, {"name": "../x", "since": 9}, 3]}"""
            val all = Watch.look(watch)!!.waiting
            assertEquals(listOf(Wait("quince", 5), Wait("quince", 5, pc = true, away = true), Wait("desk", 7, pc = true), Wait("book", 8, pc = true)), all)
            assertEquals(4, all.map { it.key }.toSet().size)

            // it is no controller's token: the machines stay closed to it
            assertEquals(401, watch.call("GET", "/api/machines").status)

            // withdrawn (the controller removed): nothing more to ask
            node.watchTokens.clear()
            assertNull(Watch.look(watch)?.waiting)
        }
    }

    @Test
    fun `with the phone's device named, a master's key rotation comes with the look`() {
        FakeControlNode().use { node ->
            val (membership, key) = joined(node)
            val watch = ControlApi(membership.url, membership.caPem, Watch.token(Controller.login(membership, key))!!)
            fun k(n: Int) = java.util.Base64.getEncoder().encodeToString(ByteArray(32) { (it + n).toByte() })
            node.waiting = """{"waiting": [], "vpn_next": [{"address": "10.10.0.1", "old": "${k(1)}", "new": "${k(2)}"}]}"""
            assertEquals(listOf(NextKey("10.10.0.1", k(1), k(2))), Watch.look(watch, "pixel")!!.next)
            // without the device asked: nothing said of it
            assertNull(Watch.look(watch)!!.next)
            // none announced
            node.waiting = """{"waiting": [], "vpn_next": null}"""
            assertEquals(emptyList<NextKey>(), Watch.look(watch, "pixel")!!.next)
            // an older control node, or no such device: the key left out, nothing to change
            node.waiting = """{"waiting": []}"""
            assertNull(Watch.look(watch, "pixel")!!.next)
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

    @Test
    fun `a restart nobody planned is taken as it may stand, and told once`() {
        val json = kotlinx.serialization.json.Json.parseToJsonElement(
            """{"restarted": [{"host": "quince", "at": 1766700000, "how": "tang"}, {"host": "../x", "at": 5, "how": ""},
            {"host": "nashi", "at": "soon", "how": "tpm"}, {"host": "yuzu", "at": 1766700100, "how": "<b>"}]}""",
        ) as kotlinx.serialization.json.JsonObject
        val now = Watch.restartsOf(json)
        assertEquals(listOf(Restart("quince", 1766700000, "tang"), Restart("yuzu", 1766700100, "")), now)
        val (first, told) = Watch.restartNews(now, emptySet())
        assertEquals(2, first.size)
        assertEquals(emptyList<Restart>(), Watch.restartNews(now, told).first)
    }
}
