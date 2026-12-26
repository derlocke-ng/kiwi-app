package io.github.derlocke_ng.kiwi.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The + is the control page's: areas.py's ten entries with their lines, each to its kind. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AddMenuTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun theTenEntriesOfThePage() {
        var tapped = ""
        compose.setContent { AddMenu { tapped = it } }
        compose.onNodeWithContentDescription("Add").performClick()
        listOf("Smartphone", "PC or laptop", "Node", "Board", "Master", "Router", "App", "Account", "Linked network", "Controller",
            "VPN, or a controller", "Rented server", "OpenWrt", "Manages this network").forEach { compose.onNodeWithText(it).assertExists() }
        compose.onNodeWithText("Master").performClick()
        assertEquals("master", tapped)
    }

    @Test
    fun aMachineEntryIsTheFormsKind() {
        assertEquals("home", machineKind("node"))
        assertEquals("rented", machineKind("master"))
        assertEquals("board", machineKind("board"))
        assertEquals("router", machineKind("router"))
    }
}
