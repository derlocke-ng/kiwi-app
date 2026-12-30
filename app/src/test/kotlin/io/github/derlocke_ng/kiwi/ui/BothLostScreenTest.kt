package io.github.derlocke_ng.kiwi.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.derlocke_ng.kiwi.RekeyShown
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.AgeKey
import io.github.derlocke_ng.kiwi.core.ResetSeen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The network password and the recovery key both lost: what the screen offers to whom. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h1600dp-420dpi")
class BothLostScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val did = mutableListOf<String>()
    private val ways = BothLostWays({ did += "ask" }, { did += "confirm" }, { did += "stop" }, { did += "key" }, { _, _ -> did += "finish" }, { did += "done" })
    private var seen by mutableStateOf(ResetSeen("none", emptySet(), false, 24))
    private var made by mutableStateOf(RekeyShown())

    private fun show() = compose.setContent { BothLostScreen(Shown(value = seen), made, ways) }

    private fun none(text: String) = compose.onAllNodesWithText(text, substring = true).assertCountEquals(0)

    @Test
    fun `asking is asked once more, and only an admin's phone can`() {
        show()
        compose.onNodeWithText("Only an admin's", substring = true).assertExists()
        none("Ask for new ones")
        seen = seen.copy(why = "no-password")
        compose.onNodeWithText("This network has no password to reset.").assertExists()
        none("Only an admin's")
        seen = seen.copy(can = setOf("ask"), why = "")
        compose.onNodeWithText("Ask for new ones…").performClick()
        assertEquals(emptyList<String>(), did)
        compose.onNodeWithText("Yes").performClick()
        assertEquals(listOf("ask"), did)
        // nobody has a password to open a closed store with: asked all the same, and it says that this phone's key is sent
        none("sends its key")
        seen = seen.copy(closed = true)
        compose.onNodeWithText("This phone sends its key to open it", substring = true).assertExists()
        none("Open secret store")
        compose.onNodeWithText("Ask for new ones…").assertExists()
    }

    @Test
    fun `whoever did not ask stops it at one tap, and confirms it only when asked again`() {
        seen = ResetSeen("waiting", setOf("confirm", "stop"), false, 24, "laptop-2", "Jonas", 5, 7_300)
        show()
        compose.onNodeWithText("Jonas asked for", substring = true).assertExists()
        compose.onNodeWithText("Ready in 3 h.").assertExists()
        compose.onNodeWithText("Confirm…").performClick()
        assertEquals(emptyList<String>(), did)
        compose.onNodeWithText("Yes").performClick()
        compose.onNodeWithText("Stop").performClick()
        assertEquals(listOf("confirm", "stop"), did)
        none("Show the new recovery key")
    }

    @Test
    fun `the phone that asked shows the key first, and sets nothing before it is typed back`() {
        seen = ResetSeen("ready", setOf("finish", "stop"), false, 24, "pixel", "Mira", 5, 0, mine = true)
        show()
        compose.onNodeWithText("Show the new recovery key").performClick()
        assertEquals(listOf("key"), did)
        made = RekeyShown(step = "key", recovery = AgeKey.new().secret)
        compose.onNodeWithText("Set both").performScrollTo().assertIsNotEnabled()
        none("Stop")
        made = RekeyShown(step = "both", said = "the disk failed")
        compose.onNodeWithText("Keep the new recovery key and password", substring = true).assertExists()
        compose.onNodeWithText("the disk failed").assertExists()
    }
}
