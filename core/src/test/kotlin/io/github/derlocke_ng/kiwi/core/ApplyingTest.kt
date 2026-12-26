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
