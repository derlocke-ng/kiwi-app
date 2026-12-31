package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class ControllersTest {
    private fun problem(block: () -> Unit): KiwiException = assertThrows(KiwiException::class.java) { block() }

    private fun join(node: FakeControlNode, name: String): ControlApi {
        val invite = Invite.parse(node.newInvite())
        val key = AgeKey.new()
        return Controller.login(Controller.join(invite, Controller.fleetOf(invite), name, key), key)
    }

    @Test
    fun `the computers that manage the network are listed, and a lost one removed`() {
        FakeControlNode().use { node ->
            val api = join(node, "phone")
            join(node, "laptop")
            node.rotation = """{"pending": ["sorbet"], "last": null, "seed_pending": [], "seed_last": "2026-12-01T10:00:00",
                "rings": [{"name": "house", "pending": ["papaya"], "under_way": true, "last": null}, {"name": ""}]}"""
            val seen = Controllers.read(api)
            val rows = seen.rows
            assertEquals(Rotation(listOf("sorbet"), null, emptyList(), "2026-12-01T10:00:00", listOf(RingRotation("house", listOf("papaya"), true, null))), seen.rotation)
            assertEquals(listOf("control", "recovery", "phone", "laptop"), rows.map { it.name })
            assertEquals("your recovery key, on paper", rows[1].words)
            assertEquals(listOf(false, false, true, false), rows.map { it.me })
            assertEquals(listOf(false, false, false, true), rows.map { it.removable })

            val after = Controllers.remove(api, "laptop").rows
            assertEquals(listOf("control", "recovery", "phone"), after.map { it.name })
            assertFalse("laptop" in node.controllers)
            node.rotation = null
            assertEquals(null, Controllers.read(api).rotation)

            // never itself, nor the control node's own key
            assertEquals(Problem.Refused, problem { Controllers.remove(api, "phone") }.problem)
            assertEquals("that is the computer asking: remove it from another one", problem { Controllers.remove(api, "phone") }.detail)
            assertEquals(Problem.Refused, problem { Controllers.remove(api, "control") }.problem)
            assertEquals(Problem.Refused, problem { Controllers.remove(api, "gone") }.problem)
            assertEquals(Problem.BadName, problem { Controllers.remove(api, "../x") }.problem)
        }
    }

    @Test
    fun `whoever is no admin sees their own, and what a removed one leaves behind is said`() {
        FakeControlNode().use { node ->
            node.controllers["pixel"] = AgeKey.new().public
            node.controllers["pixel-9"] = AgeKey.new().public
            node.tokens["t"] = "pixel"
            val api = ControlApi(node.url, node.ca.pem, token = "t")
            assertFalse(Controllers.read(api).own)
            node.controllersOwn = true
            assertEquals(true to listOf("pixel", "pixel-9"), Controllers.read(api).let { it.own to it.rows.map { r -> r.name } })
            node.removeWarning = "Its key is still in node1's boot system."
            val gone = Controllers.remove(api, "pixel-9")
            assertEquals(listOf("pixel") to "Its key is still in node1's boot system.", gone.rows.map { it.name } to gone.warning)
            // an older control node does not say it later; a newer one says it until it is out
            assertEquals(null, Controllers.read(api).left)
            node.keysLeft = """[{"controller": "pixel-9", "machines": ["node1", "node2"]}]"""
            assertEquals(listOf(KeyLeft("pixel-9", listOf("node1", "node2"))), Controllers.read(api).left)
            node.keysLeft = "[]"
            assertEquals(emptyList<KeyLeft>(), Controllers.read(api).left)
        }
    }

    @Test
    fun `a refusal in words is no ended login, and only the control node's words are for people`() {
        FakeControlNode().use { node ->
            node.controllers["pixel"] = AgeKey.new().public
            node.controllers["pixel-9"] = AgeKey.new().public
            node.tokens["t"] = "pixel"
            val api = ControlApi(node.url, node.ca.pem, token = "t")
            fun refused(answer: String): KiwiException {
                node.removeRefused = answer
                return assertThrows(KiwiException::class.java) { Controllers.remove(api, "pixel-9") }
            }
            val said = refused("""{"error": "pixel-9 joined with an invite."}""")
            assertEquals(Problem.Refused to "pixel-9 joined with an invite.", said.problem to said.words)
            assertEquals(Problem.AdminOnly to null, refused("""{"error": "role", "needs": "admin"}""").let { it.problem to it.words })
            assertEquals(Problem.LoggedOut, refused("""{"error": "refused"}""").problem)
        }
        // what a connection says is for Details, never for a line
        assertEquals(null, KiwiException(Problem.NoAnswer, java.io.IOException("Connection reset")).words)
    }

    @Test
    fun `an older control node and a stale token are told apart`() {
        FakeControlNode(old = true).use { node -> assertEquals(Problem.OldControlNode, problem { Controllers.read(join(node, "phone")) }.problem) }
        FakeControlNode().use { node ->
            val api = join(node, "phone").apply { token = "gone"; renew = null }
            assertEquals(Problem.LoggedOut, problem { Controllers.read(api) }.problem)
        }
    }

    @Test
    fun `the CA and the masters' WireGuard keys under rotation are read as the page has them, and their steps run as jobs`() {
        FakeControlNode().use { node ->
            val api = join(node, "phone")
            node.rotation = """{"pending": [], "last": null, "seed_pending": [], "seed_last": null, "rings": [],
                "ca": {"under_way": true, "begun": "2026-12-09T10:00:00", "kind": "rsa4096", "last": null,
                       "waits": [{"name": "deb2", "why": "has not reported the new CA"}], "finishes": null, "finishes_words": ""},
                "wireguard": [
                  {"name": "gate", "begun": "2026-12-09T10:00:00", "switched": null, "last": null, "devices": ["annas-phone"],
                   "switch_waits": [], "window": "Sundays 03:00", "switches": "2026-12-13 03:00", "switches_words": "Sunday at 03:00"},
                  {"name": "lime", "begun": null, "switched": null, "last": "2026-11-01T08:00:00", "devices": []}]}"""
            val rot = Controllers.read(api).rotation!!
            assertEquals(CaRotation("rsa4096", null, true, "2026-12-09T10:00:00", listOf(Waiting("deb2", "has not reported the new CA")), ""), rot.ca)
            assertEquals(listOf("gate", "lime"), rot.wireguard.map { it.name })
            val gate = rot.wireguard[0]
            assertEquals("Sunday at 03:00", gate.switchesWords)
            assertEquals("Sundays 03:00", gate.window)
            assertEquals(listOf("annas-phone"), gate.devices)
            assertEquals(null, rot.wireguard[1].begun)
            assertEquals(listOf("CA certificate", "WireGuard key of gate"), rot.underWay)

            Jobs.start(api, "rotate-wireguard", emptyList(), at = "switch", module = "gate")
            val job = node.jobs.values.last()
            assertEquals("rotate-wireguard" to "gate", job.action to job.module)
            assertEquals("switch", job.at)
            Jobs.start(api, "rotate-ca", emptyList(), at = "finish")
            assertEquals("finish", node.jobs.values.last().at)

            // an older control node: neither
            node.rotation = """{"pending": [], "last": null, "seed_pending": [], "seed_last": null, "rings": []}"""
            val older = Controllers.read(api).rotation!!
            assertEquals(null, older.ca)
            assertEquals(emptyList<String>(), older.underWay)
        }
    }
}
