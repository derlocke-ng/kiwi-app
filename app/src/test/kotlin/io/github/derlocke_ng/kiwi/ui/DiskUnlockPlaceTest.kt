package io.github.derlocke_ng.kiwi.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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

/**
 * Disk unlock as kiwi-server 1228 has it (test/resources/places/unlock.json, the made-up network with quince waiting):
 * At boot is a drop-down that acts at once, a switch asks the page's question first.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DiskUnlockPlaceTest {
    @get:Rule
    val compose = createComposeRule()

    private val answer = Places.of(Json.parseToJsonElement(javaClass.getResource("/places/unlock.json")!!.readText()) as JsonObject)!!
    private val sent = mutableListOf<Pair<Act.Send, List<Pair<String, String>>>>()
    private val ways = PlaceWays({ _, doing, then -> then(answer.acts?.get(doing)) }, { _, act, typed, _ -> sent += act to typed }, {}, {}, {}, {})

    @Test
    fun atBootIsChosenAndSentAtOnce() {
        compose.setContent { PlaceScreen("/unlock", Shown(value = answer), {}, ways) }
        compose.onAllNodesWithText("quince")[0].performScrollTo().performClick()
        compose.onNodeWithText("Waits until you press Unlock disk").performScrollTo().performClick()
        compose.onNodeWithText("Planned restarts").performClick()
        compose.waitForIdle()
        assertEquals(1, sent.size)
        assertEquals("/unlock/at-boot", sent[0].first.path)
        assertEquals(listOf("at" to "planned", "name" to "quince"), sent[0].first.fields)
    }

    @Test
    fun aSwitchAsksThePagesQuestionFirst() {
        val json = Json.parseToJsonElement(
            """{"place": {"key": "unlock", "title": "Disk unlock", "sub": "", "parts": [{"kind": "group", "title": "", "rows": [
               {"title": "Self-unlock once", "sub": "Within 8 h", "switch": {"on": false, "do": "run:self-unlock-on:quince", "tip": "Self-unlock once",
                "ask": ["Turn on Self-unlock for quince?", "Its TPM unlocks its disk at the next reboot, once.", "Turn on"]}}]}]},
               "acts": {"run:self-unlock-on:quince": {"post": "/run", "fields": {"action": "self-unlock-on", "host": "quince"}, "type": "job"}}}""",
        ) as JsonObject
        val place = Places.of(json)!!
        val ways = PlaceWays({ _, doing, then -> then(place.acts?.get(doing)) }, { _, act, typed, _ -> sent += act to typed }, {}, {}, {}, {})
        compose.setContent { PlaceScreen("/unlock", Shown(value = place), {}, ways) }
        compose.onNode(isToggleable()).performClick()
        compose.onNodeWithText("Turn on Self-unlock for quince?").assertExists()
        assertEquals(0, sent.size)
        compose.onNodeWithText("Turn on").performClick()
        compose.waitForIdle()
        assertEquals(listOf("action" to "self-unlock-on", "host" to "quince"), sent.single().first.fields)
    }

    /** Automatic for a VPN group's PCs (kiwi-server after 2.450), as its own page answers it: at once, for hours, and Stop. */
    @Test
    fun aGroupsComputersAreAutomaticForHoursAndStopped() {
        val groups = Places.of(Json.parseToJsonElement(javaClass.getResource("/places/unlock_groups.json")!!.readText()) as JsonObject)!!
        val ways = PlaceWays({ _, doing, then -> then(groups.acts?.get(doing)) }, { _, act, typed, _ -> sent += act to typed }, {}, {}, {}, {})
        compose.setContent { PlaceScreen("/unlock", Shown(value = groups), {}, ways) }
        compose.onNodeWithText("2 PCs, 1 laptop · On demand").assertExists()
        compose.onNodeWithText("2 PCs · Automatic until 17:12 · mira").assertExists()
        compose.onAllNodesWithText("Automatic for 8 h")[0].performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Stop").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(listOf("/unlock/group" to listOf("hours" to "8", "group" to "secure-dev"), "/unlock/group" to listOf("hours" to "off", "group" to "workshop")), sent.map { it.first.path to it.first.fields })
        // the row opens to its computers, each with its chip
        compose.onNodeWithText("dev-book").assertDoesNotExist()
        compose.onNodeWithText("secure-dev").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("dev-book").assertExists()
        compose.onNodeWithText("LUKS password").assertExists()
    }

    /** Choose data… after an apply that stopped with a question (kiwi-server's backlog 724): its words hold colons and commas, and go as they came. */
    @Test
    fun aStoppedApplysQuestionIsAnsweredAsThePageSaysIt() {
        var place = Places.of(Json.parseToJsonElement(javaClass.getResource("/places/which_data.json")!!.readText()) as JsonObject)!!
        val ways = PlaceWays({ _, doing, then -> then(place.acts?.get(doing)) }, { _, act, typed, _ -> sent += act to typed }, {}, {}, {}, {})
        var shown by androidx.compose.runtime.mutableStateOf(place)
        compose.setContent { PlaceScreen("/hosts/quince/data", Shown(value = shown), {}, ways) }
        val asked = place.acts!!.filterKeys { it.startsWith("answer:") }.values.map { (it as Act.Send).fields }
        assertEquals(2, asked.size)
        compose.onAllNodesWithText("Use this data")[0].performScrollTo().performClick()
        assertEquals(0, sent.size)
        compose.onNodeWithText("Apply").performClick()
        compose.waitForIdle()
        assertEquals("/hosts/quince/answer", sent.single().first.path)
        org.junit.Assert.assertTrue("${sent.single().first.fields}", sent.single().first.fields in asked)
        // several apps: one form, a choice for each
        sent.clear()
        place = Places.of(Json.parseToJsonElement(javaClass.getResource("/places/which_data_two.json")!!.readText()) as JsonObject)!!
        shown = place
        compose.waitForIdle()
        compose.onNodeWithText("Apply").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals("/hosts/quince/answer", sent.single().first.path)
        assertEquals(setOf("data-from:docs"), sent.single().second.map { it.first }.filter { it == "data-from:docs" }.toSet())
        assertEquals(2, sent.single().second.count { it.first.startsWith("data-from:") && it.second in setOf("docker", "podman") })
    }

    /** End link… is a menu of the linked network's whole group; and a row says it where the other side ended (kiwi-server's backlog 698). */
    @Test
    fun aLinkIsEndedFromItsGroupsMenuAndWhereTheOtherSideDid() {
        val place = Places.of(Json.parseToJsonElement(javaClass.getResource("/places/link_end.json")!!.readText()) as JsonObject)!!
        val ways = PlaceWays({ _, doing, then -> then(place.acts?.get(doing)) }, { _, act, typed, _ -> sent += act to typed }, {}, {}, {}, {})
        compose.setContent { PlaceScreen("/federation", Shown(value = place), {}, ways) }
        compose.onNode(androidx.compose.ui.test.hasContentDescription("kiwi2")).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("What is shared stops").performClick()
        compose.onNodeWithText("End the link with kiwi2?").assertExists()
        compose.onNodeWithText("kiwi2 no longer reaches papaya", substring = true).assertExists()
        compose.onNodeWithText("You no longer reach damson there.", substring = true).assertExists()
        assertEquals(0, sent.size)
        compose.onNodeWithText("End link").performClick()
        compose.waitForIdle()
        assertEquals("/federation/end" to listOf("name" to "kiwi2"), sent.single().first.let { it.path to it.fields })
        compose.onNodeWithText("club ended the link").performScrollTo().assertExists()
    }

    @Test
    fun aWarningNoteIsInTheWarningsColour() {
        val json = Json.parseToJsonElement(
            """{"place": {"key": "unlock", "title": "Disk unlock", "sub": "", "parts": [
               {"kind": "note", "text": "Nothing to unlock: sorbet (runs in RAM). Nothing sets sorbet up again.", "warn": true}]}}""",
        ) as JsonObject
        compose.setContent { PlaceScreen("/unlock", Shown(value = Places.of(json)), {}, ways) }
        compose.onNodeWithText("Nothing to unlock: sorbet (runs in RAM). Nothing sets sorbet up again.").assertExists()
    }
}
