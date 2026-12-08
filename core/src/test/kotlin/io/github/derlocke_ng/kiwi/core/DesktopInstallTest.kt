package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopInstallTest {
    private fun loggedIn(node: FakeControlNode): ControlApi {
        val invite = Invite.parse(node.newInvite())
        val key = AgeKey.new()
        return Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
    }

    @Test
    fun `a desktop's install settings are read and what changed is saved`() {
        FakeControlNode().use { node ->
            node.desktopInstall = """{"desktop": "annas-laptop", "install": {"system": "fedora", "keymap": "de", "timezone": "Europe/Berlin", "lang": "de_DE.UTF-8",
                "disk": "auto", "disk_key": "secret-luks", "network": {"address": "192.168.2.80/24", "gateway": "192.168.2.1", "dns": ["192.168.2.30"]},
                "wifi": {"ssid": "home", "password_set": true}, "admin_key": ""},
                "systems": [{"value": "fedora", "label": "Fedora Workstation"}, {"value": "kinoite", "label": "Fedora Kinoite"}]}"""
            val api = loggedIn(node)
            val read = DesktopInstalls.read(api, "annas-laptop")
            assertEquals("fedora", read.system)
            assertFalse(read.dhcp)
            assertEquals("192.168.2.80/24", read.address)
            assertEquals("192.168.2.30", read.dns)
            assertEquals("home", read.wifiSsid)
            assertTrue(read.wifiPasswordSet)
            assertTrue(read.diskKeySet)
            assertEquals(listOf("fedora", "kinoite"), read.systems.map { it.value })
            // the LUKS password is not kept in what is read
            assertFalse(read.toString().contains("secret-luks"))

            DesktopInstalls.save(api, "annas-laptop", mapOf("system" to "kinoite", "nonsense" to "x"), dhcp = true, noWifi = true)
            val put = node.desktopPuts.last()
            assertEquals(setOf("system", "network", "wifi"), put.keys)
            assertEquals("dhcp", (put["network"] as JsonPrimitive).content)
            assertTrue(put["wifi"] is JsonNull)
            DesktopInstalls.save(api, "annas-laptop", emptyMap(), network = Triple("192.168.2.81/24", "192.168.2.1", "192.168.2.30"), wifiSsid = "guest")
            assertEquals("guest", ((node.desktopPuts.last()["wifi"] as JsonObject)["ssid"] as JsonPrimitive).content)

            val wrong = assertThrows(FormRefused::class.java) { DesktopInstalls.save(api, "annas-laptop", mapOf("keymap" to "xx")) }
            assertEquals("Which keyboard?", wrong.wrong["keymap"])
        }
    }
}
