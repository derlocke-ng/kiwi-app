package io.github.derlocke_ng.kiwi.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.derlocke_ng.kiwi.core.Through
import io.github.derlocke_ng.kiwi.vpn.VpnSeen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Split tunnel beside Android's "Block connections without VPN": no Internet, so it is asked first. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h1800dp-420dpi")
class VpnSplitTest {
    @get:Rule
    val compose = createComposeRule()

    private val chosen = mutableListOf<Through>()

    private fun show(blocks: Boolean) = compose.setContent {
        VpnScreen(VpnSeen(has = true, name = "pixel", on = true, through = Through.Everything, blocks = blocks), Adding("pixel"), {}, { chosen += it }, { _, _, _ -> }, {}, {})
    }

    @Test
    fun aPhoneThatBlocksIsAskedFirst() {
        show(blocks = true)
        compose.onAllNodesWithText("Traffic can get past the VPN").assertCountEquals(0)
        compose.onNodeWithText("Split tunnel").performClick()
        assertEquals(emptyList<Through>(), chosen)
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(emptyList<Through>(), chosen)
        compose.onNodeWithText("Split tunnel").performClick()
        compose.onNodeWithText("Yes").performClick()
        assertEquals(listOf(Through.Network), chosen)
    }

    @Test
    fun anyOtherPhoneIsNot() {
        show(blocks = false)
        compose.onNodeWithText("Traffic can get past the VPN").assertExists()
        compose.onNodeWithText("Split tunnel").performClick()
        assertEquals(listOf(Through.Network), chosen)
    }
}
