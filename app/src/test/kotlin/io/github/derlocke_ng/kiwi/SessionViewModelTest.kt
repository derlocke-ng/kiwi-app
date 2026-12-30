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
import org.junit.Assert.assertEquals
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

/** Kiwi's session as the screens use it, against a made-up control node: unlocked, a job, a sign-in, a download. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@ConscryptMode(ConscryptMode.Mode.OFF)
class SessionViewModelTest {
    private val app: KiwiApplication = ApplicationProvider.getApplicationContext()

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
}
