package io.github.derlocke_ng.kiwi.ui

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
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

    private val accounts = mutableListOf<Map<String, String>>()
    private val sent = mutableListOf<Triple<Boolean, String?, String>>()
    private val device = PersonField("Person", "Offboard… removes the device with this person.", false, "", listOf("" to "Nobody", "anna" to "anna (Anna Berg)", "bert" to "bert"))
    private val controller = PersonField("Person", "", true, "", listOf("" to "Choose…", "anna" to "anna", "*" to "Shared: whoever is logged in"))

    private fun show(device: PersonField?, controller: PersonField?, asController: Boolean = false, groups: List<AddGroup> = listOf(AddGroup("admins", "", true, false), AddGroup("family", "", false, true)), vpn: Boolean = true, kind: String = "phone") {
        val c = AddChoices(listOf(AddKind("phone", "Smartphone", "")), emptyList(), groups, if (vpn) "family" else "", vpn, device, controller)
        compose.setContent { AddScreen(Shown(value = c), null, false, null, asController, {}, { _, _, group, manage, _, person, account -> sent += Triple(manage, person, group); accounts += account }, {}, startKind = kind) }
        compose.onNode(hasText("Name", substring = true) and hasSetTextAction()).performTextInput("annas-phone")
    }

    private val add get() = compose.onAllNodesWithText("Add").onLast()

    @Test
    fun `a device may stay nobody's, a controller has to be somebody's`() {
        show(device, controller)
        add.performScrollTo().assertIsEnabled().performClick()
        assertEquals(Triple(false, "", "family"), sent.last())
        // made a controller from the start: its group follows, and the switch is never off because of the group
        // (by a tap on its words, as in the phone's own settings: only the switch itself took one until 31 Dec 2026)
        compose.onNode(isToggleable()).performScrollTo().performTouchInput { click(centerLeft + androidx.compose.ui.geometry.Offset(60f, 0f)) }
        compose.onAllNodesWithText("family").fetchSemanticsNodes().let { assertEquals(0, it.size) }
        add.performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Choose…").performScrollTo().performClick()
        compose.onAllNodesWithText("anna").onLast().performClick()
        add.performScrollTo().assertIsEnabled().performClick()
        assertEquals(Triple(true, "anna", "admins"), sent.last())
        compose.onNode(isToggleable()).performScrollTo().performClick()
        add.performScrollTo().performClick()
        assertEquals("back in the usual group", Triple(false, "anna", "family"), sent.last())
    }

    /** kiwi-server 2.454: an account made with the device, its role asked right under the switch, and only for a controller. */
    @Test
    fun `New account opens its fields, and a controller's asks the role`() {
        val name = io.github.derlocke_ng.kiwi.core.AccountField("new_account", "Account name", "", "carla", true, pattern = "[a-z][a-z0-9_-]{1,31}")
        val shown = io.github.derlocke_ng.kiwi.core.AccountField("display", "Display name", "Leave Display name empty to use the account name.", "Carla Berg", false)
        val role = io.github.derlocke_ng.kiwi.core.AccountField("role", "Role", "", "", true, listOf("" to "Pick one…", "viewer" to "Viewer", "admin" to "Admin"), ofController = true)
        val plus = "+" to "New account…"
        show(device.copy(choices = device.choices + plus, account = listOf(name, shown, role)), controller.copy(choices = controller.choices + plus, account = listOf(name, shown, role)))
        compose.onAllNodesWithText("Account name").fetchSemanticsNodes().let { assertEquals(0, it.size) }
        compose.onNodeWithText("Nobody").performScrollTo().performClick()
        compose.onAllNodesWithText("New account…").onLast().performClick()
        add.performScrollTo().assertIsNotEnabled()
        compose.onNode(hasText("Account name") and hasSetTextAction()).performScrollTo().performTextInput("carla")
        compose.onAllNodesWithText("Role").fetchSemanticsNodes().let { assertEquals(0, it.size) }
        add.performScrollTo().assertIsEnabled().performClick()
        assertEquals(Triple(false, "+", "family"), sent.last())
        assertEquals(mapOf("new_account" to "carla", "display" to ""), accounts.last())
        compose.onNode(isToggleable()).performScrollTo().performClick()
        add.performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Pick one…").performScrollTo().performClick()
        compose.onAllNodesWithText("Viewer").onLast().performClick()
        add.performScrollTo().assertIsEnabled().performClick()
        assertEquals(mapOf("new_account" to "carla", "display" to "", "role" to "viewer"), accounts.last())
    }

    @Test
    fun `Controller behind the plus has the switch on from the start`() {
        show(device, controller.copy(default = "anna"), asController = true)
        add.performScrollTo().assertIsEnabled().performClick()
        assertEquals(Triple(true, "anna", "admins"), sent.last())
    }

    @Test
    fun `without a VPN a phone is a controller, and no group is asked`() {
        show(null, null, groups = emptyList(), vpn = false)
        compose.onNodeWithText("No VPN yet: a phone joins on your Wi-Fi, as a controller.").assertExists()
        compose.onNode(isToggleable()).assertIsNotEnabled()
        compose.onAllNodesWithText("Group").fetchSemanticsNodes().let { assertEquals(0, it.size) }
        add.performScrollTo().assertIsEnabled().performClick()
        assertEquals(Triple(true, null, ""), sent.last())
    }

    @Test
    fun `where no group opens the admin pages it says so, and adds no plain device in a controller's place`() {
        show(null, null, asController = true, groups = listOf(AddGroup("family", "", false, true)))
        compose.onNodeWithText("No group opens the admin services.").assertExists()
        compose.onNode(isToggleable()).assertIsNotEnabled()
        add.performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun `a group the control node knows nothing of may be tried`() {
        show(null, null, asController = true, groups = listOf(AddGroup("family", "", false, true), AddGroup("office", "", false, false, unknown = true)))
        add.performScrollTo().assertIsEnabled().performClick()
        assertEquals(Triple(true, null, "office"), sent.last())
    }

    @Test
    fun `without accounts a name is typed, and one from before is a tap`() {
        show(PersonField("Person", "", false, "", emptyList(), listOf("carla"), "[a-z0-9][a-z0-9._-]{0,63}"), null)
        val field = compose.onNode(hasText("Person") and hasSetTextAction())
        field.performScrollTo().performTextInput("-eva")
        add.performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("carla").performScrollTo().performClick()
        add.performScrollTo().assertIsEnabled().performClick()
        assertEquals(Triple(false, "carla", "family"), sent.last())
    }

    @Test
    fun `an older control node asks nobody`() {
        show(null, null)
        compose.onAllNodesWithText("Person").fetchSemanticsNodes().let { assertEquals(0, it.size) }
        add.performScrollTo().performClick()
        assertEquals(Triple(false, null, "family"), sent.last())
    }
}
