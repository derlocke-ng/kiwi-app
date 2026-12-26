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

    @Test
    fun `Documents for audits - the page's slot, a language of the page's, a zip`() {
        val place = kotlinx.serialization.json.Json.parseToJsonElement(
            """{"parts": [{"kind": "pages", "items": [{"key": "base:Documents", "title": "Documents for audits",
            "parts": [{"kind": "slot", "name": "documents", "title": "Documents for audits"}]},
            {"key": "x", "title": "X", "parts": [{"kind": "slot", "name": "other"}]}]}]}""",
        ) as kotlinx.serialization.json.JsonObject
        val layout = SettingsPages.of(place)!!
        org.junit.Assert.assertEquals(listOf("base:Documents"), layout.sections.map { it.key })
        org.junit.Assert.assertEquals(listOf(SettingsPart.Documents), layout.sections[0].parts)
        org.junit.Assert.assertEquals("/settings/documents.zip?lang=en", SettingsPages.documents("en"))
        org.junit.Assert.assertEquals("/settings/documents.zip?lang=de", SettingsPages.documents("&x=1"))
        org.junit.Assert.assertTrue(SettingsPages.isZip(byteArrayOf(0x50, 0x4b, 3, 4, 0)))
        org.junit.Assert.assertFalse(SettingsPages.isZip("<!doctype".toByteArray()))
    }
}
