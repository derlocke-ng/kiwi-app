package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A join's own place (kiwi-server 543): each master says whether it loaded the new key before the answer comes. */
class MastersReadyTest {
    private fun json(s: String) = Json.parseToJsonElement(s) as JsonObject

    @Test
    fun `each master as the answer names it, in the config's order`() {
        val m = Devices.mastersOf(json("""{"config": "x", "masters": [{"name": "gate", "ready": true}, {"name": "gate-b", "ready": false}, {"name": "gate-c", "ready": null}]}"""))
        assertEquals(listOf(MasterReady("gate", true), MasterReady("gate-b", false), MasterReady("gate-c", null)), m)
    }

    @Test
    fun `an older control node says nothing`() {
        assertNull(Devices.mastersOf(json("""{"config": "x"}""")))
        assertFalse(Devices.waitsFor(null, 0))
        assertFalse(Devices.waitsFor(emptyList(), 0))
    }

    @Test
    fun `the join waits only for the master it leaves through`() {
        val m = listOf(MasterReady("gate", true), MasterReady("gate-b", false), MasterReady("gate-c", null))
        assertFalse(Devices.waitsFor(m, 0))
        assertTrue(Devices.waitsFor(m, 1))
        assertTrue(Devices.waitsFor(m, 2))
        // a master the answer does not name: not known
        assertTrue(Devices.waitsFor(m, 3))
    }

    @Test
    fun `a ready that is no boolean is not known`() {
        assertEquals(listOf(MasterReady("gate", null)), Devices.mastersOf(json("""{"masters": [{"name": "gate", "ready": "true"}]}""")))
    }
}
