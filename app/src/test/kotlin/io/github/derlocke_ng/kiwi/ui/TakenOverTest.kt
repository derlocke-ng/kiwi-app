package io.github.derlocke_ng.kiwi.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.AddMachineForm
import io.github.derlocke_ng.kiwi.core.AddMachineKind
import io.github.derlocke_ng.kiwi.core.AddWay
import io.github.derlocke_ng.kiwi.core.AddedMachine
import io.github.derlocke_ng.kiwi.core.AdoptKey
import io.github.derlocke_ng.kiwi.core.FormField
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A running machine taken over with its password: what it gave, and the question for its SSH host key. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h640dp")
class TakenOverTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `what was added is at the top of the screen, however far down the form was`() {
        val fields = (1..14).map { FormField("f$it", "Field $it", "text", "", false, "", emptyList(), "", emptyList(), false) }
        val form = AddMachineForm(listOf(AddMachineKind("home", "At home", "", listOf(AddWay("debian", "Debian", "", fields, "debian")))), emptyList())
        var added by mutableStateOf<AddedMachine?>(null)
        var failed by mutableStateOf<Pair<String, String>?>(null)
        compose.setContent {
            AddMachineScreen(Shown(value = form), added, false, emptyMap(), null, null, {}, { _, _, _, _, _ -> }, { _, _ -> }, { _, _ -> }, {}, {}, startKind = "home", failed = failed)
        }
        compose.onNodeWithText("Add").performScrollTo().assertIsDisplayed()
        added = AddedMachine("machine", "lime", "20270101-180000-ab12", null, "")
        failed = "lime: " + "its disk is not encrypted. ".repeat(60) to "20270101-180000-ab12"
        compose.waitForIdle()
        compose.onNodeWithText("lime is added.").assertIsDisplayed()
        compose.onNodeWithText("It was not taken over.").assertIsDisplayed()
    }

    @Test
    fun `the key that was looked at goes back, without its kind`() {
        val (ed, rsa) = "SHA256:" + "A".repeat(43) to "SHA256:" + "B".repeat(43)
        val said = mutableListOf<String>()
        compose.setContent { AdoptKeyDialog(AdoptKey("", listOf("$ed (ED25519)", "$rsa (RSA)")), onNo = {}, onYes = { said += it }) }
        compose.onNodeWithText("Continue").performClick()
        compose.onNodeWithText("Other key types").performClick()
        compose.onNodeWithText("RSA").performScrollTo().performClick()
        compose.onNodeWithText(rsa).assertExists()
        compose.onNodeWithText("Continue").performClick()
        assertEquals(listOf(ed, rsa), said)
    }
}
