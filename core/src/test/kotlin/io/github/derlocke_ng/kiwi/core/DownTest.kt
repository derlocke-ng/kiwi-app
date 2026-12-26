package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** A planned restart, and a machine that waits while the control node is silent (the owner, 19 Dec 2026). */
class DownTest {
    private val said = """{"name": "damson", "why": "reboot", "by": "pixel-10a", "at": 1795014540, "control": true, "unlock": true}"""
    private val damson = Down("damson", "reboot", "pixel-10a", 1795014540L, control = true, unlock = true)

    private fun loggedIn(node: FakeControlNode): ControlApi {
        val invite = Invite.parse(node.newInvite())
        val key = AgeKey.new()
        return Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
    }

    @Test
    fun `the stream says what goes down and what waits, whole`() {
        FakeControlNode().use { node ->
            node.events = "event: change\ndata: {\"mark\": \"a1\"}\n\nevent: waiting\ndata: {\"waiting\": [{\"name\": \"quince\", \"since\": 5}]}\n\n" +
                "event: down\ndata: {\"down\": [$said]}\n\nevent: down\ndata: {\"down\": []}\n\nevent: down\ndata: nonsense\n\nevent: applying\ndata: {\"bar\": null}\n\n"
            val down = mutableListOf<List<Down>>()
            val waiting = mutableListOf<List<Wait>>()
            val marks = mutableListOf<String>()
            var applying = 0
            Changes(loggedIn(node)).watch(onDown = { down += it }, onWaiting = { waiting += it }, onApplying = { applying++ }) { marks += it }
            assertEquals(1, applying)
            assertEquals(listOf(listOf(damson), emptyList()), down)
            assertEquals(listOf(listOf(Wait("quince", 5))), waiting)
            assertEquals(listOf("a1"), marks)
        }
    }

    @Test
    fun `the status says it too, an older one nothing, and a name that is none is left out`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            node.status = """{"hosts": [], "time": 5, "down": [$said, {"name": "../x", "why": "reboot"}]}"""
            assertEquals(listOf(damson), Reading.look(api)!!.down)
            node.status = """{"hosts": [], "time": 5}"""
            assertEquals(emptyList<Down>(), Reading.look(api)!!.down)
        }
    }

    @Test
    fun `a restart that takes too long is none, and one switched off is soon just off`() {
        assertEquals(listOf(true, true, false), listOf(0L, 599L, 601L).map { damson.goesOn(damson.at + it) })
        val off = damson.copy(why = "poweroff")
        assertEquals(listOf(true, false), listOf(299L, 3600L).map { off.goesOn(off.at + it) })
    }

    @Test
    fun `a wait the control node told already is not told again by the boot system`() {
        val (news, told) = Watch.newsByItself(listOf("damson", "quince"), setOf("quince@5"))
        assertEquals(listOf("damson"), news)
        assertEquals(setOf("quince@5", "damson@boot"), told)
        assertEquals(emptyList<String>(), Watch.newsByItself(listOf("damson", "quince"), told).first)
    }

    @Test
    fun `where the boot systems answer is kept without any password`() {
        val machines = listOf(
            KitMachine("damson", listOf("192.168.2.5"), 2222, "ssh-ed25519 AAAA", true, true, listOf(KitTunnel("crumble", "10.10.0.1", 22005))),
            KitMachine("quince", emptyList(), 2223, "", false, null),
        )
        val text = UnlockKit.where(machines)
        assertEquals(machines, UnlockKit.whereFrom(text))
        assertFalse(text.contains("password"))
        assertEquals(emptyList<KitMachine>(), UnlockKit.whereFrom("nonsense"))
    }

    @Test
    fun `the control node's own restart is over only when it answers without it`() {
        val at = damson.at
        // it still answers, and its list does not have it yet
        assertEquals(damson, Down.ofControl(emptyList(), damson, at + 5))
        assertEquals(damson, Down.ofControl(listOf(damson), null, at + 5))
        // back, or an older one that never says it
        assertEquals(null, Down.ofControl(emptyList(), damson, at + 60))
        assertEquals(null, Down.ofControl(listOf(damson.copy(name = "quince", control = false)), null, at))
    }
}
