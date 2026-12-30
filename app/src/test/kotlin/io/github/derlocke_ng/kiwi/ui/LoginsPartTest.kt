package io.github.derlocke_ng.kiwi.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.Act
import io.github.derlocke_ng.kiwi.core.Login
import io.github.derlocke_ng.kiwi.core.Places
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A machine's Logins… leads to a spot on its own Services page: until 30 Dec 2026 nothing was drawn there, and the button did nothing. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LoginsPartTest {
    @get:Rule
    val compose = createComposeRule()

    private var logins by mutableStateOf<Shown<List<Login>>?>(null)
    private val asked = mutableListOf<Boolean>()
    private val opened = mutableListOf<String>()

    private val ways = PlaceWays(
        { _, doing, then -> then(if (doing == "logins:kumquat") Act.Open("/hosts/kumquat?tab=services#logins") else null) },
        { _, _, _, _ -> }, { opened += it }, { opened += it }, {}, {},
    )

    private fun services() = Places.of(
        Json.parseToJsonElement(
            """{"acts": {"logins:kumquat": {"href": "/hosts/kumquat?tab=services#logins"}}, "place": {"key": "machine", "title": "kumquat", "sub": "", "parts": [
            {"kind": "group", "title": "Open a service", "rows": [{"title": "Cloud"}, {"title": "What to type", "go": "logins:kumquat", "buttons": [{"label": "Logins…", "do": "logins:kumquat"}]}]},
            {"kind": "group", "title": "More of it", "rows": [${(1..30).joinToString(",") { """{"title": "row $it"}""" }}]},
            {"kind": "slot", "name": "logins", "where": "page", "data": ["/api/hosts/kumquat/logins"]},
            {"kind": "group", "title": "Containers", "rows": [${(31..60).joinToString(",") { """{"title": "row $it"}""" }}]}]}}""",
        ) as JsonObject,
    )!!

    private fun show(path: String) {
        val place = services()
        compose.setContent {
            PlaceScreen(path, Shown(value = place), {}, ways, onTab = { opened += it }, slot = { name, _ ->
                if (name == "logins") LoginsPart("kumquat", logins) { on ->
                    asked += on
                    logins = if (on) Shown(value = listOf(Login("Files (Nextcloud)", "https://cloud.papaya.home", "admin", "made-up-secret", ""))) else null
                }
            })
        }
        compose.waitForIdle()
    }

    @Test
    fun `Logins on the machine's page shows them there, each time it is tapped`() {
        show("/hosts/kumquat?tab=services")
        assertEquals("not before somebody asks", emptyList<Boolean>(), asked)
        repeat(2) {
            compose.onNodeWithText("Logins…").performScrollTo().performClick()
            compose.waitForIdle()
            compose.onNodeWithText("Files (Nextcloud)").assertIsDisplayed()
        }
        assertEquals("the page itself has them: nothing else is opened", emptyList<String>(), opened)
        // the password only after its own Show
        compose.onAllNodesWithText("made-up-secret").assertCountEquals(0)
        compose.onNodeWithText("Show").performClick()
        compose.onNodeWithText("made-up-secret").assertExists()
        compose.onAllNodesWithText("Hide")[0].performScrollTo().performClick()
        compose.onAllNodesWithText("Files (Nextcloud)").assertCountEquals(0)
    }

    @Test
    fun `Logins from another page opens at them`() {
        show("/hosts/kumquat?tab=services#logins")
        assertEquals(listOf(true), asked)
        compose.onNodeWithText("Files (Nextcloud)").assertIsDisplayed()
    }

    @Test
    fun `a part of a newer page that Kiwi does not know is a row to the page itself, and the known ones are not`() {
        val page = mutableListOf<String>()
        val drawn = mutableListOf<String>()
        val place = Places.of(
            Json.parseToJsonElement(
                """{"acts": {}, "place": {"key": "x", "title": "X", "sub": "", "parts": [{"kind": "slot", "name": "tides", "title": "Tides", "data": []},
                {"kind": "slot", "name": "extras", "data": []}, {"kind": "slot", "name": "details", "data": []}]}}""",
            ) as JsonObject,
        )
        val ways = PlaceWays({ _, _, _ -> }, { _, _, _, _ -> }, {}, {}, {}, {}, page = { page += it })
        compose.setContent { PlaceScreen("/x", Shown(value = place), {}, ways, slot = { name, _ -> if (name !in drawn) drawn += name }) }
        compose.onNodeWithText("Tides").performClick()
        assertEquals(listOf("/x"), page)
        assertEquals(listOf("extras", "details"), drawn)
        compose.onAllNodesWithText("Kiwi does not show this part", substring = true).assertCountEquals(1)
    }
}
