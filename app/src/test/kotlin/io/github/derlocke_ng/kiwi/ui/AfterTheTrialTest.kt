package io.github.derlocke_ng.kiwi.ui

import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.Session
import io.github.derlocke_ng.kiwi.SessionViewModel.AwayMachine
import io.github.derlocke_ng.kiwi.unlock.Shows
import io.github.derlocke_ng.kiwi.core.AgeKey
import io.github.derlocke_ng.kiwi.core.Lock
import io.github.derlocke_ng.kiwi.core.Membership
import io.github.derlocke_ng.kiwi.core.Problem
import io.github.derlocke_ng.kiwi.core.Unlocked
import io.github.derlocke_ng.kiwi.vpn.VpnSeen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What annoyed the owner while a machine was unlocked from outside (19 Dec 2026). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h1800dp-420dpi")
class AfterTheTrialTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val secure get() = compose.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0

    /** The network password's dialog has a window of its own: in the first picture anyone takes of it, it is black too. */
    @Test
    fun aDialogWithASecretIsKeptOutOfScreenshotsItself() {
        var shown by mutableStateOf(true)
        compose.setContent { if (shown) androidx.compose.ui.window.Dialog(onDismissRequest = {}) { KeepOutOfScreenshots(); androidx.compose.material3.Text("secret") } }
        compose.waitForIdle()
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!
        assertTrue(dialog.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
        assertTrue(secure)
        shown = false
        compose.waitForIdle()
        assertFalse(secure)
    }

    @Test
    fun aLoginPageIsOne() {
        for (yes in listOf("https://control.papaya.home/login", "https://id.papaya.home/ui/login?next=/", "https://media.papaya.home/web/login/")) assertTrue(yes, asksForLogin(yes))
        for (no in listOf("https://control.papaya.home/hosts/login-server", "https://media.papaya.home/", "https://a.papaya.home/?go=/login", "not a page")) assertFalse(no, asksForLogin(no))
    }

    @Test
    fun theVpnIsSaidNotAsked() {
        var vpn: VpnSeen? by mutableStateOf(VpnSeen(has = true, on = true))
        compose.setContent { CompositionLocalProvider(LocalVpnSeen provides vpn) { Trouble(Problem.NoAnswer, "ConnectException: failed to connect") } }
        compose.onNodeWithText("The control node does not answer. The VPN is on.").assertExists()
        compose.onAllNodesWithText("failed to connect", substring = true).assertCountEquals(0)
        vpn = VpnSeen(has = true, on = false)
        compose.onNodeWithText("The control node does not answer. The VPN is off.").assertExists()
        // another app's VPN, or none: only then it is a question
        vpn = null
        compose.onNodeWithText("The control node does not answer. Is the VPN on?").assertExists()
    }

    @Test
    fun aWrongPasswordIsSaidWithoutTheCiphersWords() {
        compose.setContent { Trouble(Problem.WrongPassword, "AEADBadTagException: BAD_DECRYPT") }
        compose.onNodeWithText("That is not the password.").assertExists()
        compose.onAllNodesWithText("AEAD", substring = true).assertCountEquals(0)
    }

    @Test
    fun openedIsSaidOnce() {
        compose.setContent {
            AwayScreen(
                Session.Away(Membership("https://control.damson.home", "pixel", "", ""), setOf(Lock.Password), AgeKey.new()),
                listOf(AwayMachine("damson", Shows.Opened)), null, "damson" to Unlocked.Opened, {}, {},
            )
        }
        compose.onAllNodesWithText("Opened. It boots on.").assertCountEquals(1)
    }

    @Test
    fun aChoiceOpensUnderItsRow() {
        var chosen = "nextcloud"
        compose.setContent {
            Column {
                Spacer(Modifier.height(300.dp))
                ChoiceRow("App", "", listOf("nextcloud" to "Nextcloud", "jellyfin" to "Jellyfin"), "nextcloud") { chosen = it }
            }
        }
        compose.onNodeWithText("App").performClick()
        compose.waitForIdle()
        val row = compose.onNodeWithText("App", useUnmergedTree = true).fetchSemanticsNode().let { it.positionOnScreen.y + it.size.height }
        val first = compose.onNodeWithText("Jellyfin", useUnmergedTree = true).fetchSemanticsNode().positionOnScreen
        assertTrue("the menu is under its row: ${first.y} after $row", first.y > row)
        assertTrue("and at its start, not by the arrow: ${first.x}", first.x < compose.activity.window.decorView.width / 4)
        compose.onNodeWithText("Jellyfin").performClick()
        assertEquals("jellyfin", chosen)
    }

    @Test
    fun aSecretThatClosesLeavesTheSettingOn() {
        var secret by mutableStateOf(true)
        compose.setContent { if (secret) KeepOutOfScreenshots() }
        compose.waitForIdle()
        assertTrue(secure)
        compose.runOnUiThread { Screenshots.block(compose.activity.window, true) }
        secret = false
        compose.waitForIdle()
        assertTrue(secure)
        compose.runOnUiThread { Screenshots.block(compose.activity.window, false) }
        assertFalse(secure)
    }
}
