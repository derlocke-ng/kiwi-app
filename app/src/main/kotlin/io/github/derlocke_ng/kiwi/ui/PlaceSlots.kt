package io.github.derlocke_ng.kiwi.ui

import io.github.derlocke_ng.kiwi.core.PlaceAnswer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The slots of the page's places (kiwi-server's `ui.py`, `{"kind": "slot", "name": …}`): what each side draws itself. One that is in none of these
 * lists is left out without a word, and a button that leads to it does nothing (Logins… until 30 Dec 2026): so the trial (`net.py ways`) fails on it.
 */
internal object PlaceSlots {
    /** Drawn where they stand (KiwiApp, `placeSlot`). */
    val DRAWN = setOf("picture", "details", "logins", "next-step", "sshca-sign", "use-code")

    /** Kiwi's own elsewhere: above Overview, on its own screens for adding a machine and for the settings, or said as a notice. */
    val ELSEWHERE = setOf("next", "notices", "said", "hoster", "documents")

    /** The browser's alone: nothing is missing without them on a phone. */
    val PAGE_ONLY = setOf("extras", "ordered")

    /** Not drawn yet: Use accounts for admins (`/controllers/accounts`) is switched on from the page. */
    val MISSING = setOf("sentence", "switch", "progress")

    fun of(place: JsonElement): List<String> = when (place) {
        is JsonObject -> (if ((place["kind"] as? JsonPrimitive)?.content == "slot") listOf((place["name"] as? JsonPrimitive)?.content.orEmpty()) else emptyList()) + place.values.flatMap(::of)
        is JsonArray -> place.flatMap(::of)
        else -> emptyList()
    }

    /** The link of Use this network (`/devices/use`), which its QR code holds: the page gives it as text beside. */
    fun useLink(shown: PlaceAnswer?): String? = shown?.place?.let(::texts)?.firstOrNull { USE.matches(it) }

    private fun texts(e: JsonElement): List<String> = when (e) {
        is JsonObject -> e.values.flatMap(::texts)
        is JsonArray -> e.flatMap(::texts)
        is JsonPrimitive -> listOf(e.content)
    }

    private val USE = Regex("https://[A-Za-z0-9.-]+(:[0-9]+)?/#use=[0-9A-Za-z]+")
}
