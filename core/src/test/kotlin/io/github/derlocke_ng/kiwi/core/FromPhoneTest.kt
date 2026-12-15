package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class FromPhoneTest {
    private fun all(zone: String, keyboard: String, locale: String) = mapOf("timezone" to zone, "keyboard" to keyboard, "locale" to locale)

    @Test
    fun `the phone's zone, keyboard and language as a Debian install takes them`() {
        assertEquals(all("Europe/Berlin", "de", "de_DE.UTF-8"), FromPhone.answers("Europe/Berlin", "de", "DE"))
        assertEquals(all("Europe/Zurich", "ch", "fr_CH.UTF-8"), FromPhone.answers("Europe/Zurich", "fr", "CH"))
        assertEquals(all("Europe/London", "gb", "en_GB.UTF-8"), FromPhone.answers("Europe/London", "en", "GB"))
        // the layout is not always named as the language
        assertEquals(all("Europe/Stockholm", "se", "sv_SE.UTF-8"), FromPhone.answers("Europe/Stockholm", "sv", "SE"))
        // a pair there is no locale for (a phone in English in Germany): the language's own country
        assertEquals(all("Europe/Berlin", "us", "en_US.UTF-8"), FromPhone.answers("Europe/Berlin", "en", "DE"))
        assertEquals("de_DE.UTF-8", FromPhone.answers("", "de", "")["locale"])
        // a language with no layout here, and an offset instead of a place: the machine's own stay
        assertEquals(mapOf("timezone" to "America/Argentina/Buenos_Aires"), FromPhone.answers("America/Argentina/Buenos_Aires", "ja", "JP"))
        assertEquals(emptyMap<String, String>(), FromPhone.answers("GMT+02:00", "", ""))
        assertEquals(emptyMap<String, String>(), FromPhone.answers("Etc/UTC", "", ""))
    }

    private fun form(zone: String) = FirstRun.formOf(
        Json.parseToJsonElement(
            """{"steps": [{"id": "start", "step": "Requirements", "questions": [
                {"id": "timezone", "label": "Time zone", "default": "$zone"}, {"id": "keyboard", "label": "Keyboard", "default": "us"},
                {"id": "domain", "label": "Name ending", "default": "home"}]}]}""",
        ) as JsonObject,
    )

    @Test
    fun `they stand in the form only where the machine could not tell`() {
        val known = all("Europe/Berlin", "de", "de_DE.UTF-8")
        val got = form("Etc/UTC").knowing(known)
        assertEquals(listOf("Europe/Berlin", "de", "home"), got.steps.single().questions.map { it.defaultText })
        // only what is asked is said to come from the phone
        assertEquals(listOf("Europe/Berlin", "de"), got.fromPhone)
        val knows = form("America/New_York")
        assertSame(knows, knows.knowing(known))
    }
}
