package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessTest {
    private fun problem(block: () -> Unit): KiwiException = assertThrows(KiwiException::class.java) { block() }

    private fun loggedIn(node: FakeControlNode): ControlApi {
        val invite = Invite.parse(node.newInvite())
        val key = AgeKey.new()
        return Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
    }

    private val machines = listOf(Reachable("gate", emptyList(), true), Reachable("papaya", listOf("cloud", "vault"), false), Reachable("sorbet", listOf("media"), false))

    // as `kiwi-server access --porcelain` prints it, shortened
    private val view = """
        {"master": "gate", "who": [
          {"kind": "group", "name": "family", "range": "10.8.5.0/24", "reach": ["apps", "papaya:22"], "says": "every app, papaya:22",
           "devices": ["annas-phone"], "peers": true, "internet": true, "admin": false, "exit": ""},
          {"kind": "network", "name": "friends", "range": "10.20.0.0/16", "reach": ["media.sorbet"], "says": "media.sorbet", "from": []},
          {"kind": "lan", "name": "iot", "range": "192.168.20.0/24", "reach": [], "says": "nothing", "admin": false}],
         "machines": [{"name": "gate", "hostname": "gate.home", "ip": "10.8.0.1", "master": true, "services": [], "admin": []},
                      {"name": "papaya", "hostname": "papaya.home", "ip": "10.8.0.3", "master": false, "services": ["cloud", "vault"], "admin": []}]}
    """

    @Test
    fun `who may reach what is read`() {
        FakeControlNode().use { node ->
            node.access = view
            val read = Access.read(loggedIn(node))
            assertEquals("gate", read.master)
            assertEquals(listOf("group", "network", "lan"), read.who.map { it.kind })
            assertEquals(Who("group", "family", "10.8.5.0/24", listOf("apps", "papaya:22"), "every app, papaya:22", listOf("annas-phone"), true, true, false), read.who[0])
            assertEquals(listOf(Reachable("gate", emptyList(), true), Reachable("papaya", listOf("cloud", "vault"), false)), read.machines)
        }
    }

    @Test
    fun `a reach is taken apart as the page does, and put together again`() {
        val reach = Reach.of(listOf("apps", "papaya:22", "media.sorbet", "10.0.0.5", "nas.friends"), machines)
        assertTrue(reach.apps)
        assertFalse(reach.all)
        assertEquals(MachineReach(ports = listOf("22")), reach.machines["papaya"])
        assertEquals(MachineReach(services = setOf("media")), reach.machines["sorbet"])
        // a master is named by no rule
        assertFalse("gate" in reach.machines)
        assertEquals(listOf("10.0.0.5", "nas.friends"), reach.other)
        assertEquals(listOf("apps", "papaya:22", "media.sorbet", "10.0.0.5", "nas.friends"), reach.list())

        // every node stays every node, also the ones added later
        val whole = Reach.of(listOf("nodes", "papaya:22"), machines)
        assertTrue(whole.nodes)
        assertEquals(listOf("nodes", "papaya:22"), whole.list())
        assertEquals(listOf("nodes"), Reach.of(listOf("nodes", "cloud.papaya"), machines).list())
        assertEquals(listOf("all"), Reach.of(listOf("all", "papaya"), machines).list())
        val more = reach.copy(machines = reach.machines + ("papaya" to MachineReach(whole = true)))
        assertEquals(listOf("apps", "papaya", "media.sorbet", "10.0.0.5", "nas.friends"), more.list())
        assertEquals(emptyList<String>(), Reach.of(emptyList(), machines).list())
    }

    @Test
    fun `a change is handed over as the control node takes it`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            val family = Who("group", "family", "", listOf("all"), "", emptyList(), peers = false, internet = true, admin = true)
            assertEquals(listOf("family"), Access.save(api, family))
            assertEquals(
                JsonObject(mapOf("family" to JsonObject(mapOf("reach" to JsonArray(listOf(JsonPrimitive("all"))), "peers" to JsonPrimitive(false), "internet" to JsonPrimitive(true), "admin" to JsonPrimitive(true))))),
                node.accessPosted.last()["who"],
            )
            // a linked network has only its reach
            Access.save(api, family.copy(kind = "network", name = "friends"))
            assertEquals(setOf("reach"), (node.accessPosted.last()["who"] as JsonObject).getValue("friends").let { (it as JsonObject).keys })
            assertEquals(listOf("guests"), Access.newGroup(api, "guests", "apps"))
            assertEquals(JsonPrimitive("apps"), node.accessPosted.last()["new_as"])
            assertEquals(Problem.BadName, problem { Access.newGroup(api, "Guests!", "apps") }.problem)
            assertEquals("no group or linked network called nobody", problem { Access.save(api, family.copy(name = "nobody")) }.detail)
        }
    }
}
