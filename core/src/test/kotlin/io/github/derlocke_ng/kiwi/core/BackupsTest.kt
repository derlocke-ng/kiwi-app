package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupsTest {
    private fun loggedIn(node: FakeControlNode): ControlApi {
        val invite = Invite.parse(node.newInvite())
        val key = AgeKey.new()
        return Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
    }

    @Test
    fun `a machine's snapshots are read by part, and one part brought back`() {
        FakeControlNode().use { node ->
            node.snapshots = """{"host": "papaya", "missed": ["backup.sorbet.home"],
              "parts": {"paperless": [["2026-12-08T03:00:11+01:00", ["gate"]]],
                        "cloud": [["2026-12-08T02:00:05+01:00", ["gate", "sorbet"]], ["2026-12-07T02:00:04+01:00", ["gate"]]],
                        "empty": []}}"""
            val api = loggedIn(node)
            val read = Backups.snapshots(api, "papaya")
            assertEquals(listOf("cloud", "paperless"), read.parts.keys.toList())
            assertEquals(Snapshot("2026-12-08T02:00:05+01:00", listOf("gate", "sorbet")), read.parts.getValue("cloud")[0])
            assertEquals(listOf("backup.sorbet.home"), read.missed)

            val job = Backups.restore(api, "papaya", "cloud", "2026-12-07T02:00:04+01:00")
            val made = node.jobs.getValue(job)
            assertEquals(listOf("restore", "papaya", "cloud", "2026-12-07T02:00:04+01:00"), listOf(made.action, made.hosts.single(), made.module, made.at))
            assertEquals("", node.jobs.getValue(Backups.restore(api, "papaya")).module)

            assertEquals("no such machine", assertThrows(KiwiException::class.java) { Backups.snapshots(api, "nobody") }.detail)
        }
        FakeControlNode(old = true).use { node ->
            assertEquals(Problem.OldControlNode, assertThrows(KiwiException::class.java) { Backups.snapshots(loggedIn(node), "papaya") }.problem)
        }
    }

    @Test
    fun `a machine with a long name has its snapshots asked for too`() {
        // as long as the control node takes a machine's name: not refused here as no name
        val long = "backup-server-in-the-basement-01"
        val e = runCatching { Backups.snapshots(ControlApi("https://localhost:1", null), long) }.exceptionOrNull() as? KiwiException
        org.junit.Assert.assertNotEquals(Problem.BadName, e?.problem)
    }
}
