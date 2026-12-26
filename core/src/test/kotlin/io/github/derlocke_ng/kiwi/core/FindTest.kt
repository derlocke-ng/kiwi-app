package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FindTest {
    private fun found() = Find.of(Json.parseToJsonElement(javaClass.getResource("/find.json")!!.readText()) as JsonObject)!!

    /** Each as the page has it: a page to open, a job to start, a file to save; in the page's order. */
    @Test
    fun whatThePageFoundIsWhatItDoes() {
        val found = found()
        assertEquals("Backups", found.first().title)
        assertEquals(Act.Open("/backups"), found.first().act)
        val now = found.first { it.title == "Back up lime now" }
        assertEquals("action", now.kind)
        assertTrue(now.act is Act.Send && (now.act as Act.Send).path == "/run")
        assertTrue(found.first { it.title.startsWith("Back up the network") }.act is Act.Download)
        assertTrue(found.any { it.kind == "setting" || it.kind == "app" })
    }

    @Test
    fun anOlderControlNodeHasNone() {
        assertNull(Find.of(JsonObject(emptyMap())))
    }
}
