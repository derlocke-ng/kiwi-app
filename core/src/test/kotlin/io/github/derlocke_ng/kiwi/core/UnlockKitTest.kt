package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class UnlockKitTest {
    private val inside = """{"made": 1765600000, "sum": "sum-1", "machines": [
      {"name": "damson", "addresses": ["192.168.1.2", "damson.example.internal", "10.10.0.1"], "port": 2222,
       "host_key": "ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAIExample", "password": "made-up-password", "ready": true, "dropbear": "2025.89", "pq": true, "tunnels": [{"master": "crumble", "address": "10.10.0.1", "port": 61009}, {"master": "x", "address": "evil.example.org", "port": 22}, {"master": "y", "address": "10.11.0.1", "port": 0}]},
      {"name": "quince", "addresses": ["192.168.1.3"], "port": 2222, "host_key": "", "password": "another", "ready": false, "dropbear": "2020.81", "pq": false}]}"""

    @Test
    fun `the kit is fetched for this key, kept closed and opened with it`() {
        FakeControlNode().use { node ->
            node.kitInside = inside
            val invite = Invite.parse(node.newInvite())
            val key = AgeKey.new()
            val api = Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)

            assertEquals(KitState("sum-1", false, emptyList(), emptyList()), UnlockKit.state(api))
            val ssh = SshKey.new()
            assertEquals("boot-keys-1", UnlockKit.setKey(api, ssh.public))
            assertEquals(ssh.public, node.unlockKeys["phone"])
            assertTrue(UnlockKit.state(api)!!.key)

            val kept = UnlockKit.fetch(api, key)
            assertEquals("sum-1", kept.sum)
            assertEquals(key.public, kept.forKey)
            // what rests on the phone is the age file, not what is in it
            assertTrue("made-up-password" !in kept.blob.decodeToString())
            val opened = UnlockKit.open(kept, key)
            assertEquals(KitMachine("damson", listOf("192.168.1.2", "damson.example.internal", "10.10.0.1"), 2222, "ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAIExample", true, true, listOf(KitTunnel("crumble", "10.10.0.1", 61009))), opened.machines[0])
            // a kit from before has none; a name or no port is no tunnel
            assertEquals(false, opened.machines[1].pq)
            assertEquals("made-up-password", opened.password("damson"))
            assertTrue("made-up-password" !in opened.toString())
            // another key opens nothing
            assertEquals(Problem.WrongKey, assertThrows(KiwiException::class.java) { UnlockKit.open(kept, AgeKey.new()) }.problem)

            UnlockKit.setKey(api, null)
            assertNull(node.unlockKeys["phone"])
        }
    }

    @Test
    fun `a boot system's one address through every master is a way like a tunnel`() {
        fun ways(boot: String) = UnlockKit.whereFrom("""{"machines": [{"name": "lime", "addresses": ["192.168.1.20"], "port": 2222, "host_key": "k", "ready": true, "boot": $boot}]}""").single()
        val lime = ways("""{"name": "lime-boot.home", "address": "10.8.240.5", "port": 22}""")
        assertEquals(listOf(KitTunnel(UnlockKit.EVERY_MASTER, "10.8.240.5", 22)), lime.tunnels)
        // kept for the look with Kiwi closed, and read again
        assertEquals(listOf(lime), UnlockKit.whereFrom(UnlockKit.where(listOf(lime))))
        // no master carries it yet; a name is not looked up for a password's way
        listOf("null", """{"name": "lime-boot.home", "address": "lime-boot.home", "port": 22}""", """{"address": "10.8.240.5", "port": 0}""")
            .forEach { assertEquals(it, emptyList<KitTunnel>(), ways(it).tunnels) }
    }

    @Test
    fun `an older control node has no kit`() {
        FakeControlNode().use { node ->
            val invite = Invite.parse(node.newInvite())
            val key = AgeKey.new()
            val api = Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
            assertNull(UnlockKit.state(api))
        }
        FakeControlNode(old = true).use { node ->
            val invite = Invite.parse(node.newInvite())
            val key = AgeKey.new()
            val api = Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
            assertNull(UnlockKit.state(api))
        }
    }

    @Test
    fun `the SSH key is Ed25519 as OpenSSH writes it, and comes back from its seed`() {
        val key = SshKey.new()
        assertTrue(Regex("ssh-ed25519 [A-Za-z0-9+/]{60,80}={0,2}").matches(key.public))
        assertEquals(key.public, SshKey.of(key.seed).public)
        assertEquals("SshKey", key.toString())
    }

    @Test
    fun `a token that ended is renewed with the key in memory, unseen`() {
        FakeControlNode().use { node ->
            val invite = Invite.parse(node.newInvite())
            val key = AgeKey.new()
            val api = Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
            val before = api.token
            node.forgetTokens()
            assertEquals(200, api.call("GET", "/api/fleet/revision").status)
            assertTrue(api.token != before)
            // a post too: sent once more with the new token
            node.forgetTokens()
            assertEquals("boot-keys-1", UnlockKit.setKey(api, SshKey.new().public))
            // where it cannot get one, it stays refused
            api.renew = null
            node.forgetTokens()
            assertEquals(401, api.call("GET", "/api/fleet/revision").status)
        }
    }
}
