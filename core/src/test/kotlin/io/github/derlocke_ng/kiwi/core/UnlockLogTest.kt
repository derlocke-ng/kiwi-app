package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class UnlockLogTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val damson = UnlockDone("damson", 1766216672L, "opened", "lan")

    private fun loggedIn(node: FakeControlNode): ControlApi {
        val invite = Invite.parse(node.newInvite())
        val key = AgeKey.new()
        return Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
    }

    @Test
    fun `what the phone unlocked is kept until the control node has it, and then gone`() {
        val file = File(folder.root, "unlocks.json")
        UnlockLog(file).add(damson)
        // Kiwi was ended meanwhile
        val log = UnlockLog(file)
        assertEquals(listOf(damson), log.waiting())
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            // an older control node: kept for the next login
            node.unlocksDone = null
            assertFalse(log.send(api))
            assertEquals(listOf(damson), log.waiting())
            node.unlocksDone = mutableListOf()
            assertTrue(log.send(api))
            assertEquals(listOf("""{"machine":"damson","at":1766216672,"how":"opened","way":"lan"}"""), node.unlocksDone)
            assertEquals(emptyList<UnlockDone>(), log.waiting())
            assertFalse(file.exists())
            // nothing to say: nothing asked
            node.requests.clear()
            assertFalse(log.send(api))
            assertEquals(emptyList<String>(), node.requests)
        }
    }

    @Test
    fun `only the last fifty are kept, and a broken file is an empty one`() {
        val file = File(folder.root, "unlocks.json")
        val log = UnlockLog(file)
        repeat(60) { log.add(damson.copy(at = it.toLong())) }
        assertEquals((10L..59L).toList(), log.waiting().map { it.at })
        file.writeText("{")
        assertEquals(emptyList<UnlockDone>(), log.waiting())
        log.add(damson)
        assertEquals(listOf(damson), log.waiting())
    }
}
