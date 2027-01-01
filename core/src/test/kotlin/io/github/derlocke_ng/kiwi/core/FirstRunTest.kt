package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class FirstRunTest {
    // as kiwi-server's setup.questions gives them, shortened
    private val form = """
        {"found": {}, "code_state": "waiting", "starter": true, "this_machine": {"name": "papaya", "address": "192.168.1.30"},
         "free": {"addresses": ["192.168.1.31"], "names": ["sorbet"]},
         "steps": [
          {"step": "Before you start", "id": "start", "intro": "You need three things.", "notes": ["A master."],
           "questions": [{"id": "domain", "label": "Name ending", "default": "home", "advanced": true},
                         {"id": "store_keys", "label": "Keys of the secret store", "type": "choice", "default": "classic", "advanced": true,
                          "options": [{"value": "classic", "label": "Classic"}, {"value": "combined", "label": "Hybrid"}]}]},
          {"step": "The master", "id": "master", "intro": "Where does it run?",
           "questions": [{"id": "master_where", "label": "Where it runs", "type": "choice", "default": "netcup",
                          "options": [{"value": "netcup", "label": "netcup"}, {"value": "vps", "label": "Another"}, {"value": "later", "label": "Later"}]},
                         {"id": "master_address", "label": "Its address", "required": true, "when": "master_where in netcup,vps,home"},
                         {"id": "provider_server", "label": "Your server there", "type": "lookup", "lookup": "master_where", "when": "master_where == 'netcup'"},
                         {"id": "other_server", "label": "Another", "type": "lookup", "lookup": "backup_where", "when": "exit == 'custom'"},
                         {"id": "exit_peer", "label": "Server public key", "required": true, "when": "exit == 'custom'"}]},
          {"step": "At home", "id": "home", "intro": "This machine is the first.",
           "questions": [{"id": "nodes", "label": "Machines at home", "type": "machines", "default": [],
                          "fields": [{"id": "preset", "label": "What it does", "type": "choice", "default": "cloud"}]}]}]}
    """

    @Test
    fun `the first machine's QR code is read, with its certificate's sum`() {
        val sum = ByteArray(32) { it.toByte() }
        val fp = Base64.getUrlEncoder().withoutPadding().encodeToString(sum)
        val starter = Starter.parse("https://192.168.1.30/#fp=$fp")
        assertEquals("https://192.168.1.30", starter.url)
        assertArrayEquals(sum, starter.pin)
        // typed: no sum, it is compared by eye
        assertEquals("https://kiwi.local", Starter.parse("kiwi.local").url)
        assertNull(Starter.parse("kiwi.local").pin)
        for (bad in listOf("", "https://x/#fp=***", "https://x/#fp=AAAA", "a b")) {
            assertEquals(bad, Problem.NotAStarter, assertThrows(KiwiException::class.java) { Starter.parse(bad) }.problem)
        }
    }

    @Test
    fun `the conditions of the questions hold as kiwi-server's do`() {
        val a = mapOf("master_where" to "netcup", "exit" to "riseup")
        assertTrue(When.holds("", a))
        assertTrue(When.holds("master_where in netcup,vps,home", a))
        assertFalse(When.holds("master_where in vps,home", a))
        assertFalse(When.holds("exit == 'custom'", a))
        assertTrue(When.holds("exit != 'custom'", a))
        assertTrue(When.holds("master_where not in vps", a))
        // not understood: asked
        assertTrue(When.holds("something odd", a))
    }

    @Test
    fun `a network is made from the phone, the phone its first controller`() {
        FakeControlNode().use { node ->
            node.setupForm = form
            // the first machine's own certificate, as its QR code gives it
            val pin = ControlApi(node.url, null).certificateSha256()
            val api = ControlApi(node.url, null, pin = pin)
            val read = FirstRun.read(api)
            assertEquals(listOf("start", "master", "home"), read.steps.map { it.id })
            assertTrue(read.starter)
            assertNull(read.locked)
            val where = read.steps[1].questions
            assertTrue(where[1].asked(mapOf("master_where" to "netcup")))
            assertFalse(where[1].asked(mapOf("master_where" to "later")))
            assertEquals("cloud", read.steps[2].questions[0].fields[0].defaultText)
            // no default: empty, never the word "null" (a required one then waits for its answer)
            assertEquals("", where[1].defaultText)
            assertEquals("netcup", where[0].defaultText)
            // a lookup asks at the hoster its own field names, not always the master's
            assertEquals(listOf("master_where", "backup_where"), where.filter { it.type == "lookup" }.map { it.lookup })

            val key = AgeKey.new()
            val wrong = assertThrows(SetupRefused::class.java) {
                FirstRun.make(api, "0000-0000", mapOf("master_where" to "later"), "a long password", "pixel", key)
            }
            assertEquals("Not this machine's setup code.", wrong.wrong["code"])

            val made = FirstRun.make(api, "abcd-1234", mapOf("master_where" to "later"), "a long password", "pixel", key)
            assertEquals("AGE-SECRET-KEY-1RECOVERYFORTHETEST", made.recoveryKey)
            assertEquals("https://control.kiwi.home", made.controlUrl)
            assertFalse(made.toString().contains("RECOVERY"))
            assertEquals(key.public, node.controllers["pixel"])
            // its token works there at once
            api.token = made.token
            assertEquals(200, api.call("GET", "/api/fleet/revision").status)
            // done: asked again, it says so
            assertEquals(Problem.SetUpAlready, assertThrows(KiwiException::class.java) { FirstRun.read(api) }.problem)
        }
    }

    @Test
    fun `the first machine's apps start as its preset's and go as a list where they are the owner's own`() {
        FakeControlNode().use { node ->
            node.setupForm = """
                {"starter": true, "steps": [{"step": "At home", "id": "home", "questions": [
                  {"id": "this_preset", "label": "What this machine does", "type": "choice", "default": "cloud", "options": [{"value": "cloud", "label": "Files"}, {"value": "minimal", "label": "VPN only"}]},
                  {"id": "this_apps", "label": "Apps", "type": "apps", "preset": "this_preset"}]}],
                 "apps": [{"category": "Productivity", "apps": [{"name": "cloud", "title": "Files (Nextcloud)", "text": "Files"}, {"name": "immich", "title": "Photos (Immich)", "text": "Photos"}]}],
                 "presets": [{"preset": "cloud", "title": "Cloud", "apps": ["cloud"]}, {"preset": "minimal", "title": "Minimal", "apps": []}]}
            """
            val api = ControlApi(node.url, null, pin = ControlApi(node.url, null).certificateSha256())
            val read = FirstRun.read(api)
            assertEquals("apps=1", node.setupAsked)
            assertEquals("this_preset", read.steps[0].questions[1].preset)
            assertEquals(listOf("Files (Nextcloud)", "Photos (Immich)"), read.apps.groups.single().apps.map { it.label })
            assertEquals(listOf("cloud"), read.apps.ticked(null, "cloud"))
            assertEquals(emptyList<String>(), read.apps.ticked(null, "minimal"))
            // the owner's own ticks, none at all too
            assertEquals(listOf("cloud", "immich"), read.apps.ticked("cloud,immich", "cloud"))
            assertEquals(emptyList<String>(), read.apps.ticked("", "cloud"))

            FirstRun.make(api, "abcd-1234", mapOf("this_preset" to "cloud"), "a long password", "pixel", AgeKey.new(), apps = mapOf("this_apps" to listOf("cloud", "immich")))
            val sent = node.setupPosted.single()["answers"] as JsonObject
            assertEquals(JsonPrimitive("cloud"), sent["this_preset"])
            assertEquals(listOf("cloud", "immich"), (sent["this_apps"] as kotlinx.serialization.json.JsonArray).map { (it as JsonPrimitive).content })
        }
    }

    @Test
    fun `the setup code is checked before the questions, where the machine can`() {
        FakeControlNode().use { node ->
            node.setupForm = form
            val api = ControlApi(node.url, null, pin = ControlApi(node.url, null).certificateSha256())
            assertEquals(true, FirstRun.codeOk(api, " abcd-1234 "))
            // (a starter from before 2.459.0 takes nothing but the form on its screen)
            assertEquals(true, FirstRun.codeOk(api, "ABCD 1234"))
            val wrong = assertThrows(SetupRefused::class.java) { FirstRun.codeOk(api, "0000-0000") }
            assertEquals("Not this machine's setup code.", wrong.wrong["code"])
            // an older starter: not known yet, checked as the network is made
            node.setupCodeAsked = false
            assertNull(FirstRun.codeOk(api, "0000-0000"))
            node.setupCodeAsked = true
            FirstRun.make(api, "abcd-1234", emptyMap(), "a long password", "pixel", AgeKey.new())
            assertEquals(Problem.SetUpAlready, assertThrows(KiwiException::class.java) { FirstRun.codeOk(api, "abcd-1234") }.problem)
        }
    }

    @Test
    fun `a setup code goes as the screen shows it, of two groups or three`() {
        for (typed in listOf("abcd-1234", "abcd1234", " ABCD 1234 ", "abcd.1234")) assertEquals("abcd-1234", FirstRun.codeAsShown(typed))
        for (typed in listOf("abcd-efgh-2345", "abcdefgh2345", "Abcd Efgh 2345 ")) assertEquals("abcd-efgh-2345", FirstRun.codeAsShown(typed))
        // anything else is the machine's to refuse
        assertEquals("abcd-123", FirstRun.codeAsShown(" Abcd-123"))
    }

    @Test
    fun `another certificate than the screen's is not talked to`() {
        FakeControlNode().use { node ->
            node.setupForm = form
            val api = ControlApi(node.url, null, pin = ByteArray(32))
            assertThrows(KiwiException::class.java) { FirstRun.read(api) }
        }
    }

    @Test
    fun `a pinned membership logs in at the first machine`() {
        FakeControlNode().use { node ->
            node.setupForm = form
            val pin = ControlApi(node.url, null).certificateSha256()
            val key = AgeKey.new()
            FirstRun.make(ControlApi(node.url, null, pin = pin), "abcd-1234", emptyMap(), "a long password", "pixel", key)
            val me = Membership(node.url, "pixel", "", "", Base64.getUrlEncoder().withoutPadding().encodeToString(pin))
            assertEquals(200, Controller.login(me, key).call("GET", "/api/fleet/revision").status)
        }
    }

    @Test
    fun `a network comes back from its backup, this phone a controller of it`() {
        FakeControlNode().use { node ->
            val api = ControlApi(node.url, null, pin = ControlApi(node.url, null).certificateSha256())
            val backup = NetworkBackup("fleet-20261223.tar", "a tar".toByteArray())
            assertFalse(backup.older)
            node.controllers["pixel"] = "age1thephonebefore"
            fun refused(code: String = "abcd-1234", opens: String = "AGE-SECRET-KEY-1RIGHT", name: String = "pixel-b", key: AgeKey = AgeKey.new()) =
                assertThrows(RestoreRefused::class.java) { FirstRun.restore(api, code, backup, opens, "a long password", name, key) }
            assertEquals("code", refused(code = "0000-0000").reason)
            // five wrong codes: told as at the first run
            assertEquals("code", refused(code = "5555-5555").reason)
            assertEquals("copy-key-wrong", refused(opens = "AGE-SECRET-KEY-1WRONG").reason)
            assertEquals("The network has a controller named pixel already: take another name.", refused(name = "pixel").said)
            node.restoreHybrid = true
            assertEquals("controller-key", refused().reason)
            node.restoreSigned = false
            assertEquals("unsigned-copy", refused().reason)

            // typed with spaces and in small letters, as from paper
            val key = AgeKey.new(true)
            val made = FirstRun.restore(api, " abcd-1234 ", backup, "age-secret-key-1 right\n", "a long password", "pixel-b", key, unsigned = true)
            assertEquals("", made.recoveryKey)
            assertTrue(made.restored)
            assertEquals("pixel-b", made.controller)
            assertEquals("https://control.kiwi.home", made.controlUrl)
            assertEquals(key.public, node.controllers["pixel-b"])
            assertEquals("a tar", node.restores.last()["copy"])
            assertEquals("a long password", node.restores.last()["again"])
            assertEquals(Problem.SetUpAlready, assertThrows(KiwiException::class.java) { FirstRun.restore(api, "abcd-1234", backup, "x", "a long password", "pixel-c", key) }.problem)
        }
    }

    @Test
    fun `an older backup opens with its passphrase as it was typed, and has a new recovery key made`() {
        FakeControlNode().use { node ->
            node.restoreMakes = "AGE-SECRET-KEY-1MADENOW"
            val api = ControlApi(node.url, null, pin = ControlApi(node.url, null).certificateSha256())
            val backup = NetworkBackup("fleet-old.tar.enc", "Salted__12345678and more".toByteArray())
            assertTrue(backup.older)
            assertEquals("AGE-SECRET-KEY-1MADENOW", FirstRun.restore(api, "abcd-1234", backup, "an old passphrase", "a long password", "pixel", AgeKey.new()).recoveryKey)
        }
    }

    private fun pinned(node: FakeControlNode) = Starter(node.url, ControlApi(node.url, null).certificateSha256()).let { it to ControlApi(it.url, null, pin = it.pin) }

    @Test
    fun `a network whose admins have accounts comes back by its recovery key alone`() {
        FakeControlNode().use { node ->
            val (_, api) = pinned(node)
            fun from(password: String) = FirstRun.restoreFrom(api, "abcd-1234", BackupAt.Machine("203.0.113.40", password), "AGE-SECRET-KEY-1RIGHT", "pixel", PhoneKeys())
            // with a network password only, the machine asks for that too
            assertEquals("copy-login-refused", assertThrows(RestoreRefused::class.java) { from("") }.reason)
            node.restoreAccounts = true
            assertEquals("pixel", from("").controller)
            // none typed is none sent: an empty one is a wrong one
            assertFalse("password" in node.fetches.last().second)
        }
    }

    @Test
    fun `a network comes back from another machine of it`() {
        FakeControlNode().use { node ->
            val (_, api) = pinned(node)
            node.controllers["pixel"] = "age1thephonebefore"
            fun from(password: String = "a long password", code: String = "abcd-1234", name: String = "pixel-b", recovery: String = "age-secret-key-1 right\n") =
                FirstRun.restoreFrom(api, code, BackupAt.Machine(" 203.0.113.40:2222 ", password), recovery, name, PhoneKeys())
            fun why(ask: () -> Unit) = assertThrows(RestoreRefused::class.java) { ask() }.reason
            assertEquals("code", why { from(code = "0000-0000") })
            assertEquals("code", why { from(code = "5555-5555") })
            assertEquals("copy-login-refused", why { from(password = "another password") })
            assertEquals("copy-key-wrong", why { from(recovery = "AGE-SECRET-KEY-1WRONG") })
            assertEquals("controller-name", why { from(name = "pixel") })
            assertEquals(Problem.BadName, assertThrows(KiwiException::class.java) { from(name = "Not a name") }.problem)

            val made = from()
            assertEquals("203.0.113.40:2222", node.fetches.last().second.text("machine"))
            assertEquals("AGE-SECRET-KEY-1RIGHT", node.fetches.last().second.text("recovery"))
            // the network keeps its recovery key: none to write down
            assertEquals("", made.recoveryKey)
            assertTrue(made.restored)
            assertEquals("token-fetched", made.token)
            assertEquals("pixel-b", made.controller)
            assertFalse(made.key!!.combined)
            assertEquals(Problem.SetUpAlready, assertThrows(KiwiException::class.java) { from(name = "pixel-c") }.problem)
        }
    }

    @Test
    fun `no secret is sent before a person confirmed the storage's host key`() {
        FakeControlNode().use { node ->
            val (_, api) = pinned(node)
            fun from(fingerprint: String, password: String = "storage") =
                FirstRun.restoreFrom(api, "abcd-1234", BackupAt.Offsite("sftp://u1.storage.example:23/kiwi", "u1", password, "a new password", fingerprint), "AGE-SECRET-KEY-1RIGHT", "pixel", PhoneKeys())
            val ask = assertThrows(RestoreRefused::class.java) { from("") }
            assertEquals("offsite-confirm", ask.reason)
            assertEquals(listOf("SHA256:right (ED25519)", "SHA256:also (RSA)"), ask.fingerprints)
            assertEquals(setOf("code", "url"), node.fetches.single().second.keys)
            assertEquals("offsite-host-key", assertThrows(RestoreRefused::class.java) { from("SHA256:another") }.reason)
            assertEquals("offsite-login", assertThrows(RestoreRefused::class.java) { from("SHA256:right (ED25519)", "wrong") }.reason)
            assertTrue(from(ask.fingerprints.first()).restored)
            assertEquals("a new password", node.fetches.last().second.text("again"))
        }
    }

    @Test
    fun `a WebDAV storage has its certificate, so no host key is asked`() {
        FakeControlNode().use { node ->
            val (_, api) = pinned(node)
            assertTrue(FirstRun.restoreFrom(api, "abcd-1234", BackupAt.Offsite("https://cloud.example/dav/kiwi", "u1", "storage", "a new password"), "AGE-SECRET-KEY-1RIGHT", "pixel", PhoneKeys()).restored)
        }
    }

    @Test
    fun `a restore whose answer is cut off is found again, this phone logged in`() {
        FakeControlNode().use { node ->
            val (starter, api) = pinned(node)
            node.restoreCut = 2
            val keys = PhoneKeys()
            val from = BackupAt.Machine("203.0.113.40", "a long password")
            assertEquals(Problem.NoAnswer, assertThrows(KiwiException::class.java) { FirstRun.restoreFrom(api, "abcd-1234", from, "AGE-SECRET-KEY-1RIGHT", "pixel", keys) }.problem)
            // sent once and no more: a second one would begin a second restore
            assertEquals(1, node.fetches.size)
            // still at work: nothing is said yet
            assertNull(FirstRun.cameBack(api, starter, "pixel", keys))
            assertNull(FirstRun.cameBack(api, starter, "pixel", keys))
            val made = FirstRun.cameBack(api, starter, "pixel", keys)!!
            assertTrue(made.restored)
            assertEquals("pixel", made.controller)
            assertEquals(node.ca.pem, made.ca)
            assertEquals(200, ControlApi(node.url, null, made.token, pin = starter.pin).call("GET", "/api/fleet/revision").status)
        }
    }

    @Test
    fun `a network with post-quantum keys is fetched once, and takes the phone's key of its kind`() {
        for (cut in listOf(false, true)) {
            FakeControlNode().use { node ->
                node.combined = true
                val (starter, api) = pinned(node)
                node.restoreHybrid = true
                if (cut) node.restoreCut = 0
                val keys = PhoneKeys()
                fun ask() = FirstRun.restoreFrom(api, "abcd-1234", BackupAt.Machine("203.0.113.40", "a long password"), "AGE-SECRET-KEY-1RIGHT", "pixel", keys)
                val made = if (cut) {
                    assertThrows(KiwiException::class.java) { ask() }
                    FirstRun.cameBack(api, starter, "pixel", keys)!!
                } else {
                    ask()
                }
                assertEquals(1, node.fetches.size)
                assertEquals(keys.combined.public, node.controllers["pixel"])
                assertEquals(keys.combined.secret, made.key?.secret)
            }
        }
    }

    @Test
    fun `a machine that has another network by then is not this phone's`() {
        FakeControlNode().use { node ->
            val (starter, api) = pinned(node)
            node.setupOpen = false
            assertThrows(KiwiException::class.java) { FirstRun.cameBack(api, starter, "pixel", PhoneKeys()) }
        }
    }

    @Test
    fun `an older starter cannot restore from a phone`() {
        FakeControlNode(old = true).use { node ->
            val api = ControlApi(node.url, null, pin = ControlApi(node.url, null).certificateSha256())
            val e = assertThrows(KiwiException::class.java) { FirstRun.restore(api, "abcd-1234", NetworkBackup("a.tar", ByteArray(9)), "AGE-SECRET-KEY-1", "a long password", "pixel", AgeKey.new()) }
            assertEquals(Problem.OldControlNode, e.problem)
            val f = assertThrows(KiwiException::class.java) { FirstRun.restoreFrom(api, "abcd-1234", BackupAt.Machine("203.0.113.40", "a long password"), "AGE-SECRET-KEY-1", "pixel", PhoneKeys()) }
            assertEquals(Problem.OldControlNode, f.problem)
        }
    }
}
