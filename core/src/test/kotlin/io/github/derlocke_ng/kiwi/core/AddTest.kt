package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AddTest {
    private fun loggedIn(node: FakeControlNode): ControlApi {
        val invite = Invite.parse(node.newInvite())
        val key = AgeKey.new()
        return Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
    }

    @Test
    fun `one Add - what it is, then its group, and what comes back`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            val choices = Add.choices(api)
            assertEquals(listOf("phone", "pc"), choices.kinds.map { it.kind })
            assertEquals(listOf("desktop", "managed", "vpn"), choices.pcWays.map { it.kind })
            assertEquals(listOf(true, false), choices.groups.map { it.admin })
            assertEquals("family", choices.defaultGroup)
            // this phone manages the network: not the usual group, which has the apps only
            assertEquals("admins", choices.ownGroup)
            val several = choices.copy(groups = listOf(AddGroup("boss", "", true, false), AddGroup("devices", "", true, false)))
            assertEquals("devices", several.ownGroup)
            assertEquals("", choices.copy(groups = choices.groups.filterNot { it.admin }).ownGroup)
            assertTrue(choices.vpn)

            val phone = Add.add(api, "phone", "annas-phone", "admins", manage = true)
            assertTrue(phone.link.contains("#join="))
            assertEquals(1795000900L, phone.until)
            assertFalse(phone.toString().contains("join"))
            val sent = node.added.last()
            assertEquals("true", (sent["manage"] as JsonPrimitive).content)
            assertEquals("everything", (sent["traffic"] as JsonPrimitive).content)

            assertEquals("KIWI-1234-5678", Add.add(api, "desktop", "annas-laptop", "family", manage = false).joinCode)
            val vpn = Add.add(api, "vpn", "router", "family", manage = true, everything = false)
            assertTrue(vpn.config.startsWith("[Interface]"))
            assertTrue(vpn.invite.contains("#join="))
            assertEquals("network", (node.added.last()["traffic"] as JsonPrimitive).content)

            assertEquals(Problem.BadName, assertThrows(KiwiException::class.java) { Add.add(api, "phone", "x-join", "", false) }.problem)
            assertEquals(Problem.BadAnswer, assertThrows(KiwiException::class.java) { Add.add(api, "toaster", "x", "", false) }.problem)
        }
    }

    @Test
    fun `a master that was not told of the new device is said in the control node's words`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            node.deviceConfig = "[Interface]\nPrivateKey = x\n"
            node.deviceConfigFull = node.deviceConfig
            assertEquals("", Add.add(api, "vpn", "router", "family", manage = false).said)
            assertEquals("", Devices.added(api, "tablet", "family").said)
            node.untold = "annas-phone was added to the VPN. crumble was not told: it gets it with its next update."
            assertEquals(node.untold, Add.add(api, "phone", "annas-phone", "family", manage = false).said)
            assertEquals(node.untold, Devices.added(api, "laptop", "family").said)
            // a desktop's code has no VPN of its own yet: nothing to say
            assertEquals("", Add.add(api, "desktop", "annas-laptop", "family", manage = false).said)
        }
    }

    @Test
    fun `invites that are out are listed and withdrawn, never with their code`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            node.invitesOut += """{"id": "a1", "for": "annas-phone", "by": "phone", "made": 1795000000, "expires": 1795000900, "phone": true}"""
            node.invitesOut += """{"id": "b2", "for": "", "by": "laptop", "made": 1795000100, "expires": 1795001000, "phone": false}"""
            val out = Add.invites(api)
            assertEquals(listOf(InviteOut("a1", "annas-phone", "phone", 1795000000L, 1795000900L, true), InviteOut("b2", "", "laptop", 1795000100L, 1795001000L, false)), out)
            assertEquals(listOf("b2"), Add.withdraw(api, "a1").map { it.id })
            assertEquals(Problem.Refused, assertThrows(KiwiException::class.java) { Add.withdraw(api, "a1") }.problem)
        }
    }
}
