package io.github.derlocke_ng.kiwi.unlock

import android.app.Notification
import android.app.NotificationManager
import android.app.job.JobScheduler
import androidx.test.core.app.ApplicationProvider
import io.github.derlocke_ng.kiwi.FakeSealer
import io.github.derlocke_ng.kiwi.KeystoreSealer
import io.github.derlocke_ng.kiwi.KiwiApplication
import io.github.derlocke_ng.kiwi.core.FakeControlNode
import io.github.derlocke_ng.kiwi.core.FakeVault
import io.github.derlocke_ng.kiwi.core.Membership
import io.github.derlocke_ng.kiwi.core.Phone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import java.io.File

/** What a closed Kiwi tells: each look asks a made-up control node, and only what is new is a note. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@ConscryptMode(ConscryptMode.Mode.OFF)
class WatcherTest {
    private val app: KiwiApplication = ApplicationProvider.getApplicationContext()
    private val notes = app.getSystemService(NotificationManager::class.java)
    private val sealer = FakeSealer()

    @Before
    fun sealed() {
        Watcher.sealer = { sealer }
    }

    @After
    fun asEver() {
        Watcher.sealer = { KeystoreSealer("kiwi-watch") }
        Watcher.names = java.net.InetAddress::getAllByName
    }

    private fun joined(node: FakeControlNode): Membership {
        val (me, _) = Phone(File(app.filesDir, "controller.json"), FakeVault()).join(node.newInvite(), "pixel")
        node.watchTokens["watch-1"] = "pixel"
        Watcher.keep(app, me, "watch-1")
        return me
    }

    /** One look, off the screen's thread as Android's job has it. */
    private fun look() {
        val look = Thread { Watcher.look(app) }.apply { start() }
        val end = System.currentTimeMillis() + 30_000
        while (look.isAlive) {
            check(System.currentTimeMillis() < end) { "the look does not end" }
            shadowOf(android.os.Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
    }

    private fun titles() = notes.activeNotifications.map { it.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty() }.sorted()

    private fun waits(vararg names: String) = """{"waiting": [${names.joinToString { """{"name": "$it", "since": 1766000000}""" }}]}"""

    @Test
    fun `a machine that waits is told once, and its note goes with the wait`() {
        FakeControlNode().use { node ->
            joined(node)
            look()
            assertEquals(emptyList<String>(), titles())
            node.waiting = waits("quince")
            look()
            assertEquals(listOf("quince waits for unlock"), titles())
            // put away by its owner: the same wait is not told again, another machine's is
            notes.cancelAll()
            look()
            assertEquals(emptyList<String>(), titles())
            node.waiting = waits("quince", "papaya")
            look()
            assertEquals(listOf("papaya waits for unlock"), titles())
            // unlocked: its note goes by itself; waiting anew later is news again
            node.waiting = waits()
            look()
            assertEquals(emptyList<String>(), titles())
            node.waiting = waits("papaya")
            look()
            assertEquals(listOf("papaya waits for unlock"), titles())
        }
    }

    /** A laptop that waits, in a hotel as at home: its own note beside a machine of its name, and the tap leads to its own page. */
    @Test
    fun `a laptop that waits is told too, and whether it is away from home`() {
        FakeControlNode().use { node ->
            joined(node)
            node.waiting = """{"waiting": [{"name": "quince", "since": 5}], "waiting_pcs": [{"name": "quince", "since": 5, "away": true}, {"name": "desk", "since": 6}]}"""
            look()
            fun texts() = notes.activeNotifications.associate { it.tag to it.notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() }
            assertEquals(mapOf("waits:quince" to "Unlock disk", "waits:pc:quince" to "Away from home", "waits:pc:desk" to "Unlock disk"), texts())
            val opens = notes.activeNotifications.associate { it.tag to shadowOf(it.notification.contentIntent).savedIntent.getStringExtra("open") }
            assertEquals(mapOf("waits:quince" to "machine", "waits:pc:quince" to "desktop", "waits:pc:desk" to "desktop"), opens)
            // the laptop runs, the machine of its name still waits
            node.waiting = """{"waiting": [{"name": "quince", "since": 5}], "waiting_pcs": []}"""
            look()
            assertEquals(setOf("waits:quince"), texts().keys)
        }
    }

    /** Somebody else made a reset link for this phone's person (kiwi-server 2.460): called so, and the tap leads to Overview, where it stands. */
    @Test
    fun `a reset link for this person is called so, and nothing odd`() {
        FakeControlNode().use { node ->
            joined(node)
            fun odd(vararg said: Pair<String, String>) = """{"waiting": [], "emergencies": [], "odd": [${said.joinToString { """{"key": "${it.first}", "text": "${it.second}", "at": 1766000000}""" }}]}"""
            node.waiting = odd()
            look()
            node.waiting = odd("reset-link:27ba" to "ben made a reset link for your account, 22:03, 01 Jan.", "x1" to "quince restarted by itself")
            look()
            val said = notes.activeNotifications.associate { it.tag to it.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() }
            assertEquals(mapOf("o reset-link:27ba" to "Reset link", "o x1" to "Something odd"), said)
            val opens = notes.activeNotifications.associate { it.tag to shadowOf(it.notification.contentIntent).savedIntent.getStringExtra("open") }
            assertEquals(mapOf("o reset-link:27ba" to null, "o x1" to "log"), opens)
        }
    }

    @Test
    fun `a phone that may show no notes loses none of them`() {
        FakeControlNode().use { node ->
            joined(node)
            node.waiting = waits("quince")
            shadowOf(notes).setNotificationsEnabled(false)
            look()
            assertEquals(emptyList<String>(), titles())
            // allowed since: the wait goes on, and is told now
            shadowOf(notes).setNotificationsEnabled(true)
            look()
            assertEquals(listOf("quince waits for unlock"), titles())
        }
    }

    @Test
    fun `a token taken back ends the looks, a silent control node or a busy Keystore does not`() {
        val node = FakeControlNode()
        val me = joined(node)
        val jobs = app.getSystemService(JobScheduler::class.java)
        assertTrue(jobs.allPendingJobs.isNotEmpty())
        // the Keystore does not answer now: nothing is told, and nothing is given up
        node.waiting = waits("quince")
        sealer.busy = 1
        look()
        assertEquals(emptyList<String>(), titles())
        assertTrue(Watcher.has(app, me))
        look()
        assertEquals(listOf("quince waits for unlock"), titles())
        // removed on the control node
        node.watchTokens.clear()
        look()
        assertFalse(Watcher.has(app, me))
        assertEquals(emptyList<String>(), titles())
        assertTrue(jobs.allPendingJobs.isEmpty())
        // the next login gives another; then the control node is gone
        sealer.gone = false
        node.watchTokens["watch-1"] = "pixel"
        Watcher.keep(app, me, "watch-1")
        node.close()
        look()
        assertTrue(Watcher.has(app, me))
    }

    private fun kept() = Phone(File(app.filesDir, "controller.json"), FakeVault()).membership()!!

    /** A phone that joined at `control.kiwi.test`; the control node [block] gets has the name `control.test` only. */
    private fun renamed(block: (new: FakeControlNode, me: Membership) -> Unit) {
        val ca = io.github.derlocke_ng.kiwi.core.TestCa()
        FakeControlNode(ca, tls = ca.serverContext("control.test")).use { new ->
            FakeControlNode(ca).use { first ->
                val (me, key) = Phone(File(app.filesDir, "controller.json"), FakeVault()).join(first.newInvite(), "pixel")
                val old = me.copy(url = "https://control.kiwi.test:${new.port}")
                Phone(File(app.filesDir, "controller.json"), FakeVault()).moved(old)
                new.controllers["pixel"] = key.public
                new.watchTokens["watch-1"] = "pixel"
                Watcher.keep(app, old, "watch-1")
                block(new, old)
            }
        }
    }

    @Test
    fun `a closed Kiwi follows the control page to its new name, though the former one is gone`() = renamed { new, me ->
        app.getSharedPreferences("control-lan", android.content.Context.MODE_PRIVATE).edit().putString(me.url, "192.0.2.7").commit()
        Watcher.names = { if (it == "control.test") arrayOf(java.net.InetAddress.getByName("127.0.0.1")) else throw java.net.UnknownHostException(it) }
        new.waiting = waits("quince")
        look()
        val now = "https://control.test:${new.port}"
        assertEquals(now, kept().url)
        // what is kept by the address went along, and the same look goes on there
        assertEquals(listOf("quince waits for unlock"), titles())
        assertEquals("192.0.2.7", app.getSharedPreferences("control-lan", android.content.Context.MODE_PRIVATE).getString(now, null))
        assertTrue(Watcher.has(app, kept()))
        // and stays there
        look()
        assertEquals(now, kept().url)
    }

    @Test
    fun `a Kiwi put away before it had a token still follows its network, and tells nobody anything`() = renamed { new, _ ->
        val jobs = app.getSystemService(JobScheduler::class.java)
        Watcher.forget(app)
        assertTrue(jobs.allPendingJobs.isEmpty())
        // after a restart of the phone or an update of Kiwi too
        Watcher.begin(app)
        assertEquals(listOf(true), jobs.allPendingJobs.map { it.isPeriodic })
        Watcher.names = { if (it == "control.test") arrayOf(java.net.InetAddress.getByName("127.0.0.1")) else throw java.net.UnknownHostException(it) }
        new.waiting = waits("quince")
        look()
        assertEquals("https://control.test:${new.port}", kept().url)
        assertEquals(emptyList<String>(), titles())
        assertFalse("GET /api/watch" in new.requests)
        assertTrue("it goes on looking", jobs.allPendingJobs.any { it.isPeriodic })
    }

    @Test
    fun `nothing found leaves the address as it was`() = renamed { _, me ->
        Watcher.names = { throw java.net.UnknownHostException(it) }
        look()
        assertEquals(me.url, kept().url)
        assertTrue(Watcher.has(app, kept()))
    }
}
