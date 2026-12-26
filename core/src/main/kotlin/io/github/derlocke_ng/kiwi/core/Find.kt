package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** One thing the page's Find found (Ctrl+K in Kiwi Server): its kind (action, app, setting …), its words, and what it does. */
data class PageFound(val kind: String, val title: String, val where: String, val act: Act)

/** The page's Find (`GET /find`, kiwi-server's shared index): actions, apps and settings besides what Kiwi finds itself. */
object Find {
    /** What [text] finds, best first; null where the control node has no Find (an older one). */
    fun ask(api: ControlApi, text: String, at: String = ""): List<PageFound>? {
        val q = java.net.URLEncoder.encode(text.take(80), Charsets.UTF_8)
        val answer = api.call("GET", "/find?q=$q" + if (at.isNotEmpty()) "&at=" + java.net.URLEncoder.encode(at, Charsets.UTF_8) else "")
        return when (answer.status) {
            200 -> of(answer.json)
            401, 403 -> throw KiwiException(Problem.LoggedOut)
            else -> null
        }
    }

    fun of(json: JsonObject): List<PageFound>? {
        val found = json["found"] as? JsonArray ?: return null
        return found.filterIsInstance<JsonObject>().mapNotNull { o ->
            val act = Places.actOf(o) ?: return@mapNotNull null
            val title = (o["title"] as? JsonPrimitive)?.content.orEmpty().ifEmpty { return@mapNotNull null }
            PageFound((o["kind"] as? JsonPrimitive)?.content.orEmpty(), title, (o["where"] as? JsonPrimitive)?.content.orEmpty(), act)
        }
    }
}
