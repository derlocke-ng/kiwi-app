package io.github.derlocke_ng.kiwi.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.derlocke_ng.kiwi.Session
import io.github.derlocke_ng.kiwi.core.Visit
import io.github.derlocke_ng.kiwi.ui.people.FindScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A network found by its name: its code is compared before it is used. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h900dp-420dpi")
class CompareNetworkTest {
    @get:Rule
    val compose = createComposeRule()

    private val visit = Visit("https://status.damson.home", "-----BEGIN CERTIFICATE-----x")
    private val said = mutableListOf<Boolean>()

    @Test
    fun theWholeCodeIsShownInGroupsAndBothAnswersAreThere() {
        compose.setContent { FindScreen(Session.Out(), {}, found = visit, onSame = { said += it }) }
        compose.onNodeWithText("Is it this network?").assertExists()
        compose.onNodeWithText("status.damson.home").assertExists()
        visit.caMark.uppercase().chunked(4).chunked(2).forEach { compose.onNodeWithText(it.joinToString("  ")).assertExists() }
        compose.onAllNodesWithText("Find").assertCountEquals(0)
        compose.onNodeWithText("Not the same").performClick()
        compose.onNodeWithText("Same").performClick()
        assertEquals(listOf(false, true), said)
    }

    @Test
    fun theQrCodeComesFirst() {
        compose.setContent { FindScreen(Session.Out(), {}) }
        compose.onNodeWithText("Scan its QR code").assertExists()
        compose.onAllNodesWithText("Is it this network?").assertCountEquals(0)
    }
}
