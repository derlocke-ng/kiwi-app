package io.github.derlocke_ng.kiwi.ui

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.AddChoices
import io.github.derlocke_ng.kiwi.core.AddGroup
import io.github.derlocke_ng.kiwi.core.AddKind
import io.github.derlocke_ng.kiwi.core.PersonField
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Whose a new device is (kiwi-server 2.453): asked as the page's form asks it, and sent as chosen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h2000dp-420dpi")
class AddPersonTest {
    @get:Rule
    val compose = createComposeRule()

    private val sent = mutableListOf<Pair<Boolean, String?>>()
    private val device = PersonField("Person", "Offboard… removes the device with this person.", false, "", listOf("" to "Nobody", "anna" to "anna (Anna Berg)", "bert" to "bert"))
    private val controller = PersonField("Person", "", true, "", listOf("" to "Choose…", "anna" to "anna", "*" to "Shared: whoever is logged in"))

    private fun show(device: PersonField?, controller: PersonField?, asController: Boolean = false) {
        val c = AddChoices(listOf(AddKind("phone", "Smartphone", "")), emptyList(), listOf(AddGroup("admins", "", true, true)), "admins", true, device, controller)
        compose.setContent { AddScreen(Shown(value = c), null, false, null, asController, {}, { _, _, _, manage, _, person -> sent += manage to person }, {}, startKind = "phone") }
        compose.onNode(hasText("Name", substring = true) and hasSetTextAction()).performTextInput("annas-phone")
    }

    private val add get() = compose.onAllNodesWithText("Add").onLast()

    @Test
    fun `a device may stay nobody's, and is no controller`() {
        show(device, controller)
        compose.onAllNodesWithText("Controller").fetchSemanticsNodes().let { assertEquals(0, it.size) }
        add.performScrollTo().assertIsEnabled().performClick()
        assertEquals(false to "", sent.last())
    }

    @Test
    fun `a controller has to be somebody's`() {
        show(device, controller, asController = true)
        add.performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Choose…").performScrollTo().performClick()
        compose.onAllNodesWithText("anna").onLast().performClick()
        add.performScrollTo().assertIsEnabled().performClick()
        assertEquals(true to "anna", sent.last())
    }

    @Test
    fun `without accounts a name is typed, and one from before is a tap`() {
        show(PersonField("Person", "", false, "", emptyList(), listOf("carla"), "[a-z0-9][a-z0-9._-]{0,63}"), null)
        val field = compose.onNode(hasText("Person") and hasSetTextAction())
        field.performScrollTo().performTextInput("-eva")
        add.performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("carla").performScrollTo().performClick()
        add.performScrollTo().assertIsEnabled().performClick()
        assertEquals(false to "carla", sent.last())
    }

    @Test
    fun `an older control node asks nobody`() {
        show(null, null)
        compose.onAllNodesWithText("Person").fetchSemanticsNodes().let { assertEquals(0, it.size) }
        add.performScrollTo().performClick()
        assertEquals(false to null, sent.last())
    }
}
