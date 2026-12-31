package io.github.derlocke_ng.kiwi.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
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
import io.github.derlocke_ng.kiwi.core.ControlApi
import io.github.derlocke_ng.kiwi.core.FakeControlNode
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
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
class OffboardPageTest {
    @get:Rule
    val compose = createComposeRule()

    /** What the control node answers to what is sent; null: nothing yet. */
    private var answers: io.github.derlocke_ng.kiwi.core.Sent? = null
    private val replaced = mutableListOf<String>()
    private val sent = mutableListOf<Pair<Act.Send, Map<String, String>>>()

    private var changes by androidx.compose.runtime.mutableIntStateOf(0)
    private val followed = mutableListOf<String>()

    private fun show(name: String, busy: Boolean = false, change: (String) -> String = { it }) {
        val page = Json.parseToJsonElement(change(javaClass.getResource("/places/$name.json")!!.readText())) as JsonObject
        val answer = Places.of(page)!!
        compose.setContent {
            val ways = PlaceWays({ _, doing, then -> then(answer.acts?.get(doing)) }, { _, act, typed, then -> sent += act to typed.toMap(); answers?.let(then) }, {}, { replaced += it }, {}, {}, busy = busy, changes = changes, follow = { followed += it })
            PlaceScreen("/accounts/offboard/carla", Shown(value = answer), {}, ways)
        }
        compose.waitForIdle()
    }

    private fun choose(row: String, option: String) {
        compose.onNodeWithText(row).performScrollTo().performClick()
        compose.onAllNodesWithText(option).onLast().performClick()
        compose.waitForIdle()
    }

    /** It said "waiting" long after the job was through (31 Dec 2026). */
    @Test
    fun `a page is read again when something changed, also one with a form nobody touched`() {
        show("offboard_going")
        assertEquals(emptyList<String>(), followed)
        changes++
        compose.waitForIdle()      // (the change is on the screen first, then the wait begins)
        compose.mainClock.advanceTimeBy(5_000)
        compose.waitForIdle()
        assertEquals(listOf("/accounts/offboard/carla"), followed)
    }

    @Test
    fun `a form stays as it is once something is chosen in it`() {
        show("offboard")
        choose("Files (Nextcloud)", "anna")
        changes++
        compose.waitForIdle()      // (the change is on the screen first, then the wait begins)
        compose.mainClock.advanceTimeBy(5_000)
        compose.waitForIdle()
        assertEquals(emptyList<String>(), followed)
    }

    /** Some of what is pressed asks an app first: twenty seconds with nothing but a grey button (31 Dec 2026). */
    @Test
    fun `what was pressed is on its way, and a line at the top says so`() {
        val line = androidx.compose.ui.test.hasProgressBarRangeInfo(androidx.compose.ui.semantics.ProgressBarRangeInfo.Indeterminate)
        compose.mainClock.autoAdvance = false
        show("offboard", busy = true)
        compose.onAllNodes(line).assertCountEquals(0)
        compose.mainClock.advanceTimeBy(700)
        compose.onAllNodes(line).assertCountEquals(1)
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
        assertEquals("/accounts/offboard/carla", act.path)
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
        assertEquals("/accounts/offboard/carla/give", act.path)
        assertEquals("over:git@medlar", act.fields.toMap()["key"])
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

    /** Kiwi stood on the form as if nothing had happened (31 Dec 2026, tried with real apps): the control node answers with Accounts itself, no redirect. */
    @Test
    fun `answered with the area above, Kiwi goes there`() {
        FakeControlNode().use { node ->
            node.answerAs["/accounts/sign-on/papaya/paperless"] = 200 to """{"place": {"key": "accounts", "title": "Accounts", "parts": []}, "said": "", "here": "/", "acts": {}}"""
            answers = Places.send(ControlApi(node.url, node.ca.pem), "/accounts/sign-on/papaya/paperless", emptyList())
        }
        show("sign_on")
        compose.onAllNodesWithText("Enable single sign-on").onLast().performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(listOf("/accounts"), replaced)
    }

    @Test
    fun `answered with its own page, Kiwi stays`() {
        FakeControlNode().use { node ->
            node.answerAs["/x"] = 200 to """{"place": {"key": "account-sign-on", "title": "Own users", "back": {"to": "/accounts", "label": "Accounts"}, "parts": []}, "said": "", "here": "/", "acts": {}}"""
            answers = Places.send(ControlApi(node.url, node.ca.pem), "/x", emptyList())
        }
        show("sign_on")
        compose.onAllNodesWithText("Enable single sign-on").onLast().performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(emptyList<String>(), replaced)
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

    /** Add controller, the page's own form (kiwi-server 2.454): a new account's fields only while one is chosen, and never sent empty. */
    @Test
    fun `the page's Add controller asks for a new account only when one is chosen`() {
        show("add_controller")
        compose.onAllNodesWithText("Account name").assertCountEquals(0)
        compose.onNodeWithText("Make invite").performScrollTo().performClick()
        assertEquals(mapOf("person" to "anna", "then" to ""), sent.last().second)
        choose("Person", "New account…")
        compose.onNodeWithText("Account name").assertExists()
        compose.onNodeWithText("Role").assertExists()
        compose.onNodeWithText("Make invite").performScrollTo().performClick()
        assertEquals("nothing goes without its name and role", 1, sent.size)
    }
}
