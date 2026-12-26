package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsPagesTest {
    private fun place(s: String) = Json.parseToJsonElement(s) as JsonObject

    @Test
    fun sectionsUnderTheirHeadings() {
        val layout = SettingsPages.of(
            place(
                """{"key": "settings", "parts": [{"kind": "pages", "said": "", "only": {"label": "Overrides only", "on": false},
                "items": [{"heading": "This machine"},
                  {"key": "base:Machine", "title": "Machine", "parts": [{"kind": "group", "title": "Machine", "rows": [
                    {"title": "Host name", "field": {"name": "hostname"}},
                    {"title": "Next install", "sub": "Disks", "expand": [{"title": "Target", "field": {"name": "target"}}]}]}]},
                  {"heading": "Nothing under it"},
                  {"heading": "Apps"},
                  {"key": "parts", "title": "Add or remove", "parts": [{"kind": "apps", "name": "node.modules"}]},
                  {"key": "mod:vault", "title": "Vaultwarden", "tip": "Passwords (Vaultwarden)", "module": "vault", "off": true,
                   "parts": [{"kind": "group", "title": "Exposure", "desc": "Always on the VPN", "rows": [{"title": "Public", "field": {"name": "open.vault.vault.public"}}]}]},
                  {"key": "base:Documents", "title": "Documents for audits", "parts": [{"kind": "slot", "title": "Documents"}]}]}]}""",
            ),
        )!!
        assertEquals(listOf("This machine", "Apps"), layout.items.filterIsInstance<SettingsItem.Heading>().map { it.text })
        assertEquals(listOf("base:Machine", "parts", "mod:vault"), layout.sections.map { it.key })
        assertEquals(listOf("hostname", "target"), layout.fieldsOf(layout.sections[0]))
        assertEquals("mod:vault", layout.sectionOf("open.vault.vault.public")!!.key)
        assertEquals(true, layout.sections[2].off)
        assertEquals("Overrides only", layout.only)
    }

    @Test
    fun noPagesNoLayout() {
        assertNull(SettingsPages.of(place("""{"key": "settings", "parts": [{"kind": "group", "rows": []}]}""")))
        assertNull(SettingsPages.of(null))
        assertEquals("/hosts/quince/settings", SettingsPages.path("quince"))
        assertEquals("/settings", SettingsPages.path(null))
    }

    @Test
    fun theSectionAskedFor() {
        assertEquals("/hosts/quince/settings?section=base%3ADisk%20unlock", SettingsPages.path("quince", "base:Disk unlock"))
        assertEquals("/settings", SettingsPages.path(null, ""))
        val layout = SettingsPages.of(place("""{"parts": [{"kind": "pages", "at": "base:Disk unlock", "items": [
            {"key": "base:Disk unlock", "title": "Disk unlock", "parts": [{"kind": "group", "rows": [{"title": "At boot", "field": {"name": "nbde.leash"}}]}]}]}]}"""))!!
        assertEquals("base:Disk unlock", layout.at)
    }
}
