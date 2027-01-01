package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class ProvisionTest {
    private fun loggedIn(node: FakeControlNode): ControlApi {
        val invite = Invite.parse(node.newInvite())
        val key = AgeKey.new()
        return Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
    }

    // as kiwi-server's GET /api/machines/add gives it, shortened
    private val form = """
        {"kinds": [
          {"kind": "home", "title": "At home", "text": "A PC or a server.", "ways": [
            {"way": "media", "title": "From a USB stick", "text": "", "form": "add", "fields": [
              {"name": "name", "label": "Name", "type": "text", "required": true, "default": "", "suggestions": ["sorbet", "lychee"]},
              {"name": "preset", "label": "What it does", "type": "choice", "choices": [{"value": "cloud", "label": "Files and photos"}, "minimal"], "default": "cloud"},
              {"name": "modules", "label": "Apps", "type": "apps", "default": ["cloud"]},
              {"name": "plain", "label": "Not encrypted", "type": "check", "advanced": true, "info": "Only without a TPM."},
              {"name": "auto_data_disk", "label": "Use empty disk", "type": "check", "help": "", "default": true, "info": "On the largest empty internal disk."}]}]},
          {"kind": "rented", "title": "A rented server", "text": "", "ways": [{"way": "netcup", "title": "At netcup", "fields": [{"name": "hoster", "type": "sign-in"}, {"name": "provider_server", "type": "server"}]}]},
          {"title": "nameless"}],
         "providers": [{"provider": "netcup", "name": "netcup", "login_kept": false}],
         "apps": [{"category": "Files", "apps": [{"name": "cloud", "title": "Nextcloud", "text": "Files and photos"}, {"name": "paperless", "title": "Paperless", "text": ""}]}],
         "presets": [{"preset": "cloud", "title": "Cloud", "apps": ["cloud"]}, {"preset": "minimal", "title": "Minimal", "apps": []}]}
    """

    @Test
    fun `a provider without a page of its own is given what was typed, once, and one with a page nothing`() {
        val keys = HosterKey.of(
            listOf("""{"key": "id", "title": "Client ID", "secret": false, "help": "Under API"}""", """{"key": "secret", "title": "Client secret", "secret": true}""", """{"key": "odd"}""", """{"title": "no key"}""")
                .map { kotlinx.serialization.json.Json.parseToJsonElement(it) as kotlinx.serialization.json.JsonObject },
        )
        // what does not say that it is no secret is one
        assertEquals(listOf("id" to false, "secret" to true, "odd" to true), keys.map { it.key to it.secret })
        FakeControlNode().use { node ->
            node.controllers["pixel"] = AgeKey.new().public
            node.tokens["t"] = "pixel"
            val api = ControlApi(node.url, node.ca.pem, token = "t")
            Provision.hosterLogin(api, "netcup")
            Provision.hosterLogin(api, "netcup", mapOf("id" to " 12 ", "secret" to "S3CRET"))
            assertEquals(listOf("{}", """{"keys":{"id":"12","secret":"S3CRET"}}"""), node.hosterAsked)
        }
    }

    @Test
    fun `a closed store is known by its field, whatever the code and the words`() {
        FakeControlNode().use { node ->
            val api = ControlApi(node.url, node.ca.pem)
            for (code in listOf(400, 403, 409, 423, 503)) {
                node.answerAs["/api/settings"] = code to """{"error": "the secret store is closed: log in", "closed": true}"""
                assertEquals("$code", Problem.StoreClosed, org.junit.Assert.assertThrows(KiwiException::class.java) { api.call("GET", "/api/settings") }.problem)
            }
            // the same words without the field say nothing of the kind, nor does the field in an answer that went well
            for ((code, said) in listOf(409 to """{"error": "the secret store is closed: log in"}""", 409 to """{"error": "x", "closed": false}""", 200 to """{"closed": true}""")) {
                node.answerAs["/api/settings"] = code to said
                assertEquals(code, api.call("GET", "/api/settings").status)
            }
        }
    }

    @Test
    fun `opening the store shows why it stays closed, and the password still goes to the page where no role can be read`() {
        FakeControlNode().use { node ->
            val api = ControlApi(node.url, node.ca.pem)
            node.answerAs["/api/store/open"] = 409 to """{"error": "a folder is in its place", "closed": true}"""
            val said = org.junit.Assert.assertThrows(KiwiException::class.java) { openStore(api, "page-pw") }
            assertEquals(Problem.Refused to "a folder is in its place", said.problem to said.detail)
            node.answerAs["/api/store/open"] = 403 to """{"error": "role", "needs": "admin", "closed": true}"""
            org.junit.Assert.assertTrue(openStore(api, "page-pw"))
            org.junit.Assert.assertTrue(node.requests.any { it == "POST /login" })
        }
    }

    @Test
    fun `a role nobody can read while the store is closed is told apart`() {
        FakeControlNode().use { node ->
            val api = ControlApi(node.url, node.ca.pem)
            for ((answer, problem) in listOf(
                """{"error": "role", "needs": "admin", "closed": true}""" to Problem.StoreClosed, """{"error": "the secret store is closed", "closed": true}""" to Problem.StoreClosed, """{"error": "role", "needs": "admin", "closed": false}""" to Problem.AdminOnly,
                """{"error": "role", "needs": "operator"}""" to Problem.OperatorOnly,
            )) {
                node.answerAs["/api/settings"] = 403 to answer
                val said = org.junit.Assert.assertThrows(KiwiException::class.java) { api.call("GET", "/api/settings") }.problem
                assertEquals(problem, said)
                org.junit.Assert.assertTrue(said.ofRole)
            }
        }
    }

    @Test
    fun `the Add a machine form is read as the page has it, and a machine added`() {
        FakeControlNode().use { node ->
            node.addForm = form
            val api = loggedIn(node)
            val read = Provision.form(api)
            assertEquals(listOf("home", "rented"), read.kinds.map { it.kind })
            val fields = read.kinds[0].ways[0].fields
            assertEquals(listOf("name", "preset", "modules", "plain", "auto_data_disk"), fields.map { it.name })
            assertEquals(listOf("cloud", "minimal"), fields[1].choices.map { it.value })
            assertEquals("cloud", fields[2].default)
            // the picker's apps, from the form's own list where the field names none
            assertEquals(listOf("cloud", "paperless"), fields[2].choices.map { it.value })
            assertEquals("Nextcloud", fields[2].choices[0].label)
            // by category, the ticks the preset's until they are the owner's own
            assertEquals(listOf("Files"), read.apps.groups.map { it.category })
            assertEquals(listOf("cloud"), read.apps.ticked(null, "cloud"))
            assertEquals(listOf("paperless"), read.apps.ticked("paperless", "cloud"))
            assertTrue(fields[3].advanced)
            // what a switch's ⓘ says is no paragraph under it
            assertEquals("" to "Only without a TPM.", fields[3].help to fields[3].info)
            assertEquals("true", fields[4].default)
            assertEquals(listOf("sorbet", "lychee"), fields[0].suggestions)
            assertEquals(Hoster("netcup", "netcup", false), read.providers[0])
            assertEquals(false, read.asksKey)

            val wrong = assertThrows(FormRefused::class.java) { Provision.add(api, "home", "media", mapOf("name" to "")) }
            assertEquals("A name, please.", wrong.wrong["name"])
            val added = Provision.add(api, "home", "media", mapOf("name" to "sorbet", "preset" to "cloud"), mapOf("modules" to listOf("cloud", "vault")))
            assertEquals("sorbet", added.name)
            assertEquals("build", added.next?.actions?.first()?.action)
            assertEquals(listOf("cloud", "vault"), (node.addedBodies.last()["modules"] as JsonArray).map { (it as JsonPrimitive).content })
            assertEquals(Problem.Refused, assertThrows(KiwiException::class.java) { Provision.add(api, "home", "media", mapOf("name" to "sorbet")) }.problem)
        }
    }

    @Test
    fun `a hoster is signed in at and its servers listed`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            val signIn = Provision.hosterLogin(api, "netcup")
            assertEquals("ABCD-1234", signIn.userCode)
            val listed = Provision.hosterState(api, "netcup", signIn.handle)
            assertEquals("listed", listed.state)
            assertEquals(HosterServer("v1", "v2202612", "188.68.1.2"), listed.servers[0])
        }
    }

    @Test
    fun `install media is read, fetched again from where it stopped, and checked by its sum`() {
        FakeControlNode().use { node ->
            node.media = ByteArray(3_000_000) { (it % 251).toByte() }
            val api = loggedIn(node)
            val info = Provision.media(api, "papaya")
            assertEquals("ready", info.state)
            assertEquals(3_000_000L, info.size)
            assertEquals("papaya.iso", info.file)

            // the first half was fetched before: the rest is asked for
            val got = ByteArrayOutputStream()
            got.write(node.media, 0, 1_000_000)
            val fetched = api.download(Provision.mediaPath("papaya", false), 1_000_000, { append -> if (!append) got.reset(); got }, { _, _ -> }, { false })
            assertFalse(fetched.restarted)
            assertArrayEquals(node.media, got.toByteArray())
            assertEquals(info.sha256, fetched.sha256)
            assertEquals(fetched.sha256, sha256Of(got.toByteArray().inputStream()))

            assertEquals("20261208-130100-cd34", Provision.mediaDo(api, "papaya", make = true))
            assertEquals(Problem.Stopped, assertThrows(KiwiException::class.java) {
                api.download(Provision.mediaPath("papaya", false), 0, { ByteArrayOutputStream() }, { _, _ -> }, { true })
            }.problem)
        }
    }

    @Test
    fun `a board's image comes by the download act, breaks off, goes on where it stopped and is checked`() {
        FakeControlNode().use { node ->
            node.board = ByteArray(5_000_000) { (it * 7 % 253).toByte() }
            node.boardBreaksAt = 2_000_000
            val api = loggedIn(node)
            val act = Places.act(api, "board-image:papaya", "/hosts/papaya") as Act.Fetch
            assertEquals("/api/files/papaya-board.img.xz", act.path)
            assertEquals("papaya-board.img.xz", act.name)
            assertEquals(5_000_000L, act.size)
            assertEquals(sha256Of(node.board.inputStream()), act.sha256)

            // the connection breaks after 2 MB: what came is kept, never held as a whole
            val got = ByteArrayOutputStream()
            val open = { append: Boolean -> if (!append) got.reset(); got }
            // (the fake falls silent there: not waited for as long as a phone does)
            val patience = downloadReadS
            downloadReadS = 3
            try {
                assertThrows(Exception::class.java) { api.download(act.path, 0, open, { _, _ -> }, { false }, act.sha256, Problem.NoFile) }
            } finally {
                downloadReadS = patience
            }
            val had = got.size()
            assertTrue(had in 1..4_999_999)
            // again: from there on
            var last = 0L
            val fetched = api.download(act.path, had.toLong(), open, { done, _ -> last = done }, { false }, act.sha256, Problem.NoFile)
            assertFalse(fetched.restarted)
            assertEquals(5_000_000L, last)
            assertArrayEquals(node.board, got.toByteArray())
            assertEquals(act.sha256, sha256Of(got.toByteArray().inputStream()))

            // gone from the control node meanwhile: said so, not "no install media"
            node.board = ByteArray(0)
            assertEquals(Problem.NoFile, assertThrows(KiwiException::class.java) {
                api.download(act.path, 0, { ByteArrayOutputStream() }, { _, _ -> }, { false }, missing = Problem.NoFile)
            }.problem)
        }
    }

    @Test
    fun `the download act's file name and sum are taken only as they may stand`() {
        fun of(j: String) = Places.actOf(kotlinx.serialization.json.Json.parseToJsonElement(j)) as? Act.Fetch
        assertEquals("kiwi-download", of("""{"download": "/api/files/x/", "name": "../../etc"}""")!!.name)
        assertEquals("b.img", of("""{"download": "/api/files/b.img", "name": ".hidden"}""")!!.name)
        assertEquals("", of("""{"download": "/f", "sha256": "nope"}""")!!.sha256)
        assertEquals(0L, of("""{"download": "/f", "size": -3}""")!!.size)
        assertEquals(null, of("""{"download": "https://elsewhere.example/f"}"""))
        assertEquals(null, of("""{"download": "//elsewhere.example/f"}"""))
    }

    @Test
    fun `a sign-in at the hoster is followed for as long as its person takes, and its handle stays`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            for (state in listOf<(String) -> HosterSignIn>({ Provision.hosterState(api, "netcup", it) }, { FirstRun.hosterState(api, it) })) {
                node.hosterWaits = 3
                var now = Provision.hosterLogin(api, "netcup")
                val seen = mutableListOf<String>()
                // as the screens do: the next look goes by what the one before gave
                while (now.state != "listed" && seen.size < 10) { now = state(now.handle); seen += now.state }
                assertEquals(listOf("signing-in", "signing-in", "signing-in", "listed"), seen)
                // the machine is made with it: the control node knows by it whose servers these are
                assertEquals("h1", now.handle)
                assertEquals("v1", now.servers.single().id)
            }
        }
    }
}
