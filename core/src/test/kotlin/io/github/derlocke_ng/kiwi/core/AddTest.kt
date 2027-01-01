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

    /** kiwi-server 2.454's own answer (`addone.person_field`). */
    @Test
    fun `a new account made with the device, its reset link given once`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            node.answerAs["/api/add"] = 200 to javaClass.getResource("/answers/add-new-account.json")!!.readText()
            val c = Add.choices(api)
            assertEquals("new-account,files", node.saysItCan["/api/add"])
            val (device, controller) = c.device!! to c.controller!!
            assertEquals("New account…", device.choices.last().second)
            assertEquals(emptyList<AccountField>(), device.beside("anna", false))
            assertEquals(listOf("new_account", "display"), device.beside("+", false).map { it.name })
            assertEquals(listOf("new_account", "display", "role"), controller.beside("+", true).map { it.name })
            val (name, display, role) = controller.beside("+", true)
            assertEquals(listOf(false, false, false, true), listOf("", "Carla", "-x", "carla").map { name.fits(it) })
            assertEquals(listOf(true, true), listOf("", "Carla Berg").map { display.fits(it) })
            assertEquals(listOf(false, false, true), listOf("", "king", "tech").map { role.fits(it) })

            // sent instead of a person, without what was left empty
            node.answerAs["/api/add"] = 200 to """{"link": "https://control.net.home/#join=x&as=y", "person": "carla", "reset_link": "https://id.net.home/ui/reset?token=abc"}"""
            val made = Add.add(api, "phone", "carlas-phone", "admins", manage = true, person = "+", account = mapOf("new_account" to "carla", "display" to " ", "role" to "viewer"))
            assertEquals("carla" to "https://id.net.home/ui/reset?token=abc", made.person to made.resetLink)
            assertFalse(made.toString().contains("token"))
            val body = kotlinx.serialization.json.Json.parseToJsonElement(node.bodies["/api/add"]!!) as kotlinx.serialization.json.JsonObject
            assertEquals(setOf("kind", "name", "group", "manage", "traffic", "new_account", "role"), body.keys)

            // the account was made, the device was not: its link is not lost, and the next try is that person's
            node.answerAs["/api/add"] = 409 to """{"error": "The account carla was created. A device called x exists already.", "person": "carla", "reset_link": "https://id.net.home/ui/reset?token=abc"}"""
            val half = assertThrows(AccountMade::class.java) { Add.add(api, "phone", "x", "admins", manage = false, person = "+", account = mapOf("new_account" to "carla")) }
            assertEquals(listOf("carla", "https://id.net.home/ui/reset?token=abc"), listOf(half.person, half.resetLink))
            assertTrue(half.said.startsWith("The account carla was created."))
            val next = c.with("carla")
            assertEquals(listOf(true, true), listOf(next.device!!, next.controller!!).map { it.fits("carla") })
            assertEquals("+", next.device!!.choices.last().first)
            // the account's own name taken: nothing was made, and no word of a device
            node.answerAs["/api/add"] = 409 to """{"error": "The account eva already exists."}"""
            val taken = assertThrows(KiwiException::class.java) { Add.add(api, "phone", "x", "admins", manage = false, person = "+", account = mapOf("new_account" to "eva")) }
            assertEquals(Problem.Refused to "The account eva already exists.", taken.problem to taken.words)
            node.answerAs["/api/add"] = 409 to """{"error": "a device called x exists already"}"""
            assertEquals(Problem.DeviceExists, assertThrows(KiwiException::class.java) { Add.add(api, "phone", "x", "admins", manage = false, person = "eva") }.problem)
            // an address and nothing else is shown as one
            node.answerAs["/api/add"] = 200 to """{"link": "https://x/#join=x", "person": "carla", "reset_link": "javascript:alert(1)"}"""
            assertEquals("", Add.add(api, "phone", "y", "admins", manage = false, person = "carla").resetLink)
        }
    }

    /** Nothing at all could be added there (31 Dec 2026, tried with a network of one machine): no group, and Kiwi wanted one. */
    @Test
    fun `without a master there is no VPN and no group, and devices come in all the same`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            node.answerAs["/api/add"] = 200 to """{"kinds": [], "pc_ways": [{"kind": "desktop"}, {"kind": "managed"}, {"kind": "vpn"}], "groups": [], "default_group": "", "vpn": false}"""
            val alone = Add.choices(api)
            assertEquals(listOf("desktop", "managed"), alone.ways.map { it.kind })
            assertEquals(listOf(true, true, false), listOf("phone", "desktop", "managed").map { alone.mayManage(it) })
            assertEquals(listOf(true, false), listOf("phone", "desktop").map { alone.mustManage(it) })
            node.answerAs.remove("/api/add")
            Add.add(api, "desktop", "annas-laptop", "", manage = true, vpn = false)
            assertEquals("false", (node.added.last()["vpn"] as JsonPrimitive).content)
            Add.add(api, "desktop", "annas-laptop", "family", manage = false)
            assertFalse("vpn" in node.added.last())
            val with = Add.choices(api)
            assertEquals(listOf("desktop", "managed", "vpn"), with.ways.map { it.kind })
            assertFalse(with.mustManage("phone"))
            assertFalse(with.copy(groups = with.groups.filterNot { it.admin }).mayManage("phone"))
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
    fun `whose a new device is, as the control node asks it`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            // an older control node, and one that asks nobody
            assertEquals(null to null, Add.choices(api).let { it.device to it.controller })
            Add.add(api, "desktop", "annas-laptop", "family", manage = false)
            assertFalse("person" in node.added.last())
            fun offers(person: String) = """{"kinds": [], "pc_ways": [], "groups": [], "default_group": "", "vpn": true, "person": $person}"""
            node.answerAs["/api/add"] = 200 to offers("""{"device": [], "controller": []}""")
            assertEquals(null, Add.choices(api).device)
            // with accounts: a choice, and a controller has to be somebody's
            node.answerAs["/api/add"] = 200 to offers(
                """{"device": [{"name": "person", "label": "Person", "help": "Offboard… removes the device with this person.", "required": false, "default": "", "type": "choice",
                    "choices": [{"value": "", "label": "Nobody"}, {"value": "anna", "label": "anna (Anna Berg)"}]}],
                  "controller": [{"name": "person", "label": "Person", "help": "", "required": true, "default": "", "type": "choice",
                    "choices": [{"value": "", "label": "Choose…"}, {"value": "anna", "label": "anna"}, {"value": "*", "label": "Shared: whoever is logged in"}]}]}""",
            )
            val with = Add.choices(api)
            assertEquals(listOf("" to "Nobody", "anna" to "anna (Anna Berg)"), with.device!!.choices)
            assertTrue(with.device!!.fits(""))
            assertFalse(with.device!!.fits("*"))
            assertFalse("somebody has to be chosen", with.controller!!.fits(""))
            assertTrue(with.controller!!.fits("*"))
            node.answerAs["/api/add"] = 200 to """{"kinds": [], "pc_ways": [], "groups": [{"name": "a", "admin": null}, {"name": "b", "admin": false}, {"name": "c", "admin": true}], "default_group": "", "vpn": true}"""
            assertEquals(listOf(true, false, false) to listOf(false, false, true), Add.choices(api).groups.let { g -> g.map { it.unknown } to g.map { it.admin } })
            // without: a name typed, those named before offered
            node.answerAs["/api/add"] = 200 to offers(
                """{"device": [{"name": "person", "label": "Person", "help": "", "required": false, "default": "", "type": "text", "pattern": "[a-z0-9][a-z0-9._-]{0,63}", "suggestions": ["carla"]}],
                  "controller": [{"name": "person", "type": "of a kind to come"}]}""",
            )
            val typed = Add.choices(api)
            assertEquals(listOf("carla"), typed.device!!.suggestions)
            assertEquals(listOf(true, true, false), listOf("", "eva-2", "Eva !").map { typed.device!!.fits(it) })
            assertEquals("a field this Kiwi does not know is not asked", null, typed.controller)
            node.answerAs.remove("/api/add")
            Add.add(api, "phone", "annas-phone", "family", manage = false, person = "anna")
            assertEquals("anna", (node.added.last()["person"] as JsonPrimitive).content)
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
