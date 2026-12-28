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
               "here": false, "actions": [{"label": "Install it at netcup", "job": {"action": "setup", "hosts": ["crumble"], "again": true}, "confirm": "Install crumble now?"}], "provider": "netcup"},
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
            // installed again, everything on it gone: only where the step itself says so, and never said otherwise
            assertEquals(null, job.again)
            assertEquals(listOf(false, false), papaya.actions.map { it.again })
            val install = cards[0].actions[0]
            assertTrue(install.again)
            Jobs.start(api, install.action, install.hosts, only = install.only, again = install.again)
            assertEquals("true", node.jobs.values.last().again)
            assertEquals(listOf("crumble"), node.jobs.values.last().hosts)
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

    @Test
    fun `a board's image ready has a Download that fetches the file itself, its page beside`() {
        val sum = "ab".repeat(32)
        val card = Steps.card(
            kotlinx.serialization.json.Json.parseToJsonElement(
                """{"machine": "node1", "role": "node", "phase": "install", "title": "Image ready", "text": "node1.img.xz, 812 MB, SHA-256 $sum",
                "actions": [{"download": "/api/machines/node1/media", "name": "node1.img.xz", "size": 851443712, "sha256": "$sum", "href": "/hosts/node1/media",
                  "type": "download", "label": "Download", "do": "media-file:node1"},
                 {"label": "Remove image", "do": "media-drop:node1", "post": "/hosts/node1/media/drop", "fields": {"back": "media"}},
                 {"label": "Set it up", "job": {"action": "setup", "hosts": ["node1"]}}]}""",
            ) as kotlinx.serialization.json.JsonObject,
        )!!
        val download = card.actions.first()
        assertEquals("Download", download.label)
        assertEquals(Act.Fetch("/api/machines/node1/media", "node1.img.xz", 851443712, sum), download.fetch)
        assertEquals("/hosts/node1/media", download.href)
        assertEquals(listOf("Download", "Remove image", "Set it up"), card.actions.map { it.label })
        // the page's own form, sent as the page sends it
        assertEquals(Act.Send("/hosts/node1/media/drop", listOf("back" to "media")), card.actions[1].send)
        assertEquals(null, card.actions[2].send)
    }

    @Test
    fun `an install goes with the mark of the question answered, and one that no longer fits starts nothing`() {
        FakeControlNode().use { node ->
            fun card(mark: String, disk: String) = """{"steps": [{"machine": "crumble", "role": "master", "phase": "build", "title": "", "text": "", "actions": [
                {"label": "Install at netcup", "confirm": "Install crumble? ERASES $disk.", "job": {"action": "setup", "hosts": ["crumble"], "again": true, "confirmed": "$mark"}},
                {"label": "Set up", "job": {"action": "setup", "hosts": ["crumble"], "only": true}}]}]}"""
            val api = loggedIn(node)
            fun start(a: StepAction) = Jobs.start(api, a.action, a.hosts, only = a.only, again = a.again, confirmed = a.confirmed)
            val old = "a".repeat(64); val new = "b".repeat(64)
            node.installNow = old
            node.steps = card(old, "vda")
            val (install, setUp) = Steps.read(api).single().actions
            assertEquals(old, install.confirmed)
            // taken
            start(install)
            assertEquals(1, node.jobs.size)
            // changed meanwhile: refused in its own words, nothing started
            node.installNow = new
            node.steps = card(new, "vda, vdb")
            val e = org.junit.Assert.assertThrows(KiwiException::class.java) { start(install) }
            assertEquals(Problem.JobRefused, e.problem)
            assertTrue(e.detail.orEmpty().startsWith("The server, its disks"))
            assertEquals(1, node.jobs.size)
            // read again: the new question, and its mark is taken
            val again = Steps.read(api).single().actions[0]
            assertEquals("Install crumble? ERASES vda, vdb.", again.confirm)
            start(again)
            assertEquals(2, node.jobs.size)
            // a set-up installs nothing: it has no mark and needs none
            assertEquals("", setUp.confirmed)
            start(setUp)
            assertEquals(3, node.jobs.size)
        }
    }
}
