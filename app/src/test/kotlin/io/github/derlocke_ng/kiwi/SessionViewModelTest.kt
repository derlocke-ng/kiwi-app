package io.github.derlocke_ng.kiwi

import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import io.github.derlocke_ng.kiwi.core.Starter
import io.github.derlocke_ng.kiwi.core.ControlApi
import io.github.derlocke_ng.kiwi.core.BackupAt
import io.github.derlocke_ng.kiwi.core.FakeControlNode
import io.github.derlocke_ng.kiwi.core.FakeVault
import io.github.derlocke_ng.kiwi.core.Lock
import io.github.derlocke_ng.kiwi.core.Phone
import io.github.derlocke_ng.kiwi.core.Problem
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import java.io.File
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread

/** Kiwi's session as the screens use it, against a made-up control node: unlocked, a job, a sign-in, a download. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@ConscryptMode(ConscryptMode.Mode.OFF)
class SessionViewModelTest {
    private val app: KiwiApplication = ApplicationProvider.getApplicationContext()

    /** Whether Kiwi is on the screen is one for the whole process: the next test's background looks run only where it is not. */
    @After
    fun putAway() {
        io.github.derlocke_ng.kiwi.unlock.Watcher.inFront = false
    }

    /** Waits for what goes on beside the screen's thread; the waits Kiwi makes itself pass at once. */
    private fun until(what: String, there: () -> Boolean) {
        val end = System.currentTimeMillis() + 20_000
        while (!there()) {
            check(System.currentTimeMillis() < end) { "waited too long: $what" }
            shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
            Thread.sleep(5)
        }
    }

    /** A phone that joined [node], started anew: it stands on its lock screen. */
    private fun locked(node: FakeControlNode, vault: FakeVault = FakeVault()): SessionViewModel {
        Phone(File(app.filesDir, "controller.json"), vault).join(node.newInvite(), "pixel")
        return SessionViewModel(app, SavedStateHandle(), vault).also { model -> until("the lock screen") { model.session is Session.Locked } }
    }

    private fun open(node: FakeControlNode): SessionViewModel = locked(node).also { model ->
        model.unlock(Lock.ScreenLock, afterAsking = true)
        until("the login") { model.session is Session.In }
    }

    @Test
    fun `the lock is asked first, and opens into the network`() {
        FakeControlNode().use { node ->
            val vault = FakeVault()
            val model = locked(node, vault)
            // asked every time: a yes from a moment ago, the phone just unlocked, opens nothing by itself
            model.unlock(Lock.ScreenLock)
            until("Android's question") { (model.session as? Session.Locked)?.ask == Lock.ScreenLock }
            model.unlock(Lock.ScreenLock, afterAsking = true)
            until("the login") { model.session is Session.In }
            model.lock()
            assertTrue(model.session is Session.Locked)
        }
    }

    /** Kiwi before any network, at the first machine [node] whose QR code it scanned. */
    private fun atFirstMachine(node: FakeControlNode): SessionViewModel {
        node.setupForm = javaClass.getResource("/setup/steps.json")!!.readText()
        val model = SessionViewModel(app, SavedStateHandle(), FakeVault())
        model.firstRunAt(Starter(node.url, ControlApi(node.url, null).certificateSha256()).code())
        until("the first machine") { model.firstRun.form != null && !model.firstRun.busy }
        return model
    }

    @Test
    fun `a network fetched from its offsite storage asks for the host key first, and the phone is in`() {
        FakeControlNode().use { node ->
            val model = atFirstMachine(node)
            fun restore(hostKey: String) =
                model.firstRunRestoreFrom("abcd-1234", BackupAt.Offsite("sftp://u1.storage.example/kiwi", "u1", "storage", "a new password", hostKey), "AGE-SECRET-KEY-1RIGHT", "pixel")
            restore("")
            until("the host key") { model.firstRun.hostKeys.isNotEmpty() && !model.firstRun.busy }
            assertTrue(model.firstRun.wrong.isEmpty())
            restore("SHA256:another")
            until("the refusal") { "offsite-host-key" in model.firstRun.wrong }
            assertTrue(model.firstRun.hostKeys.isEmpty())
            restore("SHA256:right (ED25519)")
            until("the login") { model.session is Session.In }
        }
    }

    @Test
    fun `a restore whose connection breaks is asked for until the network is back`() {
        FakeControlNode().use { node ->
            node.restoreCut = 2
            val model = atFirstMachine(node)
            model.firstRunRestoreFrom("abcd-1234", BackupAt.Machine("203.0.113.40", "a long password"), "AGE-SECRET-KEY-1RIGHT", "pixel")
            until("the question") { model.firstRun.asking }
            until("the login") { model.session is Session.In }
            assertEquals(1, node.fetches.size)
        }
    }

    @Test
    fun `wrong PINs are counted and told, and the right one opens`() {
        FakeControlNode().use { node ->
            val vault = FakeVault()
            Phone(File(app.filesDir, "controller.json"), vault).join(node.newInvite(), "pixel", "428913")
            val model = SessionViewModel(app, SavedStateHandle(), vault)
            until("the lock screen") { model.session is Session.Locked }
            fun problem() = (model.session as? Session.Locked)?.takeIf { !it.busy }?.problem
            model.unlock(Lock.Password, "111111")
            until("the refusal") { problem() == Problem.WrongPassword }
            model.unlock(Lock.Password, "428913")
            until("the login") { model.session is Session.In }
            assertEquals(setOf(Lock.Password), (model.session as Session.In).locks)
        }
    }

    /** It joined by no invite, so it kept no id of the store: until 31 Dec 2026 its tap ended in "The secret store did not open." */
    @Test
    fun `a phone that made or restored its network opens the closed store with one tap`() {
        FakeControlNode().use { node ->
            val vault = FakeVault()
            val phone = Phone(File(app.filesDir, "controller.json"), vault)
            val (me, key) = phone.join(node.newInvite(), "pixel")
            phone.keep(me.copy(store = ""), key)
            node.storeLocked = true
            node.tapFor = key.public
            val model = SessionViewModel(app, SavedStateHandle(), vault).also { m -> until("the lock screen") { m.session is Session.Locked } }
            model.unlock(Lock.ScreenLock, afterAsking = true)
            until("the closed store") { model.storeClosed && model.storeWay == io.github.derlocke_ng.kiwi.core.StoreTap.Way.Key }
            model.askStore(true)
            until("the store open") { !model.storeClosed && !model.storeOpening }
            assertEquals(1, node.tapSent.size)
            assertEquals(FakeControlNode.STORE, phone.membership()!!.store)
        }
    }

    @Test
    fun `the lock screen says whose the phone is, by the last login`() {
        FakeControlNode().use { node ->
            node.me = """{"role": "admin", "may": [], "name": "pixel", "person": "mira", "login": {"by": "controller", "name": "mira", "emergency": false}}"""
            val model = open(node)
            until("whose it is") { model.whose == "mira" }
            model.lock()
            node.me = """{"role": "admin", "may": [], "name": "pixel", "person": "omar", "login": {"by": "controller", "name": "omar", "emergency": false}}"""
            model.unlock(Lock.ScreenLock, afterAsking = true)
            until("whose it is now") { model.whose == "omar" }
        }
    }

    @Test
    fun `a copied password leaves the clipboard as Kiwi locks, whatever else was copied stays`() {
        FakeControlNode().use { node ->
            val model = open(node)
            val clipboard = app.getSystemService(android.content.ClipboardManager::class.java)
            io.github.derlocke_ng.kiwi.ui.copy(app, "papaya", "papaya.home", secret = false)
            model.lock()
            assertEquals("papaya.home", clipboard.primaryClip?.getItemAt(0)?.text)
            model.unlock(Lock.ScreenLock, afterAsking = true)
            until("the login") { model.session is Session.In }
            io.github.derlocke_ng.kiwi.ui.copy(app, "papaya", "a password")
            model.lock()
            assertTrue(clipboard.primaryClip?.getItemAt(0)?.text.isNullOrEmpty())
            // another app's, after a password of Kiwi's: never Kiwi's to take
            model.unlock(Lock.ScreenLock, afterAsking = true)
            until("the login") { model.session is Session.In }
            io.github.derlocke_ng.kiwi.ui.copy(app, "papaya", "a password")
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("notes", "milk, bread"))
            model.lock()
            assertEquals("milk, bread", clipboard.primaryClip?.getItemAt(0)?.text)
        }
    }

    /** The first machine has a new certificate: compared by whoever opened the lock, and by nobody who finds the phone later. */
    @Test
    fun `a first machine's new certificate is compared only right after an unlock`() {
        FakeControlNode().use { node ->
            val vault = FakeVault()
            val phone = Phone(File(app.filesDir, "controller.json"), vault)
            val (me, key) = phone.join(node.newInvite(), "pixel")
            val another = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32))
            phone.keep(me.copy(pin = another), key)
            val model = SessionViewModel(app, SavedStateHandle(), vault).also { m -> until("the lock screen") { m.session is Session.Locked } }
            fun problem() = (model.session as? Session.Locked)?.takeIf { !it.busy }?.problem
            fun opened() { model.unlock(Lock.ScreenLock, afterAsking = true); until("the certificate") { problem() == Problem.NotTrusted } }
            // nobody opened it yet: nothing to compare
            model.repinLook()
            assertNull(model.repin)
            opened()
            model.repinLook()
            until("its sum") { model.repin != null }
            model.foreground(false)
            assertNull(model.repin)
            assertNull(problem())
            model.repinSame(true)
            assertEquals(another, phone.membership()!!.pin)
            // and right after an unlock it is, and holds
            opened()
            model.repinLook()
            until("its sum") { model.repin != null }
            model.repinSame(true)
            until("the new one kept") { phone.membership()!!.pin != another }
        }
    }

    /** It restarted: silent as Kiwi opens, then there with a certificate made anew. Kiwi stood on "does not answer" until 31 Dec 2026. */
    @Test
    fun `a first machine that comes back with a new certificate is compared again`() {
        FakeControlNode().use { node ->
            val vault = FakeVault()
            val phone = Phone(File(app.filesDir, "controller.json"), vault)
            val (me, key) = phone.join(node.newInvite(), "pixel")
            val port = java.net.ServerSocket(0).use { it.localPort }
            val real = java.net.URI(node.url)
            phone.keep(me.copy(url = "https://${real.host}:$port", pin = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32))), key)
            io.github.derlocke_ng.kiwi.unlock.KitStore(app.filesDir).write(io.github.derlocke_ng.kiwi.core.KeptKit(ByteArray(3), "sum", key.public), listOf("papaya"))
            val model = SessionViewModel(app, SavedStateHandle(), vault).also { m -> until("the lock screen") { m.session is Session.Locked } }
            model.foreground(true)
            model.unlock(Lock.ScreenLock, afterAsking = true)
            until("the machines this phone opens") { (model.session as? Session.Away)?.busy == false }
            // it answers from now on: whatever comes in at its port goes to the machine, its certificate untouched
            java.net.ServerSocket(port).use { door ->
                thread(isDaemon = true) {
                    runCatching {
                        while (true) {
                            val from = door.accept()
                            val to = java.net.Socket(real.host, real.port)
                            for ((a, b) in listOf(from to to, to to from)) thread(isDaemon = true) { runCatching { a.getInputStream().copyTo(b.getOutputStream()) }; runCatching { b.close() } }
                        }
                    }
                }
                until("the certificate") { (model.session as? Session.Locked)?.problem == Problem.NotTrusted }
                model.repinLook()
                until("its sum") { model.repin != null }
            }
        }
    }

    /** A phone whose key went ("Join as controller again"): the network is known, its person logs in. */
    private fun left(node: FakeControlNode): SessionViewModel = open(node).also { model ->
        model.forget()
        until("the start") { model.session is Session.Out && model.known != null }
        model.loginOffer()
        assertEquals(io.github.derlocke_ng.kiwi.ui.LoginStep.Start, model.loginJoin!!.step)
    }

    @Test
    fun `a phone joins again by its person's login, without a code`() {
        FakeControlNode().use { node ->
            node.loginJoins = true
            val model = left(node)
            model.loginAsk("pixel-9", null)
            until("the login page") { model.loginJoin?.step == io.github.derlocke_ng.kiwi.ui.LoginStep.Page }
            assertTrue(model.loginJoin!!.page.startsWith("${node.url}/join/"))
            // nothing is kept before the phone is in
            assertFalse(File(app.filesDir, "controller.json").exists())
            node.loginJoinStands = """{"state": "yes", "by": ["thinkpad", "recovery"]}"""
            until("who can say yes") { model.loginJoin?.step == io.github.derlocke_ng.kiwi.ui.LoginStep.Waits }
            assertEquals(listOf("thinkpad"), model.loginJoin!!.by)
            // the recovery key is typed: a look at the control node takes it from nobody's fingers
            model.loginRecovery(true)
            model.loginRecoveryKey("AGE-SECRET-KEY-1NOPE")
            until("the refusal") { model.loginJoin?.said != null && !model.loginJoin!!.busy }
            assertEquals(io.github.derlocke_ng.kiwi.ui.LoginStep.Recovery, model.loginJoin!!.step)
            node.loginJoinIn()
            until("the login") { model.session is Session.In }
            assertEquals("pixel-9", (model.session as Session.In).membership.name)
            assertNull(model.loginJoin)
            assertNull(model.known)
        }
    }

    @Test
    fun `a phone that uses a network comes to manage it by its person's login`() {
        FakeControlNode().use { node ->
            node.loginJoins = true
            node.registry = """{"kind": "kiwi-registry", "network": "Kiwi", "domain": "papaya.home", "status": "${node.url}/", "control": "${node.url}/", "services": []}"""
            io.github.derlocke_ng.kiwi.core.Visitor(File(app.filesDir, "network.json")).keep(io.github.derlocke_ng.kiwi.core.Visit(node.url, node.ca.pem))
            val model = SessionViewModel(app, SavedStateHandle(), FakeVault())
            until("the network used") { model.session is Session.Visiting }
            model.readRegistry()
            until("its registry") { model.offered.value != null }
            model.loginFromVisit()
            assertEquals(io.github.derlocke_ng.kiwi.ui.LoginStep.Start, model.loginJoin?.step)
            // back: it uses the network as before, and nothing was sent
            model.loginLeave()
            assertTrue(model.loginJoin == null && model.known == null && model.session is Session.Visiting)
            model.loginFromVisit()
            model.loginAsk("pixel-9", null)
            until("the login page") { model.loginJoin?.step == io.github.derlocke_ng.kiwi.ui.LoginStep.Page }
            node.loginJoinIn()
            until("the login") { model.session is Session.In }
            assertFalse(File(app.filesDir, "network.json").exists())
        }
    }

    @Test
    fun `the phone from before stays until its person says otherwise`() {
        FakeControlNode().use { node ->
            node.loginJoins = true
            val model = left(node)
            model.loginAsk("pixel-9", null)
            until("the login page") { model.loginJoin?.step == io.github.derlocke_ng.kiwi.ui.LoginStep.Page }
            node.loginJoinInAs("pixel-9-2", "pixel-9")
            until("the login") { model.session is Session.In }
            // logged in and kept under the name it was given
            assertEquals("pixel-9-2", (model.session as Session.In).membership.name)
            assertTrue("pixel-9-2" in File(app.filesDir, "controller.json").readText())
            assertEquals("pixel-9", model.oldPhone?.name)
            model.oldPhoneAnswered(false)
            assertNull(model.oldPhone)
        }
    }

    /** Logged in beside the same person's older phone, its removal said yes to and [answer]ed (null: it goes): what is said then. */
    private fun oldPhoneSays(answer: String?, shown: String) = FakeControlNode().use { node ->
        node.loginJoins = true
        val model = left(node)
        model.loginAsk("pixel-9", null)
        until("the login page") { model.loginJoin?.step == io.github.derlocke_ng.kiwi.ui.LoginStep.Page }
        node.loginJoinInAs("pixel-9-2", "pixel-9")
        until("the question") { model.oldPhone != null }
        node.controllers["pixel-9"] = io.github.derlocke_ng.kiwi.core.AgeKey.new().public
        node.removeRefused = answer
        model.oldPhoneAnswered(true)
        until("its end") { model.notice?.id == shown }
        assertEquals(answer != null, "pixel-9" in node.controllers)
        assertTrue(model.session is Session.In)
    }

    @Test
    fun `the phone from before goes by its person's word`() = oldPhoneSays(null, "pixel-9")

    @Test
    fun `the looks of a closed Kiwi begin with a login, and need no answer of the control node`() {
        val jobs = app.getSystemService(android.app.job.JobScheduler::class.java)
        val looks = { jobs.allPendingJobs.any { it.isPeriodic && it.intervalMillis == 15 * 60_000L } }
        assertTrue(jobs.allPendingJobs.isEmpty())
        val node = FakeControlNode()
        val model = open(node)
        until("the looks") { looks() }
        // it falls silent, and the looks are gone (Android dropped them): the next reading begins them, whatever becomes of it
        node.close()
        jobs.cancelAll()
        until("the looks again") { model.refresh(); looks() }
    }

    @Test
    fun `the watch token is asked for with the first reading`() = FakeControlNode().use { node ->
        open(node)
        until("the token asked for") { "POST /api/watch" in node.requests }
    }

    /** Logged in, and asked about pixel-9, which stands on the control node. */
    private fun oldPhoneAsked(node: FakeControlNode): SessionViewModel {
        node.loginJoins = true
        val model = left(node)
        model.loginAsk("pixel-9", null)
        until("the login page") { model.loginJoin?.step == io.github.derlocke_ng.kiwi.ui.LoginStep.Page }
        node.loginJoinInAs("pixel-9-2", "pixel-9")
        until("the question") { model.oldPhone != null }
        node.controllers["pixel-9"] = io.github.derlocke_ng.kiwi.core.AgeKey.new().public
        return model
    }

    @Test
    fun `a lost answer to the removal is looked after, never sent again and never called a no`() {
        for ((done, shown) in listOf(true to "pixel-9", false to "Not known whether pixel-9 was removed. Look under Controllers.")) FakeControlNode().use { node ->
            val model = oldPhoneAsked(node)
            node.removeLost = done
            model.oldPhoneAnswered(true)
            until("its end") { model.notice?.id == shown }
            assertEquals(1, node.requests.count { it == "DELETE /api/controllers/pixel-9" })
        }
    }

    @Test
    fun `a removal that is only half done stands until it is closed, and no line says that it is gone`() = FakeControlNode().use { node ->
        val model = oldPhoneAsked(node)
        node.removeWarning = "Its key is still in node1's boot system."
        model.oldPhoneAnswered(true)
        until("what is left") { model.oldPhoneLeft != null }
        assertEquals("pixel-9" to "Its key is still in node1's boot system.", model.oldPhoneLeft)
        assertTrue(model.notice?.id != "pixel-9")
        model.oldPhoneLeftClosed()
        assertNull(model.oldPhoneLeft)
        // under Controllers it stays said when the list is read again
        node.controllers["laptop-7"] = io.github.derlocke_ng.kiwi.core.AgeKey.new().public
        until("Controllers free") { !model.controllers.loading }
        model.removeController("laptop-7")
        until("the removal") { model.controllerRemoved == "laptop-7" && !model.controllers.loading }
        model.readControllers()
        until("read again") { !model.controllers.loading }
        assertEquals("laptop-7" to "Its key is still in node1's boot system.", model.controllerRemoved to model.controllerWarning)
        // a newer control node says itself what is left, and when nothing is
        node.keysLeft = """[{"controller": "laptop-7", "machines": ["node1"]}]"""
        model.readControllers()
        until("its word") { model.controllers.value?.left?.map { it.name } == listOf("laptop-7") }
        assertEquals(null to null, model.controllerRemoved to model.controllerWarning)
        node.keysLeft = "[]"
        until("free") { !model.controllers.loading }
        model.readControllers()
        until("all out") { model.controllers.value?.left?.isEmpty() == true }
    }

    @Test
    fun `this phone itself is never asked about`() = FakeControlNode().use { node ->
        node.loginJoins = true
        val model = left(node)
        model.loginAsk("pixel-9", null)
        until("the login page") { model.loginJoin?.step == io.github.derlocke_ng.kiwi.ui.LoginStep.Page }
        node.loginJoinInAs("pixel-9", "pixel-9")
        until("the login") { model.session is Session.In }
        assertNull(model.oldPhone)
    }

    @Test
    fun `where only an admin may remove the phone from before, that is said`() =
        oldPhoneSays("""{"error": "role", "needs": "admin"}""", "pixel-9 was not removed. An admin can do it.")

    @Test
    fun `the control node's own reason for keeping the phone from before is said`() =
        oldPhoneSays("""{"error": "pixel-9 joined with an invite."}""", "pixel-9 joined with an invite.")

    @Test
    fun `a control node without logins for phones leads to the invite, as today`() {
        FakeControlNode().use { node ->
            val model = left(node)
            model.loginAsk("pixel-9", null)
            until("the invite's screen") { model.loginJoin == null }
            assertNull(model.known)
            val out = model.session as Session.Out
            assertNull(out.problem)
            // and it joins there as it always did
            model.join(node.newInvite(), "pixel-9", null)
            until("the login") { model.session is Session.In }
        }
    }

    @Test
    fun `a login that is given up or refused leaves nothing behind, and says why`() {
        FakeControlNode().use { node ->
            node.loginJoins = true
            val model = left(node)
            model.loginAsk("pixel-9", null)
            until("the login page") { model.loginJoin?.step == io.github.derlocke_ng.kiwi.ui.LoginStep.Page }
            model.loginCancel()
            until("the request ended") { node.held.isEmpty() && model.loginJoin?.busy == false }
            assertEquals(io.github.derlocke_ng.kiwi.ui.LoginStep.Start, model.loginJoin!!.step)
            model.loginAsk("pixel-9", null)
            until("the login page") { model.loginJoin?.step == io.github.derlocke_ng.kiwi.ui.LoginStep.Page }
            node.loginJoinStands = """{"state": "refused", "reason": "no-role"}"""
            until("the refusal") { model.loginJoin?.refused == io.github.derlocke_ng.kiwi.ui.LoginRefused.NoRole }
            assertFalse(File(app.filesDir, "controller.json").exists())
        }
    }

    @Test
    fun `cancelled a moment after it was let in, the phone is in and says so`() {
        FakeControlNode().use { node ->
            node.loginJoins = true
            val model = left(node)
            model.loginAsk("pixel-9", null)
            until("the login page") { model.loginJoin?.step == io.github.derlocke_ng.kiwi.ui.LoginStep.Page }
            node.loginJoinIn()
            model.loginCancel()
            until("the login") { model.session is Session.In }
            assertEquals("pixel-9", (model.session as Session.In).membership.name)
            assertTrue(File(app.filesDir, "controller.json").exists())
        }
    }

    @Test
    fun `Kiwi closed in the middle of a login does not stand in its own way`() {
        FakeControlNode().use { node ->
            node.loginJoins = true
            node.loginJoinOne = true
            left(node).let { model ->
                model.loginAsk("pixel-9", null)
                until("the login page") { model.loginJoin?.step == io.github.derlocke_ng.kiwi.ui.LoginStep.Page }
            }
            // another Kiwi: it knows nothing of the first one's request but its ID
            val model = left(node)
            model.loginAsk("pixel-9", null)
            until("the login page again") { model.loginJoin?.step == io.github.derlocke_ng.kiwi.ui.LoginStep.Page }
        }
    }

    @Test
    fun `the machines took a change is said at the end of one that was shown, and never else`() {
        FakeControlNode().use { node ->
            node.applyingBar = "null"
            val model = open(node)
            until("the look at it") { "GET /api/applying" in node.requests }
            repeat(20) { shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100)); Thread.sleep(5) }
            assertTrue("${model.notice}", model.notice?.id != "The machines took the change")
            node.applyingBar = """{"level": "run", "title": "2 machines fetch it", "job": ""}"""
            model.refresh()
            until("the bar") { model.applying != null }
            node.applyingBar = "null"
            until("its end") { model.notice?.id == "The machines took the change" }
        }
    }

    @Test
    fun `a login that lost its thread is begun again`() {
        for (yes in listOf("https://id.papaya.home/ui/login", "https://id.papaya.home/ui/login/", "https://id.papaya.home/ui/apps")) assertTrue(yes, io.github.derlocke_ng.kiwi.ui.lostThread(yes))
        // the way of every login, and a page that is not the accounts'
        for (no in listOf("https://id.papaya.home/ui/oauth2?client_id=x", "https://id.papaya.home/ui/login/begin", "https://id.papaya.home/ui/login/totp", "https://control.papaya.home/ui/login", "https://control.papaya.home/join/abc")) {
            assertFalse(no, io.github.derlocke_ng.kiwi.ui.lostThread(no))
        }
    }

    @Test
    fun `the login goes over the network's own two names only`() {
        val ours = io.github.derlocke_ng.kiwi.ui.loginNames("https://control.papaya.home/join/abc")
        for (host in listOf("control.papaya.home", "id.papaya.home", "ID.papaya.home.")) assertTrue(host, ours(host))
        for (host in listOf("papaya.home", "cloud.papaya.home", "id.papaya.home.evil.example", "id.evil.example", "")) assertFalse(host, ours(host))
    }

    /** At once is at once: the login that was on its way opens nothing on a phone whose screen went off. */
    @Test
    fun `locked while it is being opened, Kiwi stays locked`() {
        FakeControlNode().use { node ->
            val model = locked(node)
            model.unlock(Lock.ScreenLock, afterAsking = true)
            assertEquals(true, (model.session as Session.Locked).busy)
            model.lock(Session.Why.Idle)
            assertEquals(false, (model.session as Session.Locked).busy)
            val end = System.currentTimeMillis() + 2_000
            while (System.currentTimeMillis() < end) {
                shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
                Thread.sleep(20)
                assertTrue(model.session is Session.Locked)
            }
            model.unlock(Lock.ScreenLock, afterAsking = true)
            until("the login") { model.session is Session.In }
        }
    }

    @Test
    fun `the lock is changed to a password with a fingerprint beside it, and back`() {
        FakeControlNode().use { node ->
            android.provider.Settings.Global.putInt(app.contentResolver, android.provider.Settings.Global.BOOT_COUNT, 3)
            val model = open(node)
            fun locks() = (model.session as Session.In).takeIf { !it.busy }?.locks
            model.setLock(Lock.Password, true, "428913")
            until("the password") { locks() == setOf(Lock.Password) }
            model.setLock(Lock.Biometric, true)
            until("the fingerprint") { locks() == setOf(Lock.Password, Lock.Biometric) }
            model.lock()
            // (what the lock screen does as it comes up)
            kotlinx.coroutines.runBlocking { model.lookAtLock() }
            assertEquals(Phone.Finger.Now, model.lockSeen.finger)
            model.unlock(Lock.Biometric)
            until("the finger") { (model.session as? Session.Locked)?.ask == Lock.Biometric }
            model.unlock(Lock.Biometric, afterAsking = true)
            until("the login") { model.session is Session.In }
            model.setLock(Lock.ScreenLock, true)
            until("the screen lock alone") { locks() == setOf(Lock.ScreenLock) }
        }
    }

    @Test
    fun `a job goes out as it was asked, and one refused says why and lets the next one go`() {
        FakeControlNode().use { node ->
            val model = open(node)
            var id = ""
            model.run("status", listOf("papaya")) { id = it }
            until("the job") { id.isNotEmpty() && !model.starting }
            assertEquals("status" to listOf("papaya"), node.jobs.getValue(id).run { action to hosts })
            assertNull(model.startProblem)

            model.run("no-such-action", listOf("papaya")) { id = "started" }
            until("the refusal") { model.startProblem != null && !model.starting }
            assertEquals(Problem.JobRefused, model.startProblem?.first)
            assertTrue(id != "started")
            model.startProblemSeen()
            model.run("status", emptyList()) { id = "next" }
            until("the next job") { id == "next" }
        }
    }

    @Test
    fun `an install refused for an old question starts nothing, and the new question is there`() {
        FakeControlNode().use { node ->
            fun card(mark: String, disk: String) = """{"steps": [{"machine": "crumble", "role": "master", "phase": "build", "title": "", "text": "", "actions": [
                {"label": "Install at netcup", "confirm": "ERASES $disk.", "job": {"action": "setup", "hosts": ["crumble"], "again": true, "confirmed": "$mark"}}]}]}"""
            node.steps = card("old", "vda")
            node.installNow = "old"
            val model = open(node)
            until("the steps") { model.steps.isNotEmpty() }
            val asked = model.steps.single().actions.single()
            node.steps = card("new", "vda, vdb")
            node.installNow = "new"
            var started = false
            model.runStep(asked, "") { started = true }
            until("the refusal and the new question") { model.startProblem != null && model.steps.single().actions.single().confirm == "ERASES vda, vdb." }
            assertTrue(!started && node.jobs.values.none { it.action == "setup" })
            // answered anew
            model.runStep(model.steps.single().actions.single(), "") { started = true }
            until("the install") { started }
            assertEquals(1, node.jobs.values.count { it.action == "setup" })
        }
    }

    @Test
    fun `a sign-in at the hosting provider waits for its person`() {
        FakeControlNode().use { node ->
            val model = open(node)
            node.hosterWaits = 4
            var page = ""
            model.machineHosterLogin("netcup") { page = it }
            until("the servers") { model.machineHoster?.state == "listed" }
            assertTrue(page.startsWith("https://"))
            assertEquals("h1", model.machineHoster?.handle)
            assertNull(model.machineProblem)
        }
    }

    @Test
    fun `a download that a lock ends is said as stopped, not left running`() {
        FakeControlNode().use { node ->
            node.media = ByteArray(6 shl 20) { it.toByte() }
            node.mediaHeld = CountDownLatch(1)
            val model = open(node)
            model.fetchMedia("papaya")
            until("half of it") { (model.mediaFetch?.done ?: 0) > 0 }
            assertEquals("running", model.mediaFetch?.state)
            model.lock()
            node.mediaHeld?.countDown()
            until("its end") { model.mediaFetch?.state != "running" }
            assertEquals("stopped", model.mediaFetch?.state)
            // and it can be put away
            model.mediaFetchSeen()
            assertNull(model.mediaFetch)
        }
    }

    /** A locked phone that joined at `control.kiwi.test`; the control node has the name `control.test` only by now (the owner's phone, 30 Dec 2026). */
    private fun renamed(names: (String) -> Array<java.net.InetAddress>, block: (new: FakeControlNode, model: SessionViewModel, phone: Phone) -> Unit) {
        val ca = io.github.derlocke_ng.kiwi.core.TestCa()
        SessionViewModel.names = names
        try {
            FakeControlNode(ca, tls = ca.serverContext("control.test")).use { new ->
                FakeControlNode(ca).use { first ->
                    val vault = FakeVault()
                    val phone = Phone(File(app.filesDir, "controller.json"), vault)
                    val (me, key) = phone.join(first.newInvite(), "pixel")
                    phone.moved(me.copy(url = "https://control.kiwi.test:${new.port}"))
                    new.controllers["pixel"] = key.public
                    val model = SessionViewModel(app, SavedStateHandle(), vault).also { m -> until("the lock screen") { m.session is Session.Locked } }
                    block(new, model, phone)
                }
            }
        } finally {
            SessionViewModel.names = java.net.InetAddress::getAllByName
        }
    }

    private val here = java.net.InetAddress.getByName("127.0.0.1")

    @Test
    fun `the page got another name while the phone was off, and unlocking it is all a person does`() =
        renamed({ if (it == "control.test") arrayOf(here) else throw java.net.UnknownHostException(it) }) { new, model, phone ->
            model.unlock(Lock.ScreenLock, afterAsking = true)
            until("the login") { model.session is Session.In }
            assertEquals("https://control.test:${new.port}", (model.session as Session.In).membership.url)
            assertEquals("https://control.test:${new.port}", phone.membership()!!.url)
        }

    @Test
    fun `an address that leads to another machine of the network is said as not known any more`() =
        // (its former name still leads to the control node, whose certificate has it no longer; the new one is found by nobody)
        renamed({ if (it == "control.kiwi.test") arrayOf(here) else throw java.net.UnknownHostException(it) }) { _, model, phone ->
            model.unlock(Lock.ScreenLock, afterAsking = true)
            until("the login's end") { (model.session as? Session.Locked)?.let { !it.busy && it.problem != null } == true }
            assertEquals(Problem.AddressGone, (model.session as Session.Locked).problem)
            assertTrue(phone.membership()!!.url.startsWith("https://control.kiwi.test:"))
        }

    @Test
    fun `an address typed by hand is taken where this network's control node answers, and nowhere else`() {
        // the former name leads to a certificate that has it no longer; the new one no phone could guess
        val names: (String) -> Array<java.net.InetAddress> = { if (it == "control.kiwi.test" || it == "control.test") arrayOf(here) else throw java.net.UnknownHostException(it) }
        renamed({ if (it == "control.test" && !typedNow) throw java.net.UnknownHostException(it) else names(it) }) { new, model, phone ->
            model.unlock(Lock.ScreenLock, afterAsking = true)
            until("the login's end") { (model.session as? Session.Locked)?.let { !it.busy && it.problem == Problem.AddressGone } == true }
            model.askAddress(true)
            typedNow = true
            for (wrong in listOf("not an address", "page.other.test:${new.port}")) {
                model.takeAddress(wrong)
                until("its refusal") { model.addressAsked?.let { it.wrong && !it.busy } == true }
            }
            assertTrue(phone.membership()!!.url.startsWith("https://control.kiwi.test:"))
            model.takeAddress(" https://Control.test:${new.port}/login ")
            until("its taking") { model.addressAsked == null }
            assertEquals("https://control.test:${new.port}", phone.membership()!!.url)
            assertTrue("still locked", model.session is Session.Locked)
            model.unlock(Lock.ScreenLock, afterAsking = true)
            until("the login") { model.session is Session.In }
        }
    }

    @Volatile
    private var typedNow = false

    private val debian = io.github.derlocke_ng.kiwi.core.AddWay("debian", "It runs Debian already", "", emptyList(), "debian")
    private val lime = mapOf("name" to "lime", "address" to "192.168.1.34", "login" to "root", "password" to "a long password")

    /** Kiwi with the Add a machine form read, as the screen does first. */
    private fun withForm(node: FakeControlNode, asks: Boolean = true): SessionViewModel {
        node.addForm = """{"kinds": [], "providers": []${if (asks) ", \"fingerprint\": true" else ""}}"""
        return open(node).also { model ->
            model.readMachineForm()
            until("the form") { model.machineForm.value?.asksKey == asks }
        }
    }

    private fun sent(body: kotlinx.serialization.json.JsonObject, key: String) = (body[key] as? kotlinx.serialization.json.JsonPrimitive)?.content

    @Test
    fun `a running machine's host key is compared before its password is sent, and asked again where it changed`() {
        FakeControlNode().use { node ->
            val (first, second) = ("SHA256:" + "A".repeat(43) + " (ED25519)") to ("SHA256:" + "B".repeat(43) + " (ED25519)")
            node.shownKeys = listOf(first)
            val model = withForm(node)
            model.addMachine("home", debian, lime, emptyMap())
            until("the question") { model.machineKey != null }
            assertFalse(model.adding)
            assertNull(model.machineAdded)
            assertNull(sent(node.addedBodies.last(), "fingerprint"))
            // another key between the look and the yes: asked anew, never repeated by itself
            node.shownKeys = listOf(second)
            node.keyWhy = "It shows another key now. "
            model.machineKeyIs(first.substringBefore(' '))
            until("the second question") { model.machineKey?.why == "It shows another key now." }
            assertEquals(2, node.addedBodies.size)
            model.machineKeyIs(second.substringBefore(' '))
            until("the machine") { model.machineAdded?.name == "lime" }
            assertEquals(second.substringBefore(' ') to "a long password", sent(node.addedBodies.last(), "fingerprint") to sent(node.addedBodies.last(), "password"))
            assertNull(model.machineKey)
        }
    }

    @Test
    fun `a no to the host key sends nothing, nor does a yes after the screen was left`() {
        FakeControlNode().use { node ->
            node.shownKeys = listOf("SHA256:" + "A".repeat(43) + " (ED25519)")
            val model = withForm(node)
            model.addMachine("board", debian, lime, emptyMap())
            until("the question") { model.machineKey != null }
            model.machineKeyNot()
            model.machineKeyIs("SHA256:" + "A".repeat(43))
            model.addMachine("board", debian, lime, emptyMap())
            until("the question again") { model.machineKey != null }
            model.machineKeyLeft()
            assertNull(model.machineKey)
            model.machineKeyIs("SHA256:" + "A".repeat(43))
            assertFalse(model.adding)
            assertEquals(2, node.addedBodies.size)
        }
    }

    @Test
    fun `an older control node asks for no host key, and the machine is added as before`() {
        FakeControlNode().use { node ->
            val model = withForm(node, asks = false)
            model.addMachine("home", debian, lime, emptyMap())
            until("the machine") { model.machineAdded?.name == "lime" }
            assertNull(model.machineKey)
            assertEquals(1, node.addedBodies.size)
        }
    }

    @Test
    fun `a machine that was not taken over is said as added, and why it was not`() = notTakenOver(asks = true)

    @Test
    fun `an older control node's refusal is said too`() = notTakenOver(asks = false)

    private fun notTakenOver(asks: Boolean) {
        FakeControlNode().use { node ->
            node.adoptSays = "lime: 192.168.1.34 does not let root in with this password."
            val model = withForm(node, asks)
            model.addMachine("home", debian, lime, emptyMap())
            until("why") { model.machineFailed != null }
            assertEquals("lime", model.machineAdded?.name)
            assertEquals(node.adoptSays to "20261208-130000-ab12", model.machineFailed)
            model.machineAddAgain()
            assertNull(model.machineFailed)
        }
    }
}
