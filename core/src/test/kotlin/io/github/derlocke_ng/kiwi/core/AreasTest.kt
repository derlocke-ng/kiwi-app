package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AreasTest {
    private fun of(text: String) = Areas.of(Json.parseToJsonElement(text) as JsonObject)

    @Test
    fun `the page's menu is read in its order, a path of the control node only`() {
        val read = of(
            """{"nav": [{"to": "/", "title": "Home", "icon": "home", "group": ""},
                       {"to": "/compliance", "title": "Compliance", "icon": "shield", "group": "Safety"},
                       {"to": "https://elsewhere", "title": "Out", "icon": "x", "group": "More"},
                       {"to": "/help", "title": "", "icon": "help", "group": "More"}],
                "add": [], "machine_menu": []}""",
        )!!
        assertEquals(listOf(AreaEntry("/", "Home", "home", ""), AreaEntry("/compliance", "Compliance", "shield", "Safety")), read)
        assertNull(of("""{"nav": []}"""))
        assertNull(of("""{"error": "log in"}"""))
    }
}
