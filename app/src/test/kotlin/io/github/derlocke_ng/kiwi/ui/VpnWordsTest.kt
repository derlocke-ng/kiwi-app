package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import io.github.derlocke_ng.kiwi.vpn.VpnSeen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What Kiwi says of the phone's VPN while it is locked. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h2400dp-420dpi")
class VpnWordsTest {
    @get:Rule
    val compose = createComposeRule()

    private fun screen(name: String, locked: Boolean) = compose.setContent {
        VpnScreen(VpnSeen(has = true, name = name, on = true), null, {}, {}, { _, _, _ -> }, {}, {}, locked = locked)
    }

    /** Its key is on this phone alone: there is no code to scan for it. */
    @Test
    fun aPlaceKiwiMadeItselfAsksForUnlockingNotForACode() {
        screen("pixel", locked = true)
        compose.onNodeWithText("Unlock Kiwi to change this.").assertExists()
        compose.onAllNodesWithText("QR code after a change", substring = true).assertCountEquals(0)
    }

    @Test
    fun aScannedPlaceHasItsCode() {
        screen("", locked = true)
        compose.onNodeWithText("QR code after a change", substring = true).assertExists()
    }

    @Test
    fun aVpnNoMasterAnswersThroughIsNotSaidToBeOn() {
        compose.setContent { Column { VpnCard({}, vpnOn = true, silent = true) } }
        compose.onNodeWithText("No master answers").assertExists()
        compose.onAllNodesWithText("On").assertCountEquals(0)
    }
}
