package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingTest {
    private fun problem(block: () -> Unit): Problem = assertThrows(KiwiException::class.java) { block() }.problem

    /** A controller that joined and logged in. */
    private fun loggedIn(node: FakeControlNode): ControlApi {
        val invite = Invite.parse(node.newInvite())
        val key = AgeKey.new()
        return Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
    }

    // as `kiwi-server list --porcelain` prints it, shortened
    private val machines = """
        {"fleet": "/fleet/fleet.yaml", "domain": "home", "mesh": "10.8.0.0/16", "groups": {}, "changed": ["gate", "sh3", "../x"], "newer_release": ["gate", "nobody"],
         "masters": [{"name": "gate", "mesh": "10.8.0.0/16", "address": "x", "wg_host": "y"}, {"name": "gateb", "mesh": "10.9.0.0/16"}],
         "exits": {"family": "gateb", "guests": null},
         "hosts": [
          {"name": "gate", "hostname": "gate.home", "target": "debian", "role": "master", "phase": "applied",
           "next": "", "here": false, "applied": null, "modules": ["vpn-server", "control"],
           "sites": ["control.gate.home"], "admin_sites": ["control.gate.home"],
           "status": {"script": true}, "updates": {"enabled": true, "days": ["Sun"]}, "errors": [], "warnings": [], "engine": {"whole": true}},
          {"name": "sh3", "hostname": "sh3.home", "target": "ucore", "role": "node", "phase": "install",
           "next": "write the ISO to a stick", "modules": ["cloud", "vault"], "site": "office", "vpn_ip": "10.8.0.5",
           "places": [{"master": "gate", "address": "10.8.0.5"}, {"master": "gateb", "address": "10.9.0.5"}],
           "sites": ["cloud.sh3.home", "vault.sh3.home"], "admin_sites": [],
           "errors": [], "warnings": ["no backup"]}
         ]}
    """

    // as the control node keeps the last `status --porcelain`
    private val status = """
        {"hosts": [
          {"host": "gate", "target": "core@gate.home", "ok": true, "output": "…", "state": "warn", "locked": false,
           "problems": [{"level": "warn", "text": "a restart is waiting"}], "notes": ["applied yesterday"], "facts": {"x": 1,
             "services": [{"name": "nextcloud", "state": "running", "running": true, "status": "Up", "image": "docker.io/nextcloud:31", "health": "healthy", "asleep": false, "stack": true},
                          {"name": "mc-survival", "state": "sleeping", "running": false, "image": "", "health": "", "asleep": true, "stack": true},
                          {"name": "stray", "state": "exited", "running": false, "image": "x", "health": "", "asleep": false, "stack": false},
                          {"state": "running"}],
             "kiwi_units": [{"name": "kiwi-update", "active": "failed", "sub": "failed"}, {"active": "x"}],
             "backup_store": {"repos": [{"client": "papaya", "snapshots": 42}, {"client": "sorbet"}], "free_kib": 1048576}}},
          {"host": "sh3", "ok": false, "state": "down", "problems": [{"level": "bad", "text": "unreachable: timed out", "key": "unreachable",
             "hint": "Is it switched on?", "actions": [{"label": "Recovery", "page": "/recovery", "app": "recovery"}, {"label": "Apply", "run": "apply"}, {"run": "x"}]}],
           "notes": [], "facts": {}}
         ], "time": 1795000000.25}
    """

    @Test
    fun readsTheMachines() {
        FakeControlNode().use { node ->
            node.machines = machines
            val network = Reading.network(loggedIn(node))
            assertEquals("home", network.domain)
            assertEquals(listOf("gate", "sh3"), network.machines.map { it.name })
            assertEquals(listOf("home", "office"), network.machines.map { it.site })
            assertEquals(listOf(true, false), network.machines.map { it.isMaster })
            assertEquals(listOf(MasterInUse("gate", "10.8.0.0/16"), MasterInUse("gateb", "10.9.0.0/16")), network.masters)
            assertEquals(mapOf("family" to "gateb"), network.exits)
            assertEquals(listOf("gate" to "10.8.0.5", "gateb" to "10.9.0.5"), network.machines[1].places)
            assertEquals("10.8.0.5", network.machines[1].vpnIp)
            // gate keeps itself current; what is no machine's name is left out
            assertEquals(listOf("sh3"), network.changed)
            // a newer kiwi-server alone: Update everything brings it; only the network's machines
            assertEquals(listOf("gate"), network.newerRelease)
            val gate = network.machines[0]
            assertEquals("master", gate.role)
            assertEquals("debian", gate.target)
            assertEquals(listOf("vpn-server", "control"), gate.modules)
            val sh3 = network.machines[1]
            assertEquals("write the ISO to a stick", sh3.next)
            assertEquals(listOf("no backup"), sh3.warnings)
            assertEquals(
                listOf(
                    Service("control.gate.home", "gate", admin = true),
                    Service("cloud.sh3.home", "sh3", admin = false),
                    Service("vault.sh3.home", "sh3", admin = false),
                ),
                network.services,
            )
        }
    }

    @Test
    fun readsTheLastLook() {
        FakeControlNode().use { node ->
            node.status = status
            val look = Reading.look(loggedIn(node))!!
            assertEquals(1795000000L, look.at)
            assertEquals(State.Warn, look.stateOf("gate"))
            assertEquals(listOf("a restart is waiting"), look.health["gate"]!!.problems)
            assertEquals(listOf("applied yesterday"), look.health["gate"]!!.notes)
            assertEquals(State.Down, look.stateOf("sh3"))
            assertEquals(
                listOf(Trouble("unreachable: timed out", "Is it switched on?", listOf(ProblemAction("Recovery", "", "", "recovery"), ProblemAction("Apply", "apply", "", "")))),
                look.health.getValue("sh3").troubles,
            )
            assertEquals(listOf(Trouble("a restart is waiting", "", emptyList())), look.health.getValue("gate").troubles)
            assertEquals(State.Unknown, look.stateOf("lab1"))
            val gate = look.health.getValue("gate")
            assertEquals(Container("nextcloud", "docker.io/nextcloud:31", "running", "healthy", true, false, true), gate.containers[0])
            assertEquals(listOf("nextcloud", "mc-survival", "stray"), gate.containers.map { it.name })
            assertEquals(listOf(true, true, false), gate.containers.map { it.well })
            assertEquals(listOf(KiwiUnit("kiwi-update", "failed", "failed")), gate.units)
            assertEquals(BackupStore(listOf("papaya" to 42, "sorbet" to 0), 1048576L), gate.backupStore)
            assertNull(look.health.getValue("sh3").backupStore)
            assertTrue(look.health.getValue("sh3").containers.isEmpty())
            assertNull(look.error)
        }
    }

    @Test
    fun noLookYet() {
        FakeControlNode().use { node ->
            assertNull(Reading.look(loggedIn(node)))
            assertTrue(Reading.network(loggedIn(node)).machines.isEmpty())
        }
    }

    @Test
    fun aLookThatFailedSaysWhy() {
        FakeControlNode().use { node ->
            node.status = """{"hosts": [], "error": "the fleet file does not load", "time": 5}"""
            val look = Reading.look(loggedIn(node))!!
            assertEquals("the fleet file does not load", look.error)
            assertTrue(look.health.isEmpty())
        }
    }

    @Test
    fun readsTheActivity() {
        FakeControlNode().use { node ->
            node.activity = """
                {"jobs": [{"id": "20261118-054012-a1b2c3", "action": "apply", "hosts": ["papaya"], "user": "owner",
                           "state": "done", "started": 1795000000.5, "ended": null, "rc": 0}],
                 "entries": [{"time": "2026-11-18T05:40:12+0100", "user": "phone", "what": "fetched the fleet", "address": "10.9.0.7"},
                             {"time": "2026-11-18T05:39:00+0100", "user": "owner", "what": "logins shown", "hosts": ["papaya"]}]}
            """
            val activity = Reading.activity(loggedIn(node))
            assertEquals(listOf(Job("20261118-054012-a1b2c3", "apply", listOf("papaya"), "owner", "done")), activity.jobs)
            assertEquals("fetched the fleet", activity.entries[0].what)
            assertEquals(listOf("papaya"), activity.entries[1].machines)
        }
    }

    @Test
    fun readsTheLoginsOfAMachine() {
        FakeControlNode().use { node ->
            node.logins = """
                {"host": "papaya", "logins": [
                  {"module": "cloud", "label": "Nextcloud", "address": "https://cloud.papaya.home", "user": "admin",
                   "has_password": true, "password": "correct horse", "note": ""},
                  {"module": "vault", "label": "Vaultwarden", "address": "https://vault.papaya.home", "user": "",
                   "has_password": false, "password": "", "note": "the first account is yours"}]}
            """
            val logins = Reading.logins(loggedIn(node), "papaya")
            assertEquals(Login("Nextcloud", "https://cloud.papaya.home", "admin", "correct horse", ""), logins[0])
            assertNull(logins[1].password)
            assertEquals("the first account is yours", logins[1].note)
        }
    }

    @Test
    fun anOlderControlNodeKeepsItsLoginsAndTheAppStaysLoggedIn() {
        FakeControlNode().use { node ->
            // a token gone stale is that, on a control node that hands logins to a controller
            val api = loggedIn(node).apply { token = "gone"; renew = null }
            assertEquals(Problem.LoggedOut, problem { Reading.logins(api, "papaya") })
        }
        FakeControlNode(old = true).use { node ->
            assertEquals(Problem.OldControlNode, problem { Reading.logins(loggedIn(node), "papaya") })
        }
        // a name that is none never leaves the phone
        FakeControlNode().use { node ->
            assertEquals(Problem.BadAnswer, problem { Reading.logins(loggedIn(node), "../status") })
            assertFalse(node.requests.any { it.contains("status") })
        }
    }

    @Test
    fun withoutATokenItIsLoggedOut() {
        FakeControlNode().use { node ->
            val api = ControlApi(node.url, node.ca.pem, token = "stale")
            assertEquals(Problem.LoggedOut, problem { Reading.network(api) })
            assertEquals(Problem.LoggedOut, problem { Reading.look(api) })
        }
    }

    @Test
    fun anOlderControlNodeIsToldApart() {
        FakeControlNode(old = true).use { node ->
            assertEquals(Problem.OldControlNode, problem { Reading.network(loggedIn(node)) })
        }
    }

    @Test
    fun aMachineWithoutANameIsNoAnswer() {
        FakeControlNode().use { node ->
            node.machines = """{"hosts": [{"hostname": "x.home"}]}"""
            assertEquals(Problem.BadAnswer, problem { Reading.network(loggedIn(node)) })
        }
    }

    @Test
    fun `an answer bigger than any the control node gives is not read to its end`() {
        FakeControlNode().use { node ->
            val invite = Invite.parse(node.newInvite())
            val fleet = Controller.fleetOf(invite)
            val key = AgeKey.new(combined = fleet.combined)
            val api = Controller.login(Controller.join(invite, fleet, "phone", key), key)
            node.status = "{\"x\": \"" + "a".repeat(8 * 1024 * 1024 + 10) + "\"}"
            val e = org.junit.Assert.assertThrows(KiwiException::class.java) { api.call("GET", "/api/status") }
            org.junit.Assert.assertEquals(Problem.BadAnswer, e.problem)
        }
    }
}
