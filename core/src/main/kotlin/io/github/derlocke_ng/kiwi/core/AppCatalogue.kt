package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonObject

/** Apps of one category, as the control page's picker groups them. */
data class AppGroup(val category: String, val apps: List<Choice>)

/**
 * The apps a machine may run, by category, and which of them each preset starts with: `apps` and `presets` of
 * `GET /api/machines/add` and of `GET /api/setup?apps=1`, the same picker as Kiwi Server's and the page's.
 */
data class AppCatalogue(val groups: List<AppGroup> = emptyList(), val presets: Map<String, List<String>> = emptyMap()) {
    /** What is ticked: the owner's [own] ticks (names with commas between, "" for none), else [preset]'s. */
    fun ticked(own: String?, preset: String?): List<String> = own?.split(',')?.filter { it.isNotBlank() } ?: presets[preset].orEmpty()

    companion object {
        internal fun of(j: JsonObject) = AppCatalogue(
            groups = j.objects("apps").map { g ->
                AppGroup(
                    g.text("category").orEmpty(),
                    g.objects("apps").mapNotNull { a -> a.text("name")?.takeIf { it.isNotEmpty() }?.let { Choice(it, a.text("title").orEmpty().ifEmpty { it }, a.text("text").orEmpty()) } },
                )
            }.filter { it.apps.isNotEmpty() },
            presets = j.objects("presets").mapNotNull { p -> p.text("preset")?.let { it to p.texts("apps") } }.toMap(),
        )
    }
}
