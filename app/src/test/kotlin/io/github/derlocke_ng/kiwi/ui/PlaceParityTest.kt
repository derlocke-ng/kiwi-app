package io.github.derlocke_ng.kiwi.ui

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.assertCountEquals
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.Places
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What the control page does with a place that Kiwi does the same with (kiwi-server 2.437's ui.py). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlaceParityTest {
    @get:Rule
    val compose = createComposeRule()

    private fun place(json: String) = Places.of(Json.parseToJsonElement(json) as JsonObject)

    private val none = PlaceWays({ _, _, _ -> }, { _, _, _, _ -> }, {}, {}, {}, {})

    /** Add source: its address must be one, as the page's form asks. */
    @Test
    fun aFormSendsOnlyWhatThePageWouldTake() {
        val p = place(
            """{"place": {"key": "modules", "title": "Module sources", "sub": "", "parts": [{"kind": "form", "title": "Add source", "do": "source-add",
               "fields": [{"name": "url", "label": "Address", "required": true, "pattern": "https://[A-Za-z0-9.:-]+/[A-Za-z0-9._~/-]+"}],
               "submit": {"label": "Add", "style": "suggested"}}]}}""",
        )
        compose.setContent { PlaceScreen("/modules", Shown(value = p), {}, none) }
        compose.onNodeWithText("Add").assertIsNotEnabled()
        compose.onNodeWithText("Address").performTextInput("not an address")
        compose.onNodeWithText("Add").assertIsNotEnabled()
        compose.onNodeWithText("Address").performTextClearance()
        compose.onNodeWithText("Address").performTextInput("https://example.org/kiwi/modules")
        compose.onNodeWithText("Add").assertIsEnabled()
    }

    @Test
    fun aFieldFitsAsTheBrowserWouldSay() {
        val f = Json.parseToJsonElement("""{"name": "new", "kind": "password", "required": true, "minlength": 12}""") as JsonObject
        assertFalse(fieldFits(f, ""))
        assertFalse(fieldFits(f, "short"))
        assertTrue(fieldFits(f, "long enough, really"))
        val url = Json.parseToJsonElement("""{"name": "url", "pattern": "https://[A-Za-z0-9.:-]+/[A-Za-z0-9._~/-]+"}""") as JsonObject
        assertTrue(fieldFits(url, ""))
        assertFalse(fieldFits(url, "http://example.org/x"))
        assertTrue(fieldFits(url, "https://example.org/kiwi/modules"))
    }

    /** A switch that starts on goes as 1, as one turned on by hand: sent as `true` it was read as off (Tell the person, kiwi-server's 834). */
    @Test
    fun aSwitchThatStartsOnIsSentAsOn() {
        val p = Places.of(Json.parseToJsonElement(javaClass.getResource("/places/account_link.json")!!.readText()) as JsonObject)
        val sent = mutableListOf<List<Pair<String, String>>>()
        compose.setContent { PlaceScreen("/accounts/link/amara", Shown(value = p), {}, PlaceWays({ _, doing, then -> then(p?.acts?.get(doing)) }, { _, _, typed, _ -> sent += typed }, {}, {}, {}, {})) }
        compose.onNodeWithText("Make link").performClick()
        compose.waitForIdle()
        org.junit.Assert.assertEquals(listOf(listOf("tell" to "1")), sent.toList())
    }

    /** Turned off it is not sent, which the form's `choice` tells from a page that has no such switch. */
    @Test
    fun aSwitchTurnedOffIsLeftOut() {
        val p = Places.of(Json.parseToJsonElement(javaClass.getResource("/places/account_link.json")!!.readText()) as JsonObject)
        val sent = mutableListOf<List<Pair<String, String>>>()
        compose.setContent { PlaceScreen("/accounts/link/amara", Shown(value = p), {}, PlaceWays({ _, doing, then -> then(p?.acts?.get(doing)) }, { _, _, typed, _ -> sent += typed }, {}, {}, {}, {})) }
        compose.onNodeWithText("Tell the person").performClick()
        compose.onNodeWithText("Make link").performClick()
        compose.waitForIdle()
        org.junit.Assert.assertEquals(listOf(emptyList<Pair<String, String>>()), sent.toList())
    }

    /** A form that takes a file has its button to open one. */
    @Test
    fun aFieldThatTakesAFileHasItsButton() {
        val p = place(
            """{"place": {"key": "federation", "title": "Linked networks", "sub": "", "parts": [{"kind": "form", "title": "", "do": "link-take",
               "fields": [{"name": "card", "label": "Link file", "kind": "text", "required": true, "file": true}]}]}}""",
        )
        compose.setContent { PlaceScreen("/federation", Shown(value = p), {}, none) }
        compose.onNodeWithText("Open a file").assertIsEnabled()
    }

    /** A row about the computer Kiwi Server runs on is not this phone's. */
    @Test
    fun aRowForKiwiServerAloneIsLeftOut() {
        val p = place(
            """{"place": {"key": "x", "title": "X", "sub": "", "parts": [{"kind": "group", "title": "", "rows": [
               {"title": "This computer's VPN", "where": "app"}, {"title": "The control node's", "where": "page"}]}]}}""",
        )
        compose.setContent { PlaceScreen("/x", Shown(value = p), {}, none) }
        compose.onAllNodesWithText("This computer's VPN").assertCountEquals(0)
        compose.onNodeWithText("The control node's").assertExists()
    }

    /** Remove… stands last in the ⋮, apart, wherever the page listed it. */
    @Test
    fun whatStandsApartComesLast() {
        val p = place(
            """{"place": {"key": "x", "title": "X", "sub": "", "parts": [{"kind": "group", "title": "", "rows": [{"title": "desk",
               "menu": [{"label": "Remove…", "do": "remove", "apart": true}, {"label": "Update", "do": "update"}]}]}]}}""",
        )
        compose.setContent { PlaceScreen("/x", Shown(value = p), {}, none) }
        compose.onNodeWithContentDescription("desk").performClick()
        val shown = compose.onAllNodesWithText("Update", substring = false).fetchSemanticsNodes() + compose.onAllNodesWithText("Remove…").fetchSemanticsNodes()
        assertTrue(shown[0].boundsInRoot.top < shown[1].boundsInRoot.top)
    }
}
