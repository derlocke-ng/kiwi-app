package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.Json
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
    fun `the network's CA certificate is a file to fetch, as a board's image is`() {
        val act = Places.actOf(kotlinx.serialization.json.Json.parseToJsonElement(
            """{"download": "/api/client/ca?download=1", "name": "kiwiCA.pem", "size": 2034, "sha256": "${"ab".repeat(32)}",
               "href": "/api/client/ca?download=1", "type": "download"}""",
        ))
        assertEquals(Act.Fetch("/api/client/ca?download=1", "kiwiCA.pem", 2034, "ab".repeat(32)), act)
    }

    /** Unlock it too at Reboot and Power on (kiwi-server 2.462): it stands on, and is sent only when it is turned off. */
    @Test
    fun `a question's switch is read with its form, and says what it sends`() {
        fun act(switch: String) = Places.actOf(Json.parseToJsonElement("""{"post": "/run", "fields": {"action": "wake"}, "confirm": "Power on quince?", "verb": "Power on"$switch}""")) as Act.Send
        val too = act(""", "switch": {"name": "no-unlock", "label": "Unlock it too", "off": true}""")
        assertEquals("Power on", too.verb)
        assertEquals(true, too.switch!!.startsOn)
        assertEquals(emptyList<Pair<String, String>>(), too.switch!!.sent(true))
        assertEquals(listOf("no-unlock" to "1"), too.switch!!.sent(false))
        val now = act(""", "switch": {"name": "restart", "label": "Restart now"}""").switch!!
        assertEquals(false, now.startsOn)
        assertEquals(listOf("restart" to "1"), now.sent(true))
        assertEquals(emptyList<Pair<String, String>>(), now.sent(false))
        assertEquals(null, act("").switch)
        assertEquals(null, act(""", "switch": {"on": true, "do": "x"}""").switch)
    }

    @Test
    fun `a drop-down's form takes the value chosen where it says so, and nothing else`() {
        val act = Places.actOf(kotlinx.serialization.json.Json.parseToJsonElement(
            """{"post": "/unlock/set", "fields": {"what": "need", "value": "%s", "name": "lychee"}, "type": "form"}""",
        )) as Act.Send
        assertEquals(listOf("what" to "need", "value" to "2", "name" to "lychee"), act.filled("2").fields)
        assertEquals("/unlock/set", act.filled("2").path)
    }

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
                    is Act.Download -> assertTrue(a.path, Places.pathOk(a.path))
                    is Act.Send -> assertTrue(a.path, Places.pathOk(a.path))
                    is Act.Copy -> Unit
                    is Act.Fetch -> assertTrue(a.path, Places.pathOk(a.path))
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
    fun `a page that leads to the login has a new token got, once, and nothing is said`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            node.forgetTokens()
            assertEquals("Machines", Places.read(api, "/machines")!!.place!!.text("title"))
            assertEquals(1, node.sentToLogin)
            // a form of the page's: the login page did nothing with it, so it is sent again and done once
            node.forgetTokens()
            Places.send(api, "/machines/rename", listOf("name" to "quince"))
            assertEquals(listOf("name=quince"), node.formsSent)
            assertEquals(2, node.sentToLogin)
        }
    }

    @Test
    fun `where a form leads, its one sentence is taken along, and the address is the place's own`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            val form = listOf("name" to "quince")
            node.renamedTo = "/machines?q=state:bad&answer=abc-_1#quince"
            node.answerOnce = "quince is called medlar now."
            assertEquals(Sent.Place("/machines?q=state:bad#quince", "quince is called medlar now."), Places.send(api, "/machines/rename", form))
            assertEquals("", node.answerOnce)
            // its sentence lost: the form is done all the same
            node.renamedTo = "/nothing-there?answer=abc"
            assertEquals(Sent.Place("/nothing-there"), Places.send(api, "/machines/rename", form))
            // an older control node leads on without a word
            node.renamedTo = "/machines?saved=1"
            assertEquals(Sent.Place("/machines?saved=1"), Places.send(api, "/machines/rename", form))
        }
        assertEquals("/a?b=1", Places.withoutAnswer("/a?answer=x&b=1"))
        assertEquals("/a?b=1&c=2", Places.withoutAnswer("/a?b=1&answer=x&c=2"))
        assertEquals("/a?answers=1", Places.withoutAnswer("/a?answers=1"))
    }

    @Test
    fun `a control node whose pages take no token is an older one, no ended login`() {
        FakeControlNode(old = true).use { node ->
            val api = loggedIn(node)
            assertEquals(Problem.OldControlNode, problem { Places.read(api, "/machines") }.problem)
            assertEquals(2, node.sentToLogin)
            // and where no new token is to be had, as before
            api.renew = null
            assertEquals(Problem.OldControlNode, problem { Places.read(api, "/machines") }.problem)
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
            node.noBackup = "No backup was made: no machine is set up yet."
            assertEquals(Sent.Said("No backup was made: no machine is set up yet.", true), Places.send(api, "/run", listOf("action" to "backup")))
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

    /** kiwi-server 2.454: a new account and its controller's invite, of which only the first was made. */
    @Test
    fun `a reset link is shown though the rest went wrong, and New account is asked for`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            val form = """"place": {"key": "add-controller", "title": "Add controller", "parts": []}, "here": "/controllers/add", "acts": {}"""
            node.answerAs["/controllers/add"] = 200 to "{$form}"
            Places.read(api, "/controllers/add")
            assertEquals("new-account,files", node.saysItCan["/controllers/add"])
            for (status in listOf(200, 409)) {
                node.answerAs["/controllers/invite"] = status to """{$form, "error": "The account carla was created. The store is closed.", "shown_once": [{"title": "Reset link", "code": "https://id.x/ui/reset?token=t"}]}"""
                val sent = Places.send(api, "/controllers/invite", listOf("person" to "+", "new_account" to "carla")) as Sent.Shown
                assertEquals("https://id.x/ui/reset?token=t", sent.once.single().shown.value)
                assertEquals(true to "The account carla was created. The store is closed.", sent.bad to sent.said)
            }
            assertEquals("new-account,files", node.saysItCan["/controllers/invite"])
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

    @Test
    fun `a file is a download by its type, and the network backup by its path from an older control node`() {
        fun act(json: String) = Places.actOf(kotlinx.serialization.json.Json.parseToJsonElement(json))
        assertEquals(Act.Download("/federation/card.yaml"), act("""{"href": "/federation/card.yaml", "type": "download"}"""))
        assertEquals(Act.Download("/backups/network.tar"), act("""{"href": "/backups/network.tar"}"""))
        assertEquals(Act.Open("/backups/papaya"), act("""{"href": "/backups/papaya", "type": "page"}"""))
        assertEquals(Act.Send("/run", listOf("action" to "apply", "host" to "a")), act("""{"post": "/run", "fields": {"action": "apply", "host": "a"}, "type": "job"}"""))
        assertEquals("Close the secret store?", (act("""{"post": "/lock", "confirm": "Close the secret store?", "type": "form"}""") as Act.Send).confirm)
        // never a file of another host
        assertEquals(null, act("""{"href": "data:application/yaml;charset=utf-8,x", "type": "download", "download": "x.yaml"}"""))
    }

    @Test
    fun `a file is saved whole, and a page in its place is none`() {
        FakeControlNode().use { node ->
            val invite = Invite.parse(node.newInvite())
            val key = AgeKey.new()
            val api = Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
            val tar = ByteArray(1024).also { "ustar".toByteArray().copyInto(it, 257) }
            node.networkBackup = "application/x-tar" to tar
            val out = java.io.ByteArrayOutputStream()
            assertEquals(1024L, api.save(Places.NETWORK_BACKUP, out))
            assertTrue(Backups.isTar(out.toByteArray()))
            // why there is none comes as a page, with 200
            node.networkBackup = "text/html; charset=utf-8" to "<html>No network backup was made</html>".toByteArray()
            assertEquals(Problem.Refused, org.junit.Assert.assertThrows(KiwiException::class.java) { api.save(Places.NETWORK_BACKUP, java.io.ByteArrayOutputStream()) }.problem)
            assertEquals(false, Backups.isTar("<html>".toByteArray()))
        }
    }

    @Test
    fun `one short sentence of what was done goes by, the rest stays`() {
        assertEquals(true, Sent.Said("quince is muted.", false).passing)
        assertEquals(false, Sent.Said("quince is off.", true).passing)
        assertEquals(false, Sent.Said("", false).passing)
        assertEquals(false, Sent.Said("a".repeat(121), false).passing)
        assertEquals(false, Sent.Said("one\ntwo", false).passing)
    }
}
