package io.github.derlocke_ng.kiwi.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.Act
import io.github.derlocke_ng.kiwi.core.Places
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Somebody leaves the network, and who takes over what is theirs (kiwi-server 2.452, backlog 742): the control page's own places, and what Kiwi sends of them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h2400dp-420dpi")
class OffboardPageTest {
    @get:Rule
    val compose = createComposeRule()

    private val sent = mutableListOf<Pair<Act?, Map<String, String>>>()

    private fun show(name: String, change: (String) -> String = { it }) {
        val page = Json.parseToJsonElement(change(javaClass.getResource("/places/$name.json")!!.readText())) as JsonObject
        val answer = Places.of(page)!!
        val ways = PlaceWays({ _, doing, then -> then(answer.acts?.get(doing)) }, { act, typed, _, _ -> sent += act to typed.toMap() }, {}, {}, {}, {})
        compose.setContent { PlaceScreen("/accounts/offboard/carla", Shown(value = answer), {}, ways) }
        compose.waitForIdle()
    }

    private fun choose(row: String, option: String) {
        compose.onNodeWithText(row).performScrollTo().performClick()
        compose.onAllNodesWithText(option).onLast().performClick()
        compose.waitForIdle()
    }

    @Test
    fun `nobody takes over unless it is chosen, and a rotation turned off is not sent`() {
        show("offboard")
        choose("Files (Nextcloud)", "anna")
        compose.onNodeWithText("Service secrets").performScrollTo().performClick()
        compose.onAllNodesWithText("Offboard carla").onLast().performScrollTo().performClick()
        assertTrue("asked first", sent.isEmpty())
        compose.onNodeWithText("Their access ends now, in the apps too.", substring = true).assertExists()
        compose.onNodeWithText("Offboard").performClick()
        val (act, typed) = sent.single()
        assertEquals("/accounts/offboard/carla", (act as Act.Post).path)
        assertEquals("anna", typed["take:cloud@papaya"])
        assertEquals("-", typed["take:git@medlar"])
        assertEquals("yes", typed["rotate:ssh"])
        assertTrue("rotate:seed" !in typed)
    }

    @Test
    fun `without accounts a user may be somebody else's, which is no Nobody`() {
        show("offboard_alone")
        choose("Git (Forgejo)", "Not theirs")
        compose.onAllNodesWithText("Offboard carla").onLast().performScrollTo().performClick()
        compose.onNodeWithText("Offboard").performClick()
        val typed = sent.single().second
        assertEquals("", typed["take:git@medlar"])
        assertEquals("-", typed["take:cloud@papaya"])
    }

    @Test
    fun `an app that answers now is handed over by its own choice, under its own key`() {
        show("offboard_going")
        compose.onNodeWithText("not handed over yet").assertExists()
        compose.onNodeWithText("To anna: 212 files, 1 calendar").assertExists()
        compose.onAllNodesWithText("Git (Forgejo)").onLast().performScrollTo().performClick()
        compose.onAllNodesWithText("bert").onLast().performClick()
        compose.onNodeWithText("Hand over").performScrollTo().performClick()
        val (act, typed) = sent.single()
        assertEquals("/accounts/offboard/carla/give", (act as Act.Post).path)
        assertEquals("over:git@medlar", act.fields["key"])
        assertEquals("bert", typed["to"])
    }

    @Test
    fun `whose the users of an app are is sent as chosen`() {
        show("sign_on")
        choose("office", "carla")
        compose.onAllNodesWithText("Enable single sign-on").onLast().performScrollTo().performClick()
        val typed = sent.single().second
        assertEquals(listOf("anna", "bert", "carla"), listOf("join:anna", "join:bert", "join:office").map { typed[it] })
    }

    @Test
    fun `a rotation that goes with another stays on while that one is`() {
        // (as ui.tied marks them: the service secrets go with the SSH keys)
        show("offboard") { it.replace("\"name\":\"rotate:seed\"", "\"with\":\"rotate:ssh\",\"name\":\"rotate:seed\"").replace("\"name\":\"rotate:ssh\"", "\"ties\":\"rotate:seed\",\"name\":\"rotate:ssh\"") }
        val go = {
            sent.clear()
            compose.onAllNodesWithText("Offboard carla").onLast().performScrollTo().performClick()
            compose.onNodeWithText("Offboard").performClick()
            sent.single().second.keys.filter { it.startsWith("rotate:") }.toSet()
        }
        val tap = { what: String -> compose.onNodeWithText(what).performScrollTo().performClick(); compose.waitForIdle() }
        tap("Service secrets")
        assertEquals("it stays on", setOf("rotate:ssh", "rotate:seed"), go())
        tap("SSH keys"); tap("Service secrets")
        assertEquals(emptySet<String>(), go())
        tap("SSH keys")
        assertEquals("both come on", setOf("rotate:ssh", "rotate:seed"), go())
        compose.onAllNodesWithText("Service secrets").assertCountEquals(1)
        compose.onAllNodesWithText("Rotate").onFirst().assertExists()
    }
}
