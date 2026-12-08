package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FirmwareTest {
    private fun loggedIn(node: FakeControlNode): ControlApi {
        val invite = Invite.parse(node.newInvite())
        val key = AgeKey.new()
        return Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
    }

    // as kiwi-server's firmware.offer gives it
    private val offered = """{"list": "System Firmware 1.2 → 1.3 and UEFI dbx 371 → 405", "count": 2,
        "only": "a1b2c3:1.3,d4e5f6:405", "restart": "It restarts in its update window (03:00).", "needs_restart": true,
        "window": true, "now": "Its services are away for a few minutes.",
        "ask": "Install the firmware updates on papaya? System Firmware 1.2 → 1.3 and UEFI dbx 371 → 405. It restarts in its update window (03:00).",
        "ask_now": "Install the firmware updates on papaya and restart it now? …"}"""

    @Test
    fun `what fwupd offers is read, and installed exactly as shown`() {
        FakeControlNode().use { node ->
            node.firmware["papaya"] = offered
            val api = loggedIn(node)
            val f = Firmware.of(api, "papaya")!!
            assertEquals(2, f.count)
            assertEquals("a1b2c3:1.3,d4e5f6:405", f.only)
            assertTrue(f.needsRestart)
            assertTrue(f.ask.startsWith("Install the firmware updates on papaya?"))
            assertNull(Firmware.of(api, "sorbet"))

            Jobs.start(api, "firmware-now", listOf("papaya"), at = f.only)
            val job = node.jobs.values.last()
            assertEquals("firmware-now", job.action)
            assertEquals("a1b2c3:1.3,d4e5f6:405", job.at)

            assertEquals(Problem.Refused, assertThrows(KiwiException::class.java) { Firmware.of(api, "kumquat") }.problem)
            assertEquals(Problem.BadName, assertThrows(KiwiException::class.java) { Firmware.of(api, "../x") }.problem)
        }
    }

    @Test
    fun `an older control node offers nothing`() {
        FakeControlNode(old = true).use { node -> assertNull(Firmware.of(loggedIn(node), "papaya")) }
    }
}
