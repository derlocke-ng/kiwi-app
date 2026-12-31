package io.github.derlocke_ng.kiwi.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.PlaceAnswer
import io.github.derlocke_ng.kiwi.core.Places
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A machine's logins as a page of their own (kiwi-server 2.452): a password is asked for by its button, one at a time. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h2000dp-420dpi")
class LoginsPageTest {
    @get:Rule
    val compose = createComposeRule()

    private val opened = mutableListOf<String>()
    private val page = Json.parseToJsonElement(javaClass.getResource("/places/hosts_papaya_logins.json")!!.readText()) as JsonObject

    private fun show(answer: PlaceAnswer) {
        val ways = PlaceWays({ _, doing, then -> then(answer.acts?.get(doing)) }, { _, _, _, _ -> }, { opened += it }, { opened += it }, { opened += it }, {})
        compose.setContent { PlaceScreen("/hosts/papaya/logins", Shown(value = answer), {}, ways) }
        compose.waitForIdle()
    }

    @Test
    fun `a password is asked for by its own button, and none ahead`() {
        show(Places.of(page)!!)
        assertEquals(emptyList<String>(), opened)
        // whose each is, in the page's words
        compose.onNodeWithText("scanner in the hall", substring = true).assertExists()
        // one that stands behind the single sign-on, for when the account fails
        val before = compose.onAllNodesWithText("Show password").fetchSemanticsNodes().size
        compose.onNodeWithText("Files (Nextcloud)").performScrollTo().performClick()
        compose.onAllNodesWithText("Show password").assertCountEquals(before + 1)
        assertEquals("a row that opens asks nothing", emptyList<String>(), opened)
        compose.onAllNodesWithText("Show password")[0].performScrollTo().performClick()
        assertEquals(listOf("/api/machines/papaya/logins/files-nextcloud.cloud"), opened)
    }

    @Test
    fun `whoever may not see a password has no button for it`() {
        val none = JsonObject(page + ("acts" to JsonObject((page["acts"] as JsonObject).mapValues { (k, v) -> if (k.startsWith("/api/")) JsonNull else v })))
        show(Places.of(none)!!)
        compose.onAllNodesWithText("Show password").assertCountEquals(0)
        compose.onNodeWithText("Console password").assertExists()
    }
}
