package io.github.derlocke_ng.kiwi.ui

import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.Act
import io.github.derlocke_ng.kiwi.core.Places
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Compliance's tiles: a law's number shows its measures alone, in the same screen; once more shows all. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlaceTilesTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun aTileFiltersInPlace() {
        val json = Json.parseToJsonElement(javaClass.getResource("/places/compliance.json")!!.readText()) as JsonObject
        val here = mutableListOf<String>()
        val elsewhere = mutableListOf<String>()
        // a path of the page is opened, as SessionViewModel.placeAct says it
        val ways = PlaceWays({ _, doing, then -> then(Act.Open(doing)) }, { _, _, _, _ -> }, { elsewhere += it }, { elsewhere += it }, {}, {})
        compose.setContent { PlaceScreen("/compliance?rule=NIS2", Shown(value = Places.of(json)), {}, ways, onTab = { here += it }) }
        compose.onNodeWithText("NIS2").assertIsSelected().performClick()
        compose.onNodeWithText("DSGVO").assertIsNotSelected().performClick()
        assertEquals(listOf("/compliance", "/compliance?rule=DSGVO"), here)
        assertEquals(emptyList<String>(), elsewhere)
    }
}
