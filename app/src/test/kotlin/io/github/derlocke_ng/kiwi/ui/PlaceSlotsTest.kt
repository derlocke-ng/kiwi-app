package io.github.derlocke_ng.kiwi.ui

import io.github.derlocke_ng.kiwi.core.Places
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** What the page leaves to each side to draw: nothing of it unknown to Kiwi. */
class PlaceSlotsTest {
    private val known = PlaceSlots.DRAWN + PlaceSlots.ELSEWHERE + PlaceSlots.PAGE_ONLY + PlaceSlots.MISSING

    @Test
    fun `no page kept for the tests has a slot Kiwi does not know`() {
        val files = File(javaClass.getResource("/places")!!.toURI()).listFiles()!!.filter { it.extension == "json" }
        val slots = files.flatMap { f -> PlaceSlots.of(Json.parseToJsonElement(f.readText())).map { it to f.name } }
        assertTrue("the pages have some", slots.any { it.first == "details" })
        assertEquals(emptyList<Pair<String, String>>(), slots.filter { it.first !in known })
    }

    @Test
    fun `each one said to be drawn is`() {
        val app = File("src/main/kotlin/io/github/derlocke_ng/kiwi/ui/KiwiApp.kt").readText()
        val drawn = app.substringAfter("val placeSlot:").substringBefore("val usePlaces")
        PlaceSlots.DRAWN.forEach { assertTrue(it, "\"$it\" ->" in drawn) }
    }

    @Test
    fun `the trial knows the same ones`() {
        val net = File("../tests/emulator/node/net.py").readText()
        val list = Regex("KIWI_SLOTS = set\\(\"([^\"]*)\"").find(net)!!.groupValues[1].split(' ').toSet()
        assertEquals(known, list)
    }

    @Test
    fun `the QR code of Use this network holds the link the page names`() {
        fun place(link: String) = Places.of(
            Json.parseToJsonElement("""{"acts": {}, "place": {"key": "use", "title": "Use this network", "parts": [{"kind": "slot", "name": "use-code", "data": []},
                {"kind": "group", "title": "", "rows": [{"title": "Scan it in Kiwi", "sub": "Use a network"}, {"title": "Link", "sub": "$link", "copy": true}]}]}}""") as JsonObject,
        )
        assertEquals("https://status.papaya.home/#use=ab12CD", PlaceSlots.useLink(place("https://status.papaya.home/#use=ab12CD")))
        assertNull(PlaceSlots.useLink(place("https://status.papaya.home/")))
        assertNull(PlaceSlots.useLink(null))
    }
}
