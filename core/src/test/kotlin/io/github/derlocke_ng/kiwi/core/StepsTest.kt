package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StepsTest {
    private fun loggedIn(node: FakeControlNode): ControlApi {
        val invite = Invite.parse(node.newInvite())
        val key = AgeKey.new()
        return Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
    }

    @Test
    fun `the machines still to set up are read, their buttons as jobs`() {
        FakeControlNode().use { node ->
            node.steps = """{"steps": [
              {"machine": "crumble", "role": "master", "phase": "build", "title": "It is a rented server at netcup.", "text": "Everything on that server is erased.",
               "here": false, "actions": [{"label": "Install it at netcup", "job": {"action": "setup", "hosts": ["crumble"]}, "confirm": "Install crumble now?"}], "provider": "netcup"},
              {"machine": "papaya", "role": "node", "phase": "install", "title": "It is the machine this page runs on.", "text": "Setting it up takes a few minutes.\nThis page moves then.",
               "here": true, "moves_to": "https://control.papaya.home", "reach": {"ok": false, "waiting": ["pixel"]},
               "actions": [{"label": "Set it up", "job": {"action": "setup", "hosts": ["papaya"], "only": true}, "needs": ["at"], "ask": {"at": {"label": "Its address right now", "help": "The router's page lists it."}}},
                           {"label": "Devices", "href": "/devices"}, {"label": "Elsewhere", "href": "https://x"}]},
              {"title": "no machine"}]}"""
            val api = loggedIn(node)
            val cards = Steps.read(api)
            assertEquals(listOf("crumble", "papaya"), cards.map { it.machine })
            assertEquals("Install crumble now?", cards[0].actions[0].confirm)
            assertNull(cards[0].movesTo)
            val papaya = cards[1]
            assertEquals(listOf("Setting it up takes a few minutes.", "This page moves then."), papaya.text)
            assertEquals("https://control.papaya.home", papaya.movesTo)
            // nothing may open the page on the VPN yet (kiwi-server 2.366); a card that moves no page says nothing
            assertEquals(false, papaya.reached)
            assertNull(cards[0].reached)
            // a page of the control node only: an address elsewhere is no button
            assertEquals(listOf("Set it up", "Devices"), papaya.actions.map { it.label })
            val setUp = papaya.actions[0]
            assertTrue(setUp.only)
            assertEquals("Its address right now", setUp.askAt)
            assertEquals("/devices", papaya.actions[1].href)

            Jobs.start(api, setUp.action, setUp.hosts, at = "192.168.1.30", only = setUp.only)
            val job = node.jobs.values.last()
            assertEquals("setup" to "192.168.1.30", job.action to job.at)
            assertTrue(job.only)
        }
        FakeControlNode(old = true).use { node -> assertEquals(emptyList<SetupCard>(), Steps.read(loggedIn(node))) }
    }

    @Test
    fun `the words that lead to a setting, only to a page of the control node`() {
        val card = Steps.card(
            kotlinx.serialization.json.Json.parseToJsonElement(
                """{"machine": "kumquat", "phase": "bare", "title": "No role yet.", "text": "Set it in its settings, under Role.",
                "links": [{"words": "Role", "go": "/hosts/kumquat?tab=settings&section=role"}, {"words": "x", "go": "https://elsewhere"},
                {"words": "", "go": "/recovery"}, {"words": "y", "go": "//elsewhere"}]}""",
            ) as kotlinx.serialization.json.JsonObject,
        )!!
        org.junit.Assert.assertEquals(listOf("Role" to "/hosts/kumquat?tab=settings&section=role"), card.links)
    }
}
