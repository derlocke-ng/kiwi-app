package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/** A row of a settings section: a setting ([field], its name in the form), or a fold ([expand]: "More", "Next install"), or a line alone. */
data class SettingsRow(val title: String, val sub: String, val field: String, val expand: List<SettingsRow> = emptyList())

/** What a section shows: groups of rows, or the apps a machine runs (the form's module list, [field]). */
sealed interface SettingsPart {
    /** [desc]: its line; [info]: what the group is, behind its ⓘ. */
    data class Group(val title: String, val desc: String, val info: String, val rows: List<SettingsRow>) : SettingsPart
    data class Apps(val field: String) : SettingsPart

    /** Network settings' Documents for audits: drafts for an auditor, as a zip ([SettingsPages.documents]). */
    data object Documents : SettingsPart
}

/** The list of sections: a heading ("This machine", "Apps"), or a section with its parts. An app's own ([module]) shows only while it is on. */
sealed interface SettingsItem {
    data class Heading(val text: String) : SettingsItem
    data class Section(val key: String, val title: String, val tip: String, val module: String, val off: Boolean, val parts: List<SettingsPart>) : SettingsItem
}

/**
 * Settings as the control page lays them out (kiwi-server's `ui.settings_place`, a part of kind `pages`): the sections in
 * a list, each with its groups. Kiwi draws the fields from `/api/settings` by their names, and saves there: only the layout
 * is the page's. [only]: the label of the page's switch for what this machine sets itself (null for Network settings).
 */
/** [at]: the section the page opens at, where it was asked for one (`?section=`, an older name taken as it is now). */
data class SettingsLayout(val items: List<SettingsItem>, val only: String?, val said: String, val at: String = "") {
    val sections: List<SettingsItem.Section> get() = items.filterIsInstance<SettingsItem.Section>()

    /** Every field's name in [s], in its order, the folded ones too. */
    fun fieldsOf(s: SettingsItem.Section): List<String> = s.parts.flatMap { p ->
        when (p) {
            is SettingsPart.Apps -> listOf(p.field)
            SettingsPart.Documents -> emptyList()
            is SettingsPart.Group -> p.rows.flatMap { r -> listOf(r.field) + r.expand.map { it.field } }.filter { it.isNotEmpty() }
        }
    }

    /** The section that shows [field], if any. */
    fun sectionOf(field: String): SettingsItem.Section? = sections.firstOrNull { field in fieldsOf(it) }
}

object SettingsPages {
    /** The place of a machine's settings, or of every machine's (Network settings). */
    fun path(host: String?, section: String? = null): String =
        path(host) + (section?.takeIf { it.isNotEmpty() }?.let { "?section=" + java.net.URLEncoder.encode(it, "UTF-8").replace("+", "%20") } ?: "")

    fun path(host: String?): String = host?.let { "/hosts/$it/settings" } ?: "/settings"

    /** The languages Documents for audits are written in, as the page offers them: (its value, its name). */
    val DOCUMENT_LANGUAGES = listOf("de" to "Deutsch", "en" to "English")

    /** Where the documents for audits in [lang] are fetched (a zip). */
    fun documents(lang: String): String = "/settings/documents.zip?lang=" + (lang.takeIf { l -> DOCUMENT_LANGUAGES.any { it.first == l } } ?: "de")

    /** Whether [head] begins as a zip does. */
    fun isZip(head: ByteArray): Boolean = head.size >= 4 && head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte() && head[2] == 3.toByte() && head[3] == 4.toByte()

    /** The layout in a place's parts; null where it has none (a control node from before, or none at all). */
    fun of(place: JsonObject?): SettingsLayout? {
        val pages = (place?.get("parts") as? JsonArray)?.filterIsInstance<JsonObject>()?.firstOrNull { it.str("kind") == "pages" } ?: return null
        val items = (pages["items"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>().mapNotNull { it ->
            val heading = it.str("heading")
            if (heading.isNotEmpty()) return@mapNotNull SettingsItem.Heading(heading)
            val key = it.str("key").ifEmpty { return@mapNotNull null }
            val parts = (it["parts"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>().mapNotNull { p ->
                when (p.str("kind")) {
                    "apps" -> p.str("name").takeIf { n -> n.isNotEmpty() }?.let { n -> SettingsPart.Apps(n) }
                    "group" -> SettingsPart.Group(p.str("title"), p.str("desc"), p.str("info"), rows(p["rows"])).takeIf { g -> g.rows.isNotEmpty() }
                    // the page's slot: the form is Kiwi's own, the file the control node's
                    "slot" -> SettingsPart.Documents.takeIf { _ -> p.str("name") == "documents" }
                    else -> null
                }
            }
            if (parts.isEmpty()) return@mapNotNull null
            SettingsItem.Section(key, it.str("title").ifEmpty { key }, it.str("tip"), it.str("module"), (it["off"] as? JsonPrimitive)?.booleanOrNull == true, parts)
        }
        // a heading with no section under it goes
        val kept = items.filterIndexed { i, it -> it !is SettingsItem.Heading || items.getOrNull(i + 1) is SettingsItem.Section }
        if (kept.none { it is SettingsItem.Section }) return null
        val only = (pages["only"] as? JsonObject)?.str("label")?.takeIf { it.isNotEmpty() }
        return SettingsLayout(kept, only, pages.str("said"), pages.str("at"))
    }

    private fun rows(e: Any?): List<SettingsRow> = (e as? JsonArray).orEmpty().filterIsInstance<JsonObject>().mapNotNull { r ->
        val field = (r["field"] as? JsonObject)?.str("name").orEmpty()
        val expand = rows(r["expand"])
        val title = r.str("title")
        if (field.isEmpty() && expand.isEmpty() && title.isEmpty()) null else SettingsRow(title, r.str("sub"), field, expand)
    }

    private fun JsonObject.str(key: String): String = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()
}
