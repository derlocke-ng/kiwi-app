package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsTest {
    private fun problem(block: () -> Unit): KiwiException = assertThrows(KiwiException::class.java) { block() }

    private fun loggedIn(node: FakeControlNode): ControlApi {
        val invite = Invite.parse(node.newInvite())
        val key = AgeKey.new()
        return Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
    }

    // as kiwi-server's /api/settings gives one machine's form, shortened
    private val form = """
        {"host": "papaya", "groups": [
          {"id": "role", "title": "What it does", "help": "", "kind": "role", "advanced": false, "fields": [
            {"path": ["node", "modules"], "name": "node.modules", "type": "modules", "label": "Its parts", "help": "What runs on it.",
             "options": [{"value": "cloud", "label": "Nextcloud", "help": "Files"}, {"value": "vault", "label": "Vaultwarden"}],
             "placeholder": "", "value": ["cloud"], "inherited": ["cloud", "vault"], "secret": false, "set": true, "more": false}]},
          {"id": "base:Network", "title": "Network", "help": "", "kind": "base", "advanced": false, "fields": [
            {"name": "network.address", "type": "string", "label": "Fixed address", "help": "", "options": [], "placeholder": "192.168.2.61/24",
             "value": null, "inherited": null, "secret": false, "set": false, "more": false},
            {"name": "network.dns", "type": "list", "label": "Name servers", "help": "", "options": [], "placeholder": "",
             "value": ["1.1.1.1", "9.9.9.9"], "inherited": null, "secret": false, "set": true, "more": false},
            {"name": "updates.enabled", "type": "bool", "label": "Updates", "help": "", "options": [], "placeholder": "",
             "value": null, "inherited": true, "secret": false, "set": false, "more": false},
            {"name": "updates.days", "type": "enum", "label": "Day", "help": "", "options": [{"value": "Sun", "label": "Sunday"}], "placeholder": "",
             "value": "Sun", "inherited": "Sat", "secret": false, "set": true, "more": true},
            {"name": "env", "type": "map", "label": "Environment", "help": "", "options": [], "placeholder": "",
             "value": {"A": "1", "B": "two"}, "inherited": null, "secret": false, "set": true, "more": true},
            {"name": "admin.password", "type": "secret", "label": "Password", "help": "", "options": [], "placeholder": "",
             "value": null, "inherited": null, "secret": true, "set": true, "more": false}]},
          {"id": "module:vault", "title": "Vaultwarden", "help": "", "kind": "module", "advanced": true, "module": "vault", "off": true, "fields": [
            {"name": "vault.signups", "type": "bool", "label": "Sign-ups", "group": "People", "help": "", "options": [], "placeholder": "",
             "value": null, "inherited": false, "secret": false, "set": false, "more": false}]},
          {"id": "base:Empty", "title": "Empty", "help": "", "kind": "base", "advanced": true, "fields": []}]}
    """

    @Test
    fun `a machine's settings are read as the page's form has them`() {
        FakeControlNode().use { node ->
            node.settings = form
            val read = Settings.read(loggedIn(node), "papaya")
            assertEquals("papaya", read.host)
            // a group without a field is no group
            assertEquals(listOf("What it does", "Network", "Vaultwarden"), read.groups.map { it.title })
            // a module's group says which, and that it is off
            assertEquals("vault" to true, read.groups[2].let { it.module to it.off })
            assertEquals("" to false, read.groups[1].let { it.module to it.off })
            // a heading within a group is said before the label
            assertEquals("People: Sign-ups", read.groups[2].fields.single().label)
            val modules = read.groups[0].fields[0]
            assertEquals(listOf("cloud"), modules.modules)
            assertEquals(listOf("cloud", "vault"), modules.inheritedModules)
            assertEquals(Choice("cloud", "Nextcloud", "Files"), modules.choices[0])
            val net = read.groups[1].fields.associateBy { it.name }
            assertNull(net.getValue("network.address").value)
            assertEquals("192.168.2.61/24", net.getValue("network.address").placeholder)
            assertEquals("1.1.1.1 9.9.9.9", net.getValue("network.dns").value)
            assertEquals("yes", net.getValue("updates.enabled").shown)
            assertEquals("Sun", net.getValue("updates.days").value)
            assertTrue(net.getValue("updates.days").more)
            assertEquals("A=1\nB=two", net.getValue("env").value)
            assertTrue(net.getValue("env").multiline)
            val secret = net.getValue("admin.password")
            assertTrue(secret.secret && secret.set)
            assertNull(secret.value)
        }
    }

    @Test
    fun `a field's buttons come with their acts, and one without a way is left out`() {
        val form = Settings.of(
            kotlinx.serialization.json.Json.parseToJsonElement(
                """{"host": "quince", "groups": [{"id": "base", "title": "Machine", "fields": [
                {"path": ["mounts"], "name": "mounts", "type": "lines", "label": "Data disks", "value": [], "buttons": [
                 {"label": "Disks it has…", "do": "disks:quince", "style": "flat", "ask": null, "icon": "", "act": {"href": "/hosts/quince/disks", "type": "page"}},
                 {"label": "Erase all", "do": "erase:quince", "style": "destructive", "act": null},
                 {"label": "Run it", "do": "run:quince", "style": "", "act": {"post": "/run", "type": "job"}}]},
                {"path": ["quiet"], "name": "quiet", "type": "list", "label": "Muted warnings", "value": null}]}]}""",
            ) as JsonObject,
        )
        val fields = form.groups.single().fields
        assertEquals(listOf(FieldButton("Disks it has…", "flat", Act.Open("/hosts/quince/disks"))), fields.first { it.name == "mounts" }.buttons)
        assertTrue(fields.first { it.name == "quiet" }.buttons.isEmpty())
    }

    @Test
    fun `what changed is handed over as the control node takes it`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            val saved = Settings.save(
                api, "papaya",
                mapOf(
                    "network.dns" to Change.Text("9.9.9.9"),
                    "updates.enabled" to Change.Yes(false),
                    "node.modules" to Change.Modules(listOf("cloud", "vault")),
                    "admin.password" to Change.Clear,
                ),
                apply = true,
            )
            assertEquals(Saved(3, "20261208-100000-abc123", null, emptyMap()), saved)
            val body = node.settingsPosted.last()
            assertEquals(JsonPrimitive("papaya"), body["host"])
            assertEquals(
                JsonObject(
                    mapOf(
                        "network.dns" to JsonPrimitive("9.9.9.9"),
                        "updates.enabled" to JsonPrimitive(false),
                        "node.modules" to JsonArray(listOf(JsonPrimitive("cloud"), JsonPrimitive("vault"))),
                    ),
                ),
                body["values"],
            )
            assertEquals(JsonArray(listOf(JsonPrimitive("admin.password"))), body["clear"])

            // every machine's, without applying
            assertNull(Settings.save(api, null, mapOf("network.dns" to Change.Text("")), apply = false).job)
            assertEquals(JsonNull, node.settingsPosted.last()["host"])
            // an older control node says only how many
            node.savedAsNumber = true
            assertEquals(1, Settings.save(api, "papaya", mapOf("network.address" to Change.Text("10.0.0.9")), apply = false).saved)
        }
    }

    @Test
    fun `a wrong value is said by its field, and nothing is saved`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            val saved = Settings.save(api, "papaya", mapOf("network.address" to Change.Text("wrong")), apply = true)
            assertEquals(0, saved.saved)
            assertNull(saved.job)
            assertEquals(mapOf("network.address" to "not an address"), saved.wrong)
            assertEquals("no such host: nobody", problem { Settings.read(api, "nobody") }.detail)
            assertEquals(Problem.BadName, problem { Settings.read(api, "../x") }.problem)
        }
        FakeControlNode(old = true).use { node -> assertEquals(Problem.OldControlNode, problem { Settings.read(loggedIn(node), null) }.problem) }
    }

    @Test
    fun `values are written as text as the page writes them`() {
        assertEquals("a b", Settings.textOf("list", JsonArray(listOf(JsonPrimitive("a"), JsonPrimitive("b")))))
        assertEquals("a\nb", Settings.textOf("lines", JsonArray(listOf(JsonPrimitive("a"), JsonPrimitive("b")))))
        assertEquals("no", Settings.textOf("bool", JsonPrimitive(false)))
        assertEquals("8", Settings.textOf("int", JsonPrimitive(8)))
        assertNull(Settings.textOf("string", JsonNull))
        assertFalse(Field("x", "object", "", "", "", emptyList(), "{}", null, false, true, false).editable)
    }

    @Test
    fun `a nested block is shown and sent as the page's YAML, and only seen where a control node gives none`() {
        fun fields(vararg f: String) = Settings.of(kotlinx.serialization.json.Json.parseToJsonElement("""{"groups": [{"id": "g", "fields": [${f.joinToString()}]}]}""") as JsonObject).groups[0].fields
        val (vlans, standby, none, old, plain) = fields(
            """{"name": "network.vlans", "type": "object", "value": [{"id": 20, "name": "iot"}], "text": "- id: 20\n  name: iot", "inherited": [], "inherited_text": ""}""",
            """{"name": "keep_ready", "type": "object", "value": null, "text": "", "inherited": {"vault": "medlar"}, "inherited_text": "vault: medlar"}""",
            """{"name": "x", "type": "object", "value": null, "text": "", "inherited": null, "inherited_text": ""}""",
            """{"name": "y", "type": "object", "value": {"a": 1}, "inherited": null}""",
            """{"name": "z", "type": "string", "value": "b", "text": "not this"}""",
        )
        assertEquals("- id: 20\n  name: iot", vlans.value)
        assertTrue(vlans.editable && vlans.multiline)
        // not set here: what every machine has counts, as with any other setting
        assertNull(standby.value)
        assertEquals("vault: medlar", standby.shown)
        assertNull(none.value)
        assertNull(none.inherited)
        assertFalse(old.editable)
        assertEquals("b", plain.value)
        FakeControlNode().use { node ->
            Settings.save(loggedIn(node), "papaya", mapOf("network.vlans" to Change.Text("- id: 30\n  name: guests"), "keep_ready" to Change.Text("")), apply = false)
            val sent = node.settingsPosted.last()["values"] as JsonObject
            assertEquals(JsonPrimitive("- id: 30\n  name: guests"), sent["network.vlans"])
            assertEquals(JsonPrimitive(""), sent["keep_ready"])
        }
    }
}
