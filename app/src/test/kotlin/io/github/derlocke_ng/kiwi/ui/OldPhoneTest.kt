package io.github.derlocke_ng.kiwi.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import io.github.derlocke_ng.kiwi.core.HosterKey
import io.github.derlocke_ng.kiwi.core.LoginJoin
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/** What is asked once and must not happen by accident, and what is typed once and must not stay. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OldPhoneTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test
    fun `only Remove removes the old phone, Back and a tap beside it keep both`() {
        val answers = mutableListOf<Boolean>()
        var shown by mutableStateOf(true)
        compose.setContent { if (shown) OldPhoneDialog(LoginJoin.Yours("pixel-9", 1798540000)) { answers += it; shown = false } }
        fun again(what: () -> Unit) { shown = true; compose.waitForIdle(); compose.onNode(isDialog()).assertExists(); what(); compose.waitForIdle() }
        again { compose.runOnUiThread { @Suppress("DEPRECATION") ShadowDialog.getLatestDialog().onBackPressed() } }
        again { compose.runOnUiThread { ShadowDialog.getLatestDialog().cancel() } }
        again { compose.onNodeWithText("Keep both").performClick() }
        assertEquals(true, answers.isNotEmpty() && answers.none { it })
        again { compose.onNodeWithText("Remove").performClick() }
        assertEquals(true, answers.last())
    }

    @Test
    fun `a provider's secret goes with its screen, and is in no saved state`() {
        val keys = listOf(HosterKey("client_secret", "Client secret", true, ""))
        var shown by mutableStateOf(true)
        val tester = StateRestorationTester(compose)
        tester.setContent { if (shown) HosterAsk(keys, enabled = true) {} }
        fun type() = compose.onNode(hasText("Client secret", substring = true) and hasSetTextAction()).performTextInput("s3cret-s3cret")
        // (the field says its letters as dots, so its length is what is looked at)
        fun dots() = compose.onAllNodes(hasText("•".repeat(13), substring = true)).fetchSemanticsNodes().size
        type(); assertEquals(1, dots())
        tester.emulateSavedInstanceStateRestore()
        assertEquals("kept over Android's end of Kiwi", 0, dots())
        type(); assertEquals(1, dots())
        shown = false; compose.waitForIdle(); shown = true; compose.waitForIdle()
        assertEquals("kept when the screen is left", 0, dots())
    }
}
