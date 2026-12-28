package io.github.derlocke_ng.kiwi.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.derlocke_ng.kiwi.core.SetupCard
import io.github.derlocke_ng.kiwi.core.StepAction
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Installing a server erases it: the question that was read is the one that is answered. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SetupQuestionTest {
    @get:Rule
    val compose = createComposeRule()

    private fun steps(disk: String, mark: String) = listOf(
        SetupCard(
            "crumble", "master", "build", "", emptyList(), false,
            listOf(StepAction("Install at netcup", "setup", listOf("crumble"), false, "Install crumble? ERASES $disk.", null, "", "", again = true, confirmed = mark)), null, false,
        ),
    )

    @Test
    fun `new steps never change a question under the finger`() {
        var shown by mutableStateOf(steps("vda", "old"))
        val sent = mutableListOf<String>()
        compose.setContent { SetupSteps(shown, { a, _ -> sent += a.confirmed }, {}) }
        compose.onNodeWithText("Install at netcup").performClick()
        compose.onNodeWithText("Install crumble? ERASES vda.").assertExists()
        // the control node says another disk while the question is open
        shown = steps("vda, vdb", "new")
        compose.waitForIdle()
        compose.onNodeWithText("Install crumble? ERASES vda.").assertExists()
        compose.onAllNodesWithText("Install at netcup").onLast().performClick()
        // what was read goes out, and the control node refuses it as old
        assertEquals(listOf("old"), sent)
        // asked anew: the new question, with its own mark
        compose.onNodeWithText("Install at netcup").performClick()
        compose.onNodeWithText("Install crumble? ERASES vda, vdb.").assertExists()
        compose.onAllNodesWithText("Install at netcup").onLast().performClick()
        assertEquals(listOf("old", "new"), sent)
    }
}
