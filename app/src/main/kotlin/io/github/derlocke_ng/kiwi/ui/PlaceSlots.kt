package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.core.PlaceAnswer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The slots of the page's places (kiwi-server's `ui.py`, `{"kind": "slot", "name": …}`): what each side draws itself. One that is in none of these
 * lists was left out without a word, and a button that led to it did nothing (Logins… until 30 Dec 2026): now it is a row that opens the page itself
 * ([onThePage]), so an older Kiwi has no dead button with a newer control node, and the trial (`net.py ways`) fails on it.
 */
internal object PlaceSlots {
    /** Drawn where they stand (KiwiApp, `placeSlot`). */
    val DRAWN = setOf("picture", "details", "logins", "next-step", "sshca-sign", "use-code")

    /** Kiwi's own elsewhere: above Overview, on its own screens for adding a machine and for the settings, or said as a notice. */
    val ELSEWHERE = setOf("next", "notices", "said", "hoster", "documents")

    /** The browser's alone: nothing is missing without them on a phone (a sentence beside, a page that reads itself again). */
    val PAGE_ONLY = setOf("extras", "ordered", "sentence", "progress")

    /** Known and not drawn yet, a row to the page as well: Use accounts for admins (`/controllers/accounts`) is switched on there. */
    val MISSING = setOf("switch")

    /** Whether the slot [name] is only on the page: one not drawn yet, or one this Kiwi does not know. */
    fun onThePage(name: String): Boolean = name !in DRAWN && name !in ELSEWHERE && name !in PAGE_ONLY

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

/** A part of the page that Kiwi does not draw: one row that opens the page itself. A button that leads to the slot [name] brings it into sight. */
@Composable
internal fun OnThePage(name: String, title: String, onPage: () -> Unit) {
    Column(Modifier.anchored(name, LocalAnchor.current).padding(top = 12.dp)) {
        BoxedList {
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onPage).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(title.ifEmpty { stringResource(R.string.part_on_the_page) }, style = MaterialTheme.typography.bodyLarge)
                    Text(stringResource(R.string.part_on_the_page_what), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(AreaIcons["out"], contentDescription = null)
            }
        }
    }
}
