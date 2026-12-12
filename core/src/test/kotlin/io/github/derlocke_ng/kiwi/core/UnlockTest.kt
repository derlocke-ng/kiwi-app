package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class UnlockTest {
    private fun loggedIn(node: FakeControlNode): ControlApi {
        val invite = Invite.parse(node.newInvite())
        val key = AgeKey.new()
        return Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
    }

    @Test
    fun `who opens whom is read as the page has it`() {
        FakeControlNode().use { node ->
            node.unlock = """{"machines": [
              {"name": "papaya", "way": "rings", "auto": true, "window": 10, "switch": "papaya-own", "switch_on": false, "switch_server": "gate",
               "can_window": true, "threshold": 1, "rings": [{"ring": "home", "server": "gate", "path": "the LAN"}], "openers": ["gate"],
               "needs": ["gate"], "power_cut": "waits", "line": "By itself when gate answers.", "attention": true},
              {"name": "gate", "way": "not encrypted", "line": "", "attention": false},
              {"name": "crumble", "way": "in RAM", "power_cut": "empty", "refill": "damson", "attention": false}]}"""
            val read = Unlock.picture(loggedIn(node))
            assertEquals(DiskOpens("papaya", "rings", "By itself when gate answers.", true, listOf("gate"), listOf("gate"), "papaya-own", false, 10, true, "waits"), read[0])
            assertEquals("empty" to "damson", read[2].afterRestart to read[2].refill)
            assertEquals("not encrypted", read[1].line)
            assertEquals(5, read[1].window)
        }
        FakeControlNode(old = true).use { node -> assertEquals(Problem.OldControlNode, assertThrows(KiwiException::class.java) { Unlock.picture(loggedIn(node)) }.problem) }
    }
}
