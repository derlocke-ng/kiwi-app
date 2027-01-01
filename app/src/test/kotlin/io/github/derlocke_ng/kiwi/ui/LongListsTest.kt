package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.Places
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Lists of a large network as kiwi-server cuts them (its long_lists, backlog 396): 50 rows, a search, Show 50 more. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h2400dp-420dpi")
class LongListsTest {
    @get:Rule
    val compose = createComposeRule()

    private fun place(name: String) = Places.of(Json.parseToJsonElement(javaClass.getResource("/places/$name.json")!!.readText()) as JsonObject)!!

    private fun ways(looks: (String, String) -> Unit, sent: (List<Pair<String, String>>) -> Unit = {}) =
        PlaceWays({ _, doing, then -> then(place("access_many").acts!![doing]) }, { _, _, typed, _ -> sent(typed) }, {}, {}, {}, {}, looks = looks)

    @Test
    fun `a list is searched on the control node, and 50 more come under it`() {
        var shown by mutableStateOf(place("accounts_many"))
        val asked = mutableListOf<String>()
        compose.setContent { PlaceScreen("/accounts", Shown(value = shown), {}, ways({ _, looks -> asked += looks })) }
        // who needs somebody is on top, also the one that would be the 78th
        compose.onNodeWithText("person-077").assertExists()
        compose.onNodeWithText("50 of 260").assertExists()
        compose.onNodeWithText("Show 50 more").performScrollTo().performClick()
        assertEquals("n-accounts=100", asked.last())

        compose.onNode(hasSetTextAction()).performScrollTo().performTextReplacement("07 ")
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        assertEquals("q-accounts=07", asked.last())
        shown = place("accounts_many_q")
        compose.waitForIdle()
        compose.onNodeWithText("person-107").assertExists()
        // what was typed stands there on, and is not asked again
        val times = asked.size
        compose.mainClock.advanceTimeBy(5_000)
        compose.onNode(hasSetTextAction()).performTextReplacement("")
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        assertEquals(times + 1 to "", asked.size to asked.last())
    }

    @Test
    fun `an area opened again shows every row, and its search is empty`() {
        var shown by mutableStateOf(place("accounts_many_q"))
        val asked = mutableListOf<String>()
        compose.setContent { PlaceScreen("/accounts", Shown(value = shown), {}, ways({ _, looks -> asked += looks })) }
        compose.onNode(hasSetTextAction() and hasText("07")).assertExists()
        shown = place("accounts_many")
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        compose.onNode(hasSetTextAction() and hasText("07")).assertDoesNotExist()
        // (the screen says once how it looks at its lists: as they come)
        assertEquals(listOf(""), asked)
    }

    @Test
    fun `what was switched before a search is saved with the rest`() {
        var shown by mutableStateOf(place("access_many"))
        var sent = emptyList<Pair<String, String>>()
        val ways = ways({ _, _ -> }, { sent = it })
        compose.setContent { PlaceScreen("/access", Shown(value = shown), {}, ways) }
        fun turn(machine: String) {
            compose.onNodeWithText(machine).performScrollTo().performClick()
            compose.waitForIdle()
            compose.onNodeWithText("All of it").performScrollTo().performClick()
            compose.onNodeWithText(machine).performScrollTo().performClick()
            compose.waitForIdle()
        }
        turn("m000")      // (was on)
        turn("m002")      // (was off)
        compose.onNode(hasSetTextAction() and hasText("Search family")).performScrollTo().performTextReplacement("m05")
        compose.mainClock.advanceTimeBy(1_000)
        shown = place("access_many_q")
        compose.waitForIdle()
        turn("m051")
        compose.onNodeWithText("Save").performClick()
        compose.waitForIdle()
        val names = sent.map { it.first }
        assertEquals("nothing is said twice", names.size, names.toSet().size)
        assertTrue("m.family.m000" !in names)
        assertEquals("yes", sent.toMap()["m.family.m002"])
        assertEquals("yes", sent.toMap()["m.family.m051"])
        // the rest as it was: what the page would send of the whole form, but for these three
        fun whole(name: String): Map<String, String> {
            val out = mutableMapOf<String, String>()
            fun walk(p: JsonObject) {
                p.objs("parts").forEach(::walk)
                p.objs("rows").forEach { r -> (listOf(r) + r.objs("expand")).mapNotNull { it.o("field") }.forEach { f ->
                    val v = if (f.s("kind") == "switch") (if (f.b("value")) "yes" else "") else f.s("value")
                    if (f.s("kind") != "switch" || v == "yes") out[f.s("name")] = v
                } }
            }
            walk(place(name).place!!)
            return out
        }
        assertEquals(whole("access_many") - "m.family.m000" + mapOf("m.family.m002" to "yes", "m.family.m051" to "yes"), sent.toMap() - "then")
        java.io.File("build/pictures").mkdirs()
        java.io.File("build/pictures/access-sent.json").writeText(kotlinx.serialization.json.Json.encodeToString(sent.toMap()))
    }

    @Test
    fun `names stand in one line where only some rows have a dot`() {
        compose.setContent { PlaceScreen("/accounts", Shown(value = place("accounts_many")), {}, ways({ _, _ -> })) }
        fun left(name: String) = compose.onNodeWithText(name).getUnclippedBoundsInRoot().left
        assertEquals(left("person-077"), left("person-000"))
    }

    @Test
    fun `the opened site of the map says so and closes`() {
        val to = mutableListOf<String>()
        val map = io.github.derlocke_ng.kiwi.core.Pages.homeOf(javaClass.getResource("/pages/map_site.json")!!.readText()).map!!
        compose.setContent { MapView(map) { to += it } }
        compose.onNode(hasStateDescription("Opened in the map")).performClick()
        assertEquals(listOf<String?>(""), to.map { io.github.derlocke_ng.kiwi.core.Pages.siteIn(it) })
    }

    @Test
    @Config(qualifiers = "w411dp-h600dp-420dpi")
    fun `a site opened from the foot of the map is brought into sight`() {
        fun map(name: String) = io.github.derlocke_ng.kiwi.core.Pages.homeOf(javaClass.getResource("/pages/$name.json")!!.readText()).map!!
        var shown by mutableStateOf(map("map_sites"))
        compose.setContent {
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.verticalScroll(rememberScrollState())) {
                Spacer(androidx.compose.ui.Modifier.height(900.dp))
                MapView(shown) {}
                Spacer(androidx.compose.ui.Modifier.height(900.dp))
            }
        }
        compose.onNodeWithText("Site7").performScrollTo()
        compose.onNodeWithText("Site7").assertIsDisplayed()
        shown = map("map_site")
        compose.waitForIdle()
        compose.onNodeWithText("Site1 · over the Internet").assertIsDisplayed()
        shown = map("map_sites")
        compose.waitForIdle()
        compose.onNodeWithText("Site1").assertIsDisplayed()
    }

    @Test
    fun `an answer that comes once the person went on leads them nowhere`() {
        val led = mutableListOf<String>()
        var answer: ((io.github.derlocke_ng.kiwi.core.Sent) -> Unit)? = null
        var there by mutableStateOf(true)
        val ways = PlaceWays(
            { _, _, then -> then(io.github.derlocke_ng.kiwi.core.Act.Send("/access", emptyList())) }, { _, _, _, then -> answer = then },
            { led += it }, { led += it }, {}, { led += it }, late = { led += "said: $it" },
        )
        compose.setContent { if (there) PlaceScreen("/access", Shown(value = place("access_many")), {}, ways) }
        compose.onNodeWithText("Save").performScrollTo().performClick()
        // (still there: as ever)
        compose.runOnIdle { answer!!(io.github.derlocke_ng.kiwi.core.Sent.Place("/accounts")) }
        assertEquals(listOf("/accounts"), led)
        there = false
        compose.waitForIdle()
        compose.runOnIdle {
            answer!!(io.github.derlocke_ng.kiwi.core.Sent.Place("/accounts"))
            answer!!(io.github.derlocke_ng.kiwi.core.Sent.Job("7"))
            answer!!(io.github.derlocke_ng.kiwi.core.Sent.Said("m050 is no machine.", bad = true))
        }
        assertEquals(listOf("/accounts", "said: m050 is no machine."), led)
    }

    @Test
    @Config(qualifiers = "w411dp-h800dp-420dpi")
    fun `Save stands at the foot once something was changed, and goes as it is changed back`() {
        var sent = emptyList<Pair<String, String>>()
        compose.setContent { PlaceScreen("/access", Shown(value = place("access_many")), {}, ways({ _, _ -> }, { sent = it })) }
        // (under the whole list, far below the edge)
        compose.onNodeWithText("Save").assertIsNotDisplayed()
        val turn = { compose.onNodeWithText("Every app").performScrollTo().performClick(); compose.waitForIdle() }
        turn()
        compose.onNodeWithText("Save").assertIsDisplayed()
        turn()
        compose.onNodeWithText("Save").assertIsNotDisplayed()
        turn()
        compose.onNodeWithText("Save").performClick()
        compose.waitForIdle()
        assertTrue(sent.isNotEmpty())
    }

    @Test
    @Config(qualifiers = "w411dp-h800dp-420dpi")
    fun `the bar at the foot covers no row, and a refusal is brought into sight each time`() {
        val no = io.github.derlocke_ng.kiwi.core.Sent.Said("m050 is no machine.", bad = true)
        val ways = PlaceWays({ _, _, then -> then(io.github.derlocke_ng.kiwi.core.Act.Send("/access", emptyList())) }, { _, _, _, done -> done(no) }, {}, {}, {}, {})
        compose.setContent { PlaceScreen("/access", Shown(value = place("access_many")), {}, ways) }
        compose.onNodeWithText("Every app").performScrollTo().performClick()
        repeat(2) {
            // the last rows of the form, and the bar under them
            compose.onNodeWithText("New group").performScrollTo()
            compose.waitForIdle()
            compose.onNodeWithText("New group").assertIsDisplayed()
            val row = compose.onNodeWithText("New group").getUnclippedBoundsInRoot()
            assertTrue(row.bottom <= compose.onNodeWithText("Save").getUnclippedBoundsInRoot().top)
            compose.onNodeWithText("Save").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("m050 is no machine.").assertIsDisplayed()
            compose.onNodeWithText("Save").assertIsDisplayed()
        }
    }
}
