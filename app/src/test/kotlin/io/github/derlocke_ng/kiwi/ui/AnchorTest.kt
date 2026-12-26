package io.github.derlocke_ng.kiwi.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.Places
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** An address with `#…` opens its place there, as the page's browser does (Services' "Onion services" → /access#tor). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AnchorTest {
    @get:Rule
    val compose = createComposeRule()

    private val none = PlaceWays({ _, _, _ -> }, { _, _, _, _ -> }, {}, {}, {}, {})

    private fun access(): io.github.derlocke_ng.kiwi.core.PlaceAnswer {
        val groups = (1..8).joinToString(",") { n -> """{"kind": "group", "key": "who:g$n", "title": "Group $n", "rows": [${(1..4).joinToString(",") { """{"title": "row $n.$it"}""" }}]}""" }
        return Places.of(Json.parseToJsonElement("""{"place": {"key": "access", "title": "Access rules", "sub": "", "parts": [$groups,
            {"kind": "group", "key": "tor", "title": "Onion services", "rows": [{"title": "Nextcloud's onion"}]}]}}""") as JsonObject)!!
    }

    @Test
    fun theSpotNamedIsBroughtIntoSight() {
        compose.setContent { PlaceScreen("/access#tor", Shown(value = access()), {}, none) }
        compose.waitForIdle()
        compose.onNodeWithText("Onion services").assertIsDisplayed()
        compose.onNodeWithText("row 1.1").assertIsNotDisplayed()
    }

    @Test
    fun withoutOneThePlaceOpensAtItsStart() {
        compose.setContent { PlaceScreen("/access", Shown(value = access()), {}, none) }
        compose.waitForIdle()
        compose.onNodeWithText("row 1.1").assertIsDisplayed()
        compose.onNodeWithText("Onion services").assertIsNotDisplayed()
    }
}
