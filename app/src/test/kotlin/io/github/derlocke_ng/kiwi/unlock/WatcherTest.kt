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
}
