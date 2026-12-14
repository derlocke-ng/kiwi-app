package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FederationTest {
    private fun loggedIn(node: FakeControlNode): ControlApi {
        val invite = Invite.parse(node.newInvite())
        val key = AgeKey.new()
        return Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
    }

    private val linked = """
        {"friends": {"domain": "friends", "mesh": "10.20.0.0/16", "share": ["media.sorbet"], "from": [], "exit": ["family"],
                     "internet": false, "ca": "", "ca_mark": "ab12cd34", "ca_why": "it signs only its own names"},
         "aunt": {"domain": "aunt", "mesh": "10.30.0.0/16", "share": [], "from": ["10.30.3.0/24"], "exit": true, "internet": true,
                  "ca": "", "ca_mark": "", "ca_why": "it may sign any name"}}
    """

    @Test
    fun `a link file is given and another network's taken, once or again`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            // a link file as kiwi-server writes it, and as Kiwi knows one shared into it
            val mine = Federation.linkFile(api)
            assertTrue(Linked.isLinkFile(mine))
            assertFalse(Linked.isLinkFile("hello\nfederation: 2\n"))
            val wrong = assertThrows(FormRefused::class.java) { Federation.take(api, "hello") }
            assertEquals("That is no link file.", wrong.wrong["card"])
            val card = "# kiwi2's link file for a linked network. Nothing secret.\nfederation: 1\nnetwork: kiwi2\n"
            val linked = Federation.take(api, card)
            assertEquals("kiwi2", linked.network)
            assertEquals(listOf("kiwi2 is linked.", "Apply both masters."), linked.said)
            assertEquals("0123456789abcdef0123456789abcdef", linked.caMark)
            assertEquals("kiwi2", assertThrows(LinkedAlready::class.java) { Federation.take(api, card) }.network)
            assertEquals(null, linked.signed)
            // a master waits for an Apply after the link
            assertEquals(listOf("gate"), linked.apply)
            val again = Federation.take(api, card, again = true)
            assertTrue(again.again)
            // the certificates signed here for the other network's machines (one domain): back to its admin
            assertEquals(SignedBack("kiwi2-signed.yml", "federation-signed: 1\nnetwork: gate\n"), again.signed)
            assertTrue(Linked.isLinkFile(again.signed!!.text))
            // a 409 that names no network is a refusal, not "linked already"
            val clash = assertThrows(KiwiException::class.java) { Federation.take(api, card.replace("kiwi2'", "clash'")) }
            assertEquals(Problem.Refused, clash.problem)
        }
    }

    @Test
    fun `the linked networks are read`() {
        FakeControlNode().use { node ->
            node.federation = linked
            val read = Federation.read(loggedIn(node))
            assertEquals(listOf("aunt", "friends"), read.map { it.name })
            assertEquals(Partner("friends", "friends", "10.20.0.0/16", listOf("media.sorbet"), emptyList(), true, listOf("family"), false, "ab12cd34", "it signs only its own names"), read[1])
            assertEquals(true, read[0].exit)
            assertEquals(emptyList<String>(), read[0].exitGroups)
        }
    }

    @Test
    fun `a change is handed over as the control node takes it`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            val aunt = Partner("aunt", "aunt", "", emptyList(), listOf("10.30.3.0/24"), true, emptyList(), true, "", "")
            Federation.save(api, aunt)
            assertEquals(
                JsonObject(mapOf("aunt" to JsonObject(mapOf("from" to JsonArray(listOf(JsonPrimitive("10.30.3.0/24"))), "exit" to JsonPrimitive(true), "internet" to JsonPrimitive(true))))),
                node.federationPosted.last(),
            )
            Federation.save(api, aunt.copy(exitGroups = listOf("family")))
            assertEquals(JsonArray(listOf(JsonPrimitive("family"))), (node.federationPosted.last()["aunt"] as JsonObject)["exit"])
            Federation.save(api, aunt.copy(exit = false, exitGroups = listOf("family")))
            assertEquals(JsonPrimitive(false), (node.federationPosted.last()["aunt"] as JsonObject)["exit"])
            val e = assertThrows(KiwiException::class.java) { Federation.save(api, aunt.copy(name = "nobody")) }
            assertEquals("no linked network called nobody", e.detail)
        }
    }
}
