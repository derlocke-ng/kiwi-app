package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

/**
 * Something a person is to know of though Kiwi is closed (kiwi-server 2.412): an [emergency] told and taken by nobody,
 * or something odd, that happened and should not have. [text] is the control node's own short sentence, [at] seconds
 * since 1970. Never what happens as planned (the owner, 20 Dec 2026).
 */
data class Alert(val key: String, val text: String, val at: Long, val emergency: Boolean) {
    /** This one, apart from an earlier one of the same key: an emergency may come again. */
    val id: String get() = if (emergency) "e $key@$at" else "o $key"

    /** Somebody made a reset link for this phone's person (kiwi-server 2.460): nothing odd by itself, and it stands on Overview. */
    val resetLink: Boolean get() = !emergency && key.startsWith("reset-link:")

    companion object {
        /** `emergencies` and `odd` of `GET /api/watch`; null from a control node that says neither (older). */
        fun of(json: JsonObject): List<Alert>? {
            if ("emergencies" !in json && "odd" !in json) return null
            return read(json, "emergencies", "since", true) + read(json, "odd", "at", false)
        }

        private fun read(json: JsonObject, list: String, time: String, emergency: Boolean) = (json[list] as? JsonArray).orEmpty().mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val key = o.text("key")?.takeIf { it.isNotEmpty() && it.length <= 200 && it.none(Char::isISOControl) } ?: return@mapNotNull null
            // one line for a notification, whatever comes
            val text = o.text("text").orEmpty().map { if (it.isISOControl()) ' ' else it }.joinToString("").trim().take(160).ifEmpty { key }
            Alert(key, text, (o[time] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.toLong() ?: 0L, emergency)
        }.take(MOST)

        private const val MOST = 20
    }
}

/** What to do about the alerts of one look: [tell] anew, [change] the words of quietly, [gone]; and what is [told] from now on (id to text). */
data class AlertNews(val tell: List<Alert>, val change: List<Alert>, val gone: List<String>, val told: Map<String, String>) {
    companion object {
        /**
         * [now] beside what was [told] before; null: never asked yet. Then what was odd in the last day is taken as
         * known: the first look after an update of Kiwi is no reason to tell a day's worth at once.
         */
        fun of(now: List<Alert>, told: Map<String, String>?): AlertNews {
            val before = told ?: now.filter { !it.emergency }.associate { it.id to it.text }
            return AlertNews(
                tell = now.filter { it.id !in before },
                change = now.filter { a -> before[a.id]?.let { it != a.text } == true },
                gone = before.keys.filter { id -> now.none { it.id == id } },
                told = now.associate { it.id to it.text },
            )
        }
    }
}
