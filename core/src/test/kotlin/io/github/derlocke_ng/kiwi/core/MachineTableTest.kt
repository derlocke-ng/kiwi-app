package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MachineTableTest {
    private fun loggedIn(node: FakeControlNode): ControlApi {
        val invite = Invite.parse(node.newInvite())
        val key = AgeKey.new()
        return Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
    }

    // as kiwi-server's machtable.table_json gives it, shortened
    private val table = """
        {"all": 4, "shown": 4, "filtered": false, "q": "", "sites": ["home", "office"],
         "counts": [{"key": "down", "words": "not reachable", "level": "bad", "n": 1}, {"key": "ok", "words": "fine", "level": "ok", "n": 3}],
         "groups": [
           {"site": "Masters", "masters": true, "level": "ok", "fine": true, "counts": [{"key": "ok", "words": "fine", "level": "ok", "n": 2}],
            "machines": [{"name": "gate", "st": "ok", "role": "master", "kind": "Master", "standby_of": "", "site": "home", "moved": false},
                         {"name": "gate-b", "st": "ok", "role": "master", "kind": "Standby of gate", "standby_of": "gate", "site": "home", "moved": false}],
            "desktops": []},
           {"site": "office", "masters": false, "level": "bad", "fine": false, "counts": [{"key": "down", "words": "not reachable", "level": "bad", "n": 1}],
            "machines": [{"name": "papaya", "st": "down", "role": "node", "kind": "Node", "standby_of": "", "site": "office", "moved": true}],
            "desktops": [{"name": "annas-laptop", "state": "on", "site": "office"}]}]}
    """

    @Test
    fun `the page's table is read as it comes, and asked with the page's filter text`() {
        FakeControlNode().use { node ->
            node.machineTable = table
            val api = loggedIn(node)
            val read = MachineTable.read(api, "  state:down   site:office ")
            assertEquals("state:down site:office", node.tableAsked.last())
            assertEquals(4, read.all)
            assertEquals(StateCount("down", "not reachable", "bad", 1), read.counts[0])
            assertEquals(listOf("Masters", "office"), read.groups.map { it.site })
            assertTrue(read.groups[0].masters)
            assertEquals(TableMachine("papaya", "down", "node", "Node", "", "office", true), read.groups[1].machines.single())
            assertEquals("Standby of gate", read.groups[0].machines[1].kind)
            assertEquals(listOf(TableDesktop("annas-laptop", "on", "office")), read.groups[1].desktops)
            MachineTable.read(api)
            assertEquals("", node.tableAsked.last())
        }
        FakeControlNode(old = true).use { node ->
            assertEquals(Problem.OldControlNode, assertThrows(KiwiException::class.java) { MachineTable.read(loggedIn(node)) }.problem)
        }
    }

    @Test
    fun `a count toggles its word in the filter text, as on the page`() {
        assertEquals("state:down", MachineTable.toggled("", "state", "down"))
        assertEquals("papaya", MachineTable.toggled("papaya state:down", "state", "down"))
        assertEquals("site:office state:warn", MachineTable.toggled("site:office state:down", "state", "warn"))
    }

    @Test
    fun `a machine's tags and last backup, a desktop's words, and Add machine, where the page gives them`() {
        FakeControlNode().use { node ->
            node.machineTable = """
                {"all": 1, "shown": 1, "add": true, "counts": [], "sites": ["home"],
                 "groups": [{"site": "home", "level": "warn", "counts": [],
                   "machines": [{"name": "quince", "st": "warn", "role": "node", "kind": "Node", "site": "home",
                                 "tags": ["gateway node", "backup server"], "backup": {"text": "3 d ago", "level": "bad"}}],
                   "desktops": [{"name": "desk", "state": "on", "site": "home", "kind": "Desktop", "words": "Reporting", "level": "ok"}]}]}
            """
            val read = MachineTable.read(loggedIn(node))
            assertTrue(read.add)
            val m = read.groups.single().machines.single()
            assertEquals(listOf("gateway node", "backup server"), m.tags)
            assertEquals("3 d ago" to "bad", m.backup to m.backupLevel)
            assertEquals(TableDesktop("desk", "on", "home", "Desktop", "Reporting", "ok"), read.groups.single().desktops.single())
        }
    }

    @Test
    fun `the page preview's table reads whole`() {
        val t = MachineTable.of(javaClass.getResource("/pages/machine-table.json")!!.readText())
        assertTrue(t.add)
        assertEquals(9, t.all)
        val home = t.groups.first { it.site == "home" }
        assertTrue(home.machines.all { it.backup.isNotEmpty() })
        assertTrue(home.desktops.all { it.words.isNotEmpty() })
    }
}
