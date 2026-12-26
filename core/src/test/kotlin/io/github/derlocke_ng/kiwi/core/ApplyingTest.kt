package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ApplyingTest {
    private fun of(text: String) = Applyings.of(Json.parseToJsonElement(text) as JsonObject)

    @Test
    fun aRunningApply() {
        val a = of("""{"html": "<div></div>", "bar": {"level": "run", "title": "Applying", "count": "6 of 9", "failed": "1 failed",
            "fraction": 0.66, "go": "/jobs/a1b2", "button": "Open job", "job": "a1b2"}, "toast": ""}""")
        val b = a.bar!!
        assertEquals("run", b.level)
        assertEquals("6 of 9", b.count)
        assertEquals("1 failed", b.failed)
        assertEquals(0.66f, b.fraction!!, 0.001f)
        assertEquals("/jobs/a1b2", b.go)
        assertEquals("a1b2", b.job)
    }

    @Test
    fun endedWellIsAWord() {
        val a = of("""{"html": "", "bar": null, "toast": "Applied to 9 machines"}""")
        assertNull(a.bar)
        assertEquals("Applied to 9 machines", a.toast)
    }

    @Test
    fun theMachinesThatFetchItThemselves() {
        val b = of("""{"bar": {"level": "run", "title": "Applying", "count": "3 of 5", "failed": "", "fraction": 0.6, "go": "/", "button": "Show", "job": ""}}""").bar!!
        assertEquals("", b.job)
        assertEquals("/", b.go)
    }

    @Test
    fun nothingOddIsTaken() {
        assertNull(of("""{"bar": {"level": "blink", "title": "x"}}""").bar)
        assertEquals("", of("""{"bar": {"level": "bad", "title": "Apply failed", "go": "https://elsewhere", "job": "../x"}}""").bar!!.go)
    }
}

class OverviewTest {
    @Test
    fun waitingFirstAndFactsThatLeadOn() {
        val home = Pages.homeOf(
            """{"sub": "", "banner": {"text": "1 waiting for unlock", "level": "warn", "to": "/machines?q=state:unlock"},
            "tiles": [], "problems": [], "down": [], "shortcuts": [],
            "waiting": [{"machine": "quince", "text": "Restarted 02:36. On demand.", "buttons": [{"label": "Unlock disk", "do": "run:unlock:quince", "ask": null}]},
                        {"machine": "../x", "text": "", "buttons": []}],
            "waiting_all": {"label": "Unlock all", "do": "unlock-all:quince,papaya"},
            "facts": [{"label": "Domain", "value": ".home", "to": "/settings?section=base:Machine"}, {"label": "Tunnels", "value": "2 of 2 connected"}]}""",
        )
        assertEquals("/machines?q=state:unlock", home.banner!!.to)
        assertEquals(listOf("quince"), home.waiting.map { it.machine })
        assertEquals("run:unlock:quince", home.waiting.single().buttons.single().act)
        assertEquals("unlock-all:quince,papaya", home.waitingAll!!.act)
        assertEquals(listOf("/settings?section=base:Machine", ""), home.facts.map { it.to })
    }

    @Test
    fun beforeTheFieldsCame() {
        val home = Pages.homeOf("""{"sub": "", "tiles": [], "facts": [{"label": "Domain", "value": ".home"}]}""")
        assertEquals(emptyList<PageWaiting>(), home.waiting)
        assertNull(home.waitingAll)
    }
}
