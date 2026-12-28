package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.PlaceAnswer
import io.github.derlocke_ng.kiwi.core.Places
import io.github.derlocke_ng.kiwi.ui.theme.KiwiTheme
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * How Kiwi's lists stand with many machines and people (kiwi-server's backlog 396): measured and drawn with made-up data, never
 * judged. The times are this computer's: they say how a list grows, not how long a phone takes. Into `build/pictures/lists.txt`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-420dpi")
class LongListsPicturesTest {
    // only when pictures are asked for: the release build has no activity to draw them in
    private val asked = System.getProperty("kiwi.pictures") == "true"
    private val drawn = if (asked) createComposeRule() else null

    @get:Rule
    val rule: org.junit.rules.TestRule = drawn ?: org.junit.rules.TestRule { base, _ -> base }

    private val noWays = PlaceWays({ _, _, _ -> }, { _, _, _, _ -> }, {}, {}, {}, {})

    @Before
    fun onlyWhenAsked() = assumeTrue(asked)

    private fun answer(name: String): JsonObject =
        Json.parseToJsonElement(javaClass.getResource("/places/$name.json")!!.readText()).jsonObject

    private fun JsonObject.with(vararg new: Pair<String, kotlinx.serialization.json.JsonElement>) = JsonObject(this + new)

    /** The place [json] with its part number [part] changed. */
    private fun changed(json: JsonObject, part: Int, how: (JsonObject) -> JsonObject): PlaceAnswer {
        val place = json.getValue("place").jsonObject
        val parts = place.getValue("parts").jsonArray.mapIndexed { i, p -> if (i == part) how(p.jsonObject) else p }
        return Places.of(json.with("place" to place.with("parts" to JsonArray(parts))))!!
    }

    /** [n] machines, twelve at each site. */
    private fun machines(n: Int): PlaceAnswer = changed(answer("machines"), 0) { table ->
        val group = table.getValue("groups").jsonArray.maxBy { it.jsonObject.getValue("rows").jsonArray.size }.jsonObject
        val rows = group.getValue("rows").jsonArray.map { it.jsonObject }
        table.with(
            "groups" to JsonArray(
                (0 until n).chunked(12).mapIndexed { site, those ->
                    val names = those.map { "machine-%03d".format(it + 1) }
                    group.with(
                        "title" to JsonPrimitive("site-%02d".format(site + 1)), "slug" to JsonPrimitive("site-$site"), "n" to JsonPrimitive(those.size),
                        "machines" to JsonArray(names.map { JsonPrimitive(it) }),
                        "rows" to JsonArray(names.mapIndexed { i, name -> rows[i % rows.size].with("name" to JsonPrimitive(name), "go" to JsonPrimitive("/hosts/$name")) }),
                    )
                },
            ),
        )
    }

    /** [n] people with an account. */
    private fun people(n: Int): PlaceAnswer = changed(answer("accounts"), 1) { group ->
        val rows = group.getValue("rows").jsonArray.map { it.jsonObject }
        group.with("rows" to JsonArray((1..n).map { i -> rows[i % rows.size].with("title" to JsonPrimitive("person-%04d".format(i)), "sub" to JsonPrimitive("Made up $i")) }))
    }

    /** [n] devices on the VPN. */
    private fun devices(n: Int): PlaceAnswer = changed(answer("devices"), 1) { table ->
        val group = table.getValue("groups").jsonArray.first().jsonObject
        val rows = group.getValue("rows").jsonArray.map { it.jsonObject }
        table.with("groups" to JsonArray(listOf(group.with("n" to JsonPrimitive(n), "rows" to JsonArray((1..n).map { i -> rows[i % rows.size].with("name" to JsonPrimitive("device-%03d".format(i))) })))))
    }

    /** The services of [n] machines, as many each as papaya has. */
    private fun services(n: Int): PlaceAnswer {
        val json = answer("services")
        val place = json.getValue("place").jsonObject
        val parts = place.getValue("parts").jsonArray.map { it.jsonObject }
        val one = parts.filter { "rows" in it }.maxBy { it.getValue("rows").jsonArray.size }
        val many = (1..n).map { i -> one.with("title" to JsonPrimitive("machine-%03d".format(i))) }
        return Places.of(json.with("place" to place.with("parts" to JsonArray(parts.filter { "rows" !in it } + many))))!!
    }

    /** [n] entries of one day. */
    private fun activity(n: Int): PlaceAnswer = changed(answer("activity"), 1) { group ->
        val rows = group.getValue("rows").jsonArray.map { it.jsonObject }
        group.with("rows" to JsonArray((1..n).map { i -> rows[i % rows.size] }))
    }

    private fun measured(what: String, path: String, sizes: List<Int>, of: (Int) -> PlaceAnswer) =
        measuredAs(what, sizes, of) { place -> PlaceScreen(path, Shown(value = place), {}, noWays) }

    private fun <T : Any> measuredAs(what: String, sizes: List<Int>, of: (Int) -> T, draw: @androidx.compose.runtime.Composable (T) -> Unit) {
        val compose = drawn ?: return
        var shown by mutableStateOf<Pair<Int, T>?>(null)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalInspectionMode provides true) {
                KiwiTheme(darkTheme = true) {
                    Surface {
                        Column {
                            Text("Made up: ${shown?.first ?: 0} $what", Modifier.fillMaxWidth().background(Color(0xFFB3261E)).padding(horizontal = 12.dp, vertical = 4.dp), color = Color.White)
                            shown?.let { (n, place) -> key(n) { draw(place) } }
                        }
                    }
                }
            }
        }
        val out = File("build/pictures/lists.txt").apply { parentFile?.mkdirs() }
        // once for nothing: the classes are loaded
        val all = listOf(sizes.first()) + sizes
        all.forEachIndexed { turn, n ->
            val place = of(n)
            val times = (1..3).map {
                compose.runOnUiThread { shown = null; Snapshot.sendApplyNotifications() }
                compose.mainClock.advanceTimeBy(100)
                compose.waitForIdle()
                val from = System.nanoTime()
                compose.runOnUiThread { shown = n to place; Snapshot.sendApplyNotifications() }
                compose.mainClock.advanceTimeBy(100)
                compose.waitForIdle()
                (System.nanoTime() - from) / 1_000_000
            }
            val range = compose.onAllNodes(hasScrollAction()).fetchSemanticsNodes()
                .mapNotNull { it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)?.maxValue?.invoke() }.maxOrNull() ?: 0f
            val screens = 1 + range / (compose.onRoot().fetchSemanticsNode().size.height.toFloat())
            // nothing drawn would look fast
            check(n < 100 || screens > 1.5) { "$n $what are no list: $screens screens" }
            if (turn > 0) out.appendText("$what: $n, ${times.joinToString(" / ")} ms, %.0f screens high\n".format(screens))
            if (turn == all.lastIndex) compose.onRoot().captureRoboImage("build/pictures/many-${what.replace(' ', '-')}.png")
        }
    }

    @Test
    fun manyMachines() = measured("machines", "/machines", listOf(9, 30, 100, 300), ::machines)

    @Test
    fun manyPeople() = measured("people", "/accounts", listOf(3, 20, 200, 2000), ::people)

    @Test
    fun manyDevices() = measured("devices", "/devices", listOf(3, 30, 300), ::devices)

    @Test
    fun manyServices() = measured("machines with 7 services each", "/services", listOf(3, 30, 100), ::services)

    @Test
    fun muchActivity() = measured("entries of a day", "/activity", listOf(3, 30, 300), ::activity)

    /** The map as kiwi-server's own layout has it for so many machines (picture.py, `resources/many`); from 119 (a site each) to 211 (all at one) on Kiwi leaves it out (`Pages.map`). */
    @Test
    fun aBigMap() = measuredAs(
        "machines on the map", listOf(30, 100, 180),
        { n -> io.github.derlocke_ng.kiwi.core.Pages.homeOf(javaClass.getResource("/many/map-$n.json")!!.readText()).map!! },
    ) { map -> Column(Modifier.verticalScroll(rememberScrollState())) { MapView(map) {} } }
}
