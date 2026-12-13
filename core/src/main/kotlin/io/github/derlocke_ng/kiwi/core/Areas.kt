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
object Areas {
    /** Its areas in their order; null from a control node without the list (Kiwi's own then). */
    fun read(api: ControlApi): List<AreaEntry>? {
        val answer = api.call("GET", "/api/areas")
        return when (answer.status) {
            in 200..299 -> of(answer.json)
            401, 403 -> throw KiwiException(Problem.LoggedOut)
            else -> null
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
