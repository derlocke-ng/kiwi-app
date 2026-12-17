package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlacesTest {
    private fun loggedIn(node: FakeControlNode): ControlApi {
        val invite = Invite.parse(node.newInvite())
        val key = AgeKey.new()
        return Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
    }

    private fun problem(block: () -> Unit): KiwiException = org.junit.Assert.assertThrows(KiwiException::class.java) { block() }

    @Test
    fun `a place is read as the page has it, with what its buttons do`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            node.placeDevices = javaClass.getResource("/places/devices.json")!!.readText()
            val read = Places.read(api, "/devices")!!
            assertEquals("Devices", read.place!!["title"]?.let { (it as kotlinx.serialization.json.JsonPrimitive).content })
            assertTrue(read.place!!["parts"] is kotlinx.serialization.json.JsonArray)
            val acts = read.acts!!
            assertTrue(acts.isNotEmpty())
            // every act is one of the page's: a place of its own, a form of its own, text to copy
            acts.values.filterNotNull().forEach { a ->
                when (a) {
                    is Act.Open -> assertTrue(a.to, Places.pathOk(a.to) || a.to.startsWith("https://"))
                    is Act.Send -> assertTrue(a.path, Places.pathOk(a.path))
                    is Act.Copy -> Unit
                }
            }
        }
    }

    @Test
    fun `an older control node answers its HTML, and Kiwi says so`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            assertEquals(Problem.OldControlNode, problem { Places.read(api, "/devices") }.problem)
        }
    }

    @Test
    fun `only paths of the control node itself are asked or sent to`() {
        assertTrue(Places.pathOk("/hosts/quince?tab=services"))
        listOf("https://elsewhere/x", "//elsewhere/x", "devices", "/a\\b", "/a\nb").forEach { assertTrue(it, !Places.pathOk(it)) }
        assertNull(Places.actOf(kotlinx.serialization.json.Json.parseToJsonElement("""{"href": "javascript:alert(1)"}""")))
        assertNull(Places.actOf(kotlinx.serialization.json.Json.parseToJsonElement("""{"post": "https://elsewhere/steal"}""")))
        assertEquals(Act.Open("https://cloud.papaya.example"), Places.actOf(kotlinx.serialization.json.Json.parseToJsonElement("""{"href": "https://cloud.papaya.example"}""")))
        assertEquals(Act.Copy("x"), Places.actOf(kotlinx.serialization.json.Json.parseToJsonElement("""{"copy": "x"}""")))
    }

    @Test
    fun `a button is asked of the control node and its form sent as the page's`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            val act = Places.act(api, "device-remove:laptop", "/devices") as Act.Send
            assertEquals("/devices/remove", act.path)
            assertEquals(listOf("name" to "laptop"), act.fields)
            assertTrue(act.confirm.startsWith("Remove laptop?"))
            assertNull(Places.act(api, "nothing:here", "/devices"))
            assertEquals(Sent.Job("20261212-1"), Places.send(api, act.path, act.fields + ("why" to "lost & found")))
            assertEquals("name=laptop&why=lost+%26+found", node.formsSent.last())
            assertEquals(Sent.Said("Uses: a number from 1 to 99.", true), Places.send(api, "/accounts/invite", listOf("uses" to "0")))
            api.token = "gone"; api.renew = null
            assertEquals(Problem.LoggedOut, problem { Places.act(api, "device-remove:laptop", "/devices") }.problem)
        }
    }

    @Test
    fun `what is shown once comes apart from the place and is never part of it`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            val luks = Places.read(api, "/api/hosts/desk/luks-password")!!
            assertNull(luks.place)
            assertEquals("made-up-not-a-secret", luks.once.single().shown.value)
            assertTrue(!luks.once.single().qr)
            val made = Places.send(api, "/accounts/invite", listOf("uses" to "1")) as Sent.Shown
            assertEquals(listOf("ABCD-EFGH" to false, "https://x/#join=1" to true), made.once.map { it.shown.value to it.qr })
            assertEquals("Made.", made.said)
            // a code is never in what is logged of it
            assertTrue("ABCD" !in made.once.first().shown.toString())
        }
    }

    /** An order the machine's agent refused: its words come with the machine's place, apart from what the page says. */
    @Test
    fun aPlaceCarriesWhyAnOrderWasRefused() {
        val answer = Places.of(kotlinx.serialization.json.Json.parseToJsonElement(
            """{"place": {"key": "host", "title": "quince", "parts": []}, "said": "", "here": "/hosts/quince", "acts": {},
               "error": "its agent does not take orders yet"}""",
        ) as kotlinx.serialization.json.JsonObject)!!
        assertEquals("its agent does not take orders yet", answer.error)
        assertEquals("", Places.of(kotlinx.serialization.json.Json.parseToJsonElement("""{"place": {"parts": []}}""") as kotlinx.serialization.json.JsonObject)!!.error)
    }
}
