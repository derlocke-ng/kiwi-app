package io.github.derlocke_ng.kiwi.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.Act
import io.github.derlocke_ng.kiwi.core.Places
import io.github.derlocke_ng.kiwi.core.Sent
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A place's tiles and tables. Compliance's: a law's number shows its measures alone, in the same screen; once more shows all. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlaceTilesTest {
    @get:Rule
    val compose = createComposeRule()

    /** The search called a machine Unreachable that every other screen said waits for unlock (a real network, 29 Dec 2026). */
    @Test
    fun theSearchSaysThatAMachineWaitsForUnlock() {
        val lab = io.github.derlocke_ng.kiwi.core.Machine("lab1", "lab1.home", "node", "ucore", "applied", "", emptyList(), emptyList(), emptySet(), emptyList(), emptyList())
        val seen = io.github.derlocke_ng.kiwi.Seen(
            network = io.github.derlocke_ng.kiwi.core.Network("home", listOf(lab)),
            look = io.github.derlocke_ng.kiwi.core.Look(1795000000L, mapOf("lab1" to io.github.derlocke_ng.kiwi.core.Health("lab1", io.github.derlocke_ng.kiwi.core.State.Down, emptyList(), emptyList())), null),
        )
        var waits by androidx.compose.runtime.mutableStateOf(listOf("lab1"))
        compose.setContent { SearchScreen(seen, emptyList(), {}, {}, {}, {}, {}, {}, startText = "lab", waits = waits) }
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Waiting for unlock", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Unreachable", substring = true).assertDoesNotExist()
        waits = emptyList()
        compose.waitForIdle()
        compose.onNodeWithText("Unreachable", substring = true).assertExists()
    }

    /** A hosting provider without a page for the sign-in: what it asks for is typed, sent once, and gone from the fields. */
    @Test
    fun aProvidersKeysAreTypedSentOnceAndGone() {
        val sent = mutableListOf<Map<String, String>>()
        val keys = listOf(io.github.derlocke_ng.kiwi.core.HosterKey("id", "Client ID", false, ""), io.github.derlocke_ng.kiwi.core.HosterKey("secret", "Client secret", true, ""))
        compose.setContent { HosterAsk(keys, true) { sent += it } }
        compose.onNodeWithText("List its servers").performClick()
        assertEquals(0, sent.size)
        compose.onNodeWithText("Client ID").performTextInput("12")
        compose.onNodeWithText("Client secret").performTextInput("S3CRET")
        // what stands on the screen: dots
        assertEquals("•".repeat(6), compose.onNodeWithText("Client secret").fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text)
        compose.onNodeWithText("List its servers").performClick()
        compose.waitForIdle()
        assertEquals(listOf(mapOf("id" to "12", "secret" to "S3CRET")), sent)
        compose.onNodeWithText("12").assertDoesNotExist()
    }

    /** On a real network "Add controller…" stood out over its list's edge, and "Invite code…" touched "New account…" (29 Dec 2026). */
    @Test
    fun aGroupsButtonsEndWithItsListAndDoNotTouch() {
        val json = Json.parseToJsonElement(
            """{"place": {"key": "x", "title": "X", "sub": "", "parts": [
               {"kind": "group", "title": "Accounts", "buttons": [{"label": "Invite code…", "do": "a", "style": "flat"}, {"label": "New account…", "do": "a", "style": "accent"}], "rows": [{"title": "mira"}]},
               {"kind": "group", "title": "Controllers", "buttons": [{"label": "Add controller…", "do": "a", "style": "flat"}], "rows": [{"title": "laptop"}]}]},
               "acts": {"a": {"href": "/a"}}}""",
        ) as JsonObject
        compose.setContent { PlaceScreen("/x", Shown(value = Places.of(json)), {}, PlaceWays({ _, _, _ -> }, { _, _, _, _ -> }, {}, {}, {}, {})) }
        fun at(label: String) = compose.onNode(androidx.compose.ui.test.hasText(label) and androidx.compose.ui.test.hasClickAction()).getUnclippedBoundsInRoot()
        assertEquals(at("New account…").right, at("Add controller…").right)
        org.junit.Assert.assertTrue(at("New account…").left - at("Invite code…").right >= androidx.compose.ui.unit.Dp(7.5f))
    }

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

    /** Devices with none yet: the button to add one stands once, beside the table's title. */
    @Test
    fun aTableHasItsButtonsOnce() {
        val json = Json.parseToJsonElement(
            """{"place": {"key": "devices", "title": "Devices", "sub": "", "parts": [{"kind": "table", "title": "On your VPN", "info": "", "cols": [],
               "groups": [], "empty": "No device yet.", "buttons": [{"label": "Add smartphone or PC…", "do": "add:device", "style": "suggested"}]}]}}""",
        ) as JsonObject
        compose.setContent { PlaceScreen("/devices", Shown(value = Places.of(json)), {}, PlaceWays({ _, _, _ -> }, { _, _, _, _ -> }, {}, {}, {}, {})) }
        compose.onAllNodesWithText("Add smartphone or PC…").assertCountEquals(1)
        compose.onNodeWithText("No device yet.").assertExists()
    }

    /** A managed desktop's apps: one switched on and one that was off go as the page's form sends them, the hidden mark too. */
    @Test
    fun aSheetSendsItsSwitchesAndHiddenFields() {
        val json = Json.parseToJsonElement(javaClass.getResource("/places/desk_settings.json")!!.readText()) as JsonObject
        val sent = mutableListOf<Pair<String, String>>()
        val ways = PlaceWays({ _, _, then -> then(Act.Send("/desktops/desk/save", emptyList())) }, { _, _, typed, _ -> sent += typed }, {}, {}, {}, {})
        compose.setContent { PlaceScreen("/desktops/desk?tab=settings", Shown(value = Places.of(json)), {}, ways) }
        compose.onNodeWithText("Firefox").performScrollTo().performClick()
        compose.onNodeWithText("Boot SSH").performScrollTo().performClick()
        compose.onNodeWithText("Save").performClick()
        assertEquals(listOf("app.org.mozilla.firefox" to "yes"), sent.filter { it.first.startsWith("app.") })
        assertEquals(listOf("org.inkscape.Inkscape"), sent.filter { it.first == "apps_more" }.map { it.second })
        assertEquals(listOf("1"), sent.filter { it.first == "apps_shown" }.map { it.second })
        assertEquals(listOf("ring.quince" to "yes"), sent.filter { it.first.startsWith("ring.") })
        // (kiwi-server 2.461)
        assertEquals(mapOf("boot_ssh" to "yes", "boot_ssh_shown" to "1"), sent.filter { it.first.startsWith("boot_ssh") }.toMap())
    }

    /** A question's switch, named and set by the page: one that stands on is sent once it is turned off, any other once it is on. */
    @Test
    fun aQuestionsSwitchGoesWithTheForm() {
        val json = Json.parseToJsonElement(
            """{"place": {"key": "x", "title": "X", "sub": "", "parts": [{"kind": "group", "title": "", "rows": [{"title": "quince", "buttons": [
               {"label": "Reboot…", "do": "machine:reboot:quince"},
               {"label": "Reinstall…", "do": "machine:netboot:quince", "ask": ["Reinstall quince over the network?", "Its disk is wiped.", "Reinstall", {"name": "restart", "label": "Restart now"}]}]}]}]},
               "acts": {"machine:reboot:quince": {"post": "/run", "fields": {"action": "reboot", "host": "quince"}, "verb": "Reboot",
                  "confirm": "Reboot quince? It is away for a few minutes. Its disk waits for its LUKS password: Unlock it too sends it.",
                  "switch": {"name": "no-unlock", "label": "Unlock it too", "off": true}},
               "machine:netboot:quince": {"post": "/hosts/quince/netboot", "fields": {}}}}""",
        ) as JsonObject
        val place = Places.of(json)
        val sent = mutableListOf<List<Pair<String, String>>>()
        val ways = PlaceWays({ _, doing, then -> then(place!!.acts!![doing]) }, { _, _, typed, _ -> sent += typed }, {}, {}, {}, {})
        compose.setContent { PlaceScreen("/hosts/quince", Shown(value = place), {}, ways) }
        fun press(label: String, turn: String?, verb: String) {
            compose.onNodeWithText(label).performScrollTo().performClick()
            turn?.let { compose.onNodeWithText(it).performClick() }
            compose.onNodeWithText(verb).performClick()
        }
        press("Reboot…", null, "Reboot")
        press("Reboot…", "Unlock it too", "Reboot")
        press("Reinstall…", null, "Reinstall")
        press("Reinstall…", "Restart now", "Reinstall")
        assertEquals(listOf(emptyList(), listOf("no-unlock" to "1"), emptyList(), listOf("restart" to "1")), sent)
    }

    /** Several ticked machines: the bar's switch stands in the question where its `when` says so for one of them, and always without one. */
    @Test
    fun theBarsSwitchFollowsItsRows() {
        val too = """"switch": {"name": "no-unlock", "label": "Unlock it too", "off": true"""
        val json = Json.parseToJsonElement(
            """{"place": {"key": "machines", "title": "Machines", "sub": "", "parts": [{"kind": "table", "filter": {"q": ""}, "groups": [{"title": "home", "n": 2, "rows": [
               {"name": "papaya", "tick": true, "too": false, "state": ["OK", "ok", ""]}, {"name": "quince", "tick": true, "too": true, "state": ["OK", "ok", ""]}]}],
               "bar": {"machines": [{"label": "Reboot these", "do": "ticked:reboot", "ask": ["Reboot the ticked machines?", "", "Reboot"], $too, "when": "too"}},
                 {"label": "Wake these", "do": "ticked:wake", "ask": ["Power on the ticked machines?", "", "Power on"], $too}}], "desktops": []}}]},
               "acts": {"ticked:reboot": {"post": "/run-many", "fields": {"action": "reboot"}}, "ticked:wake": {"post": "/run-many", "fields": {"action": "wake"}}}}""",
        ) as JsonObject
        val place = Places.of(json)
        val sent = mutableListOf<List<Pair<String, String>>>()
        val ways = PlaceWays({ _, doing, then -> then(place!!.acts!![doing]) }, { _, _, typed, _ -> sent += typed }, {}, {}, {}, {})
        compose.setContent { PlaceScreen("/machines", Shown(value = place), {}, ways) }
        val boxes = compose.onAllNodes(androidx.compose.ui.test.isToggleable())
        // (the first is the site's own box for all of them)
        boxes[1].performScrollTo().performClick()
        compose.onNodeWithText("Reboot these").performScrollTo().performClick()
        compose.onNodeWithText("Unlock it too").assertDoesNotExist()
        compose.onNodeWithText("Reboot").performClick()
        compose.onNodeWithText("Wake these").performClick()
        compose.onNodeWithText("Unlock it too").performClick()
        compose.onNodeWithText("Power on").performClick()
        boxes[2].performScrollTo().performClick()
        compose.onNodeWithText("Reboot these").performScrollTo().performClick()
        compose.onNodeWithText("Unlock it too").performClick()
        compose.onNodeWithText("Reboot").performClick()
        assertEquals(listOf("host" to "papaya"), sent[0])
        assertEquals(listOf("host" to "papaya", "no-unlock" to "1"), sent[1])
        assertEquals(setOf("host" to "papaya", "host" to "quince", "no-unlock" to "1"), sent[2].toSet())
    }

    /** What went wrong stays on the place, brought into sight; a short word of what was done goes by at the foot instead. */
    @Test
    fun whatWentWrongIsBroughtIntoSight() {
        val rows = (1..60).joinToString(",") { """{"title": "row $it"}""" }
        val json = Json.parseToJsonElement(
            """{"place": {"key": "x", "title": "X", "sub": "", "parts": [{"kind": "group", "title": "", "rows": [$rows]},
               {"kind": "group", "title": "", "rows": [{"title": "last", "buttons": [{"label": "Try it", "do": "try"}]}]}]}}""",
        ) as JsonObject
        var answer: Sent = Sent.Said("quince is off.", true)
        val ways = PlaceWays({ _, _, then -> then(Act.Send("/try", emptyList())) }, { _, _, _, then -> then(answer) }, {}, {}, {}, {})
        compose.setContent { PlaceScreen("/x", Shown(value = Places.of(json)), {}, ways) }
        compose.onNodeWithText("Try it").performScrollTo().performClick()
        compose.onNodeWithText("quince is off.").assertIsDisplayed()
        answer = Sent.Said("quince is muted.", false)
        compose.onNodeWithText("Try it").performScrollTo().performClick()
        compose.onAllNodesWithText("quince is muted.").assertCountEquals(0)
        compose.onAllNodesWithText("quince is off.").assertCountEquals(0)
    }

    /** What waits for a machine's window restarts only after the page's question. */
    @Test
    fun aRestartThatWaitsIsAskedFirst() {
        val json = Json.parseToJsonElement(javaClass.getResource("/places/changes.json")!!.readText()) as JsonObject
        val sent = mutableListOf<String>()
        val ways = PlaceWays({ _, doing, then -> then(Act.Send("/" + doing, emptyList())) }, { _, act, _, _ -> sent += act.path }, {}, {}, {}, {})
        compose.setContent { PlaceScreen("/", Shown(value = Places.of(json)), {}, ways) }
        compose.onNodeWithText("Now").performClick()
        assertEquals(emptyList<String>(), sent)
        compose.onNodeWithText("Restart").performClick()
        compose.onNodeWithText("Try again").performClick()
        assertEquals(listOf("/held-now:quince", "/again:medlar"), sent)
    }

    @Test
    fun takeSiteSavesItAndStaysOnTheMachine() {
        // kiwi-server 881's quiet row on a machine's overview, as ui.site_row makes it
        val json = Json.parseToJsonElement(
            """{"place": {"key": "machine", "title": "lychee", "sub": "", "parts": [{"key": "", "where": "page", "kind": "group",
            "title": "", "desc": "", "info": "", "link": "", "rows": [{"title": "Reports from office", "sub": "Settings say home",
            "lines": 0, "buttons": [{"label": "Take office", "do": "take-site:office:lychee", "style": "flat", "icon": ""}]}]}]}}""",
        ) as JsonObject
        val sent = mutableListOf<Pair<String, List<Pair<String, String>>>>()
        var read = 0
        val ways = PlaceWays(
            { _, doing, then -> then(Act.Send("/hosts/lychee/settings", listOf("f:network.site" to doing.split(':')[1]))) },
            { _, act, _, then -> sent += act.path to act.fields; then(Sent.Place("/hosts/lychee/settings?saved=1")) },
            {}, { error("not replaced: Kiwi stays on the machine") }, {}, {},
        )
        compose.setContent { PlaceScreen("/hosts/lychee", Shown(value = Places.of(json)), { read++ }, ways) }
        compose.onNodeWithText("Reports from office").assertExists()
        val before = read
        compose.onNodeWithText("Take office").performClick()
        assertEquals(listOf("/hosts/lychee/settings" to listOf("f:network.site" to "office")), sent)
        // read again where it is: the row goes once the settings say office
        assertEquals(before + 1, read)
    }
}
