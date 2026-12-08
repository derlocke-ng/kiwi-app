package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SourcesTest {
    private fun problem(block: () -> Unit): KiwiException = assertThrows(KiwiException::class.java) { block() }

    private fun loggedIn(node: FakeControlNode): ControlApi {
        val invite = Invite.parse(node.newInvite())
        val key = AgeKey.new()
        return Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
    }

    private val sources = """
        {"sources": [{"name": "kiwi-modules", "url": "https://github.com/example/kiwi-modules", "ref": "v0.150.0", "tag": "v0.150.0",
                      "commit": "abc1234", "modules": ["cloud", "vault"]},
                     {"name": "mine", "url": "https://git.example.org/me/mods", "ref": "main", "tag": "", "commit": "def5678", "modules": []}],
         "news": {}}
    """

    @Test
    fun `the sources are read, and with a look for news`() {
        FakeControlNode().use { node ->
            node.sources = sources
            node.sourcesChecked = sources.replace("\"news\": {}", "\"news\": {\"kiwi-modules\": {\"tag\": \"v0.151.0\", \"commit\": \"fff\"}, \"mine\": {\"error\": \"no answer\"}}")
            val api = loggedIn(node)
            val read = Sources.read(api)
            assertEquals(ModuleSource("kiwi-modules", "https://github.com/example/kiwi-modules", "v0.150.0", "v0.150.0", "abc1234", listOf("cloud", "vault")), read.sources[0])
            assertTrue(read.news.isEmpty())
            val checked = Sources.read(api, check = true)
            assertEquals(News("v0.151.0", "fff", null), checked.news["kiwi-modules"])
            assertEquals("no answer", checked.news.getValue("mine").error)
        }
    }

    @Test
    fun `a source is added, updated and removed as the page does it`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            assertEquals("add: done", Sources.add(api, "https://git.example.org/me/mods", ref = "v1"))
            assertEquals("update: done", Sources.update(api, "kiwi-modules", "v0.151.0"))
            assertEquals("remove: done", Sources.remove(api, "mine"))
            assertEquals(
                listOf(listOf("add", "https://git.example.org/me/mods", "", "v1"), listOf("update", "", "kiwi-modules", "v0.151.0"), listOf("remove", "", "mine", "")),
                node.sourceOps,
            )
            assertEquals("no module source called nobody", problem { Sources.remove(api, "nobody") }.detail)
            // only https is handed over
            assertEquals(Problem.Refused, problem { Sources.add(api, "http://git.example.org/x") }.problem)
            assertEquals(3, node.sourceOps.size)
        }
    }
}
