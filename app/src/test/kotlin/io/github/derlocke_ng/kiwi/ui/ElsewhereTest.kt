package io.github.derlocke_ng.kiwi.ui

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A ⋮ entry this phone has no way for: greyed, with where it is done; without that word it is left out as before. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ElsewhereTest {
    @get:Rule
    val compose = createComposeRule()

    private val entries = listOf(
        """{"label": "Update network…", "line": "Every machine", "do": "update-all"}""",
        """{"label": "Render every machine", "line": "Their files, to look at", "do": "render-all"}""",
        """{"label": "Make all media…", "line": "Install media for every machine", "do": "build-all"}""",
    ).map { Json.parseToJsonElement(it) as JsonObject }

    @Test
    fun greyedWithWhereItIsDone() {
        val hands = PlaceHands(has = { it == "update-all" }, elsewhere = { if (it == "render-all") "On a computer, in Kiwi Server." else null })
        compose.setContent { AdwMenu(entries, hands, "More") }
        compose.onNodeWithContentDescription("More").performClick()
        compose.onNode(hasText("Update network…", substring = true) and hasClickAction(), useUnmergedTree = false).assertIsEnabled()
        compose.onNodeWithText("On a computer, in Kiwi Server.").assertExists()
        compose.onNode(hasText("Render every machine", substring = true) and hasClickAction()).assertIsNotEnabled()
        compose.onNodeWithText("Make all media…").assertDoesNotExist()
    }
}
