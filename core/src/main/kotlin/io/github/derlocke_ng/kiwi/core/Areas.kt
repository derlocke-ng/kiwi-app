package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** An area of the page's menu (kiwi-server's areas.NAV): where it leads, its word, its line drawing, its group. */
data class AreaEntry(val to: String, val title: String, val icon: String, val group: String)

/**
 * The page's menu from the control node itself (`GET /api/areas`, kiwi-server 644): Kiwi draws More
 * from it, so an area the control node adds reaches the phone without a release of Kiwi.
 */
/** What the control node offers this phone's person: its [areas] (null: none said, Kiwi's own list) and whether anything [mayAdd] stand behind the +. */
data class PageMenu(val areas: List<AreaEntry>?, val mayAdd: Boolean)

object Areas {
    /** The + is left out where the control node says that its person may add nothing (a Viewer); one that says nothing of it: shown. */
    fun menuOf(json: JsonObject): PageMenu = PageMenu(of(json), (json["add"] as? JsonArray)?.isNotEmpty() ?: true)

    /** Its areas in their order; null from a control node without the list (Kiwi's own then). */
    fun read(api: ControlApi): PageMenu {
        val answer = api.call("GET", "/api/areas")
        return when (answer.status) {
            in 200..299 -> menuOf(answer.json)
            401, 403 -> throw KiwiException(Problem.LoggedOut)
            else -> PageMenu(null, true)
        }
    }

    fun of(json: JsonObject): List<AreaEntry>? {
        val nav = json["nav"] as? JsonArray ?: return null
        return nav.filterIsInstance<JsonObject>().mapNotNull { o ->
            fun s(k: String) = (o[k] as? JsonPrimitive)?.content.orEmpty()
            val to = s("to").takeIf { Places.pathOk(it) } ?: return@mapNotNull null
            val title = s("title").takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            AreaEntry(to, title, s("icon"), s("group"))
        }.takeIf { it.isNotEmpty() }
    }
}
