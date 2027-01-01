package io.github.derlocke_ng.kiwi

import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import io.github.derlocke_ng.kiwi.core.BackupAsk
import io.github.derlocke_ng.kiwi.core.FakeControlNode
import io.github.derlocke_ng.kiwi.core.FakeVault
import io.github.derlocke_ng.kiwi.core.Lock
import io.github.derlocke_ng.kiwi.core.Phone
import io.github.derlocke_ng.kiwi.core.Problem
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import java.io.File

/** Looking into a backup, from folder to folder, and a file out of it; against a made-up control node. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@ConscryptMode(ConscryptMode.Mode.OFF)
class BackupLookTest {
    private val app: KiwiApplication = ApplicationProvider.getApplicationContext()
    private val ls = "/api/machines/papaya/backups/ls"
    private val get = "/api/machines/papaya/backups/download"

    @After
    fun putAway() {
        io.github.derlocke_ng.kiwi.unlock.Watcher.inFront = false
    }

    private fun until(what: String, there: () -> Boolean) {
        val end = System.currentTimeMillis() + 20_000
        while (!there()) {
            check(System.currentTimeMillis() < end) { "waited too long: $what" }
            shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
            Thread.sleep(5)
        }
    }

    private fun open(node: FakeControlNode): SessionViewModel {
        val vault = FakeVault()
        Phone(File(app.filesDir, "controller.json"), vault).join(node.newInvite(), "pixel")
        return SessionViewModel(app, SavedStateHandle(), vault).also { model ->
            until("the lock screen") { model.session is Session.Locked }
            model.unlock(Lock.ScreenLock, afterAsking = true)
            until("the login") { model.session is Session.In }
        }
    }

    private fun place(title: String) = 200 to """{"place": {"key": "backup-files", "title": "$title", "parts": []}, "said": "", "here": "/", "acts": {}}"""

    @Test
    fun `back goes a folder up without asking again, and the lock forgets it all`() {
        FakeControlNode().use { node ->
            val model = open(node)
            fun look(title: String, path: String, deeper: Boolean = true) {
                node.answerAs[ls] = place(title)
                model.openBackup(BackupAsk(ls, """{"app":"cloud","path":[$path]}"""), deeper)
                until(title) { !model.backup.asking && model.backup.problem == null }
            }
            fun titles() = model.backup.folders.map { (it.answer.place!!["title"] as kotlinx.serialization.json.JsonPrimitive).content }
            look("People", "")
            look("anna", "\"anna\"")
            look("Photos", "\"anna\",\"Photos\"")
            // another order of the same folder takes its place
            look("Photos by name", "\"anna\",\"Photos\",\"n\"", deeper = false)
            assertEquals(listOf("People", "anna", "Photos by name"), titles())
            model.tickInBackup("here", mapOf("\"a.jpg\"" to 5L))

            // refused: its words stand over the folder that is still there
            node.answerAs[ls] = 404 to """{"place": null, "error": "This folder is not in this backup."}"""
            model.openBackup(BackupAsk(ls, """{"app":"cloud","path":["gone"]}"""), deeper = true)
            until("the refusal") { !model.backup.asking }
            assertEquals(Problem.Refused to "This folder is not in this backup.", model.backup.problem to model.backup.detail)
            assertEquals(3, model.backup.folders.size)
            assertEquals(1, model.backup.ticked.size)

            // a crumb: the folder above, as it was (the control node would refuse it now)
            model.openBackup(BackupAsk(ls, """{"path":["anna"],"app":"cloud"}"""), deeper = false)
            assertEquals(listOf("People", "anna"), titles())
            assertTrue(model.backInBackup())
            assertEquals(listOf("People"), titles())
            assertFalse(model.backInBackup())
            model.lock()
            assertTrue(model.backup.folders.isEmpty() && model.backup.ticked.isEmpty())
        }
    }

    @Test
    fun `a file of a backup is whole in Downloads, or not there`() {
        FakeControlNode().use { node ->
            val model = open(node)
            val out = java.io.ByteArrayOutputStream()
            val uri = android.net.Uri.parse("content://downloads/1")
            shadowOf(app.contentResolver).registerOutputStream(uri, out)
            val photo = ByteArray(200_000) { (it % 251).toByte() }
            node.filesAs[get] = FakeControlNode.FileAs("attachment; filename=\"IMG_2071.jpg\"", photo)
            model.fetchFromBackup(get, "{}", "files.zip", uri)
            until("the file") { model.mediaFetch?.state != "running" }
            assertEquals("done" to "IMG_2071.jpg", model.mediaFetch?.state to model.mediaFetch?.file)
            assertArrayEquals(photo, out.toByteArray())

            // it broke off: said, and nothing to open
            node.filesAs[get] = FakeControlNode.FileAs("attachment; filename=\"files.zip\"", photo, length = 300_000)
            model.fetchFromBackup(get, "{}", "files.zip", uri)
            until("the end") { model.mediaFetch?.state != "running" }
            assertEquals(Triple("failed", Problem.BrokeOff, ""), Triple(model.mediaFetch?.state, model.mediaFetch?.problem, model.mediaFetch?.uri))

            // refused: the control node's own words
            node.filesAs.clear()
            node.answerAs[get] = 413 to """{"place": null, "error": "At most 500 files and folders in one download."}"""
            model.fetchFromBackup(get, "{}", "files.zip", uri)
            until("the refusal") { model.mediaFetch?.state != "running" }
            assertEquals("failed" to "At most 500 files and folders in one download.", model.mediaFetch?.state to model.mediaFetch?.said)
            // more than fits: said before a byte is written; a folder of gigabytes: asked first, and then it comes
            node.filesAs[get] = FakeControlNode.FileAs("attachment; filename=\"Photos.zip\"", photo, length = 61_000_000_000)
            val sdcard = android.os.Environment.getExternalStorageDirectory().path
            org.robolectric.shadows.ShadowStatFs.registerStats(sdcard, 100_000_000, 3_200_000, 3_050_000)
            model.fetchFromBackup(get, "{}", "files.zip", sized = false)
            until("no room") { model.mediaFetch?.state != "running" }
            assertEquals(Problem.NoRoom to "61 GB do not fit: this phone has room for 12 GB.", model.mediaFetch?.problem to model.mediaFetch?.said)
            out.reset()
            model.fetchFromBackup(get, "{}", "files.zip", uri, sized = false)
            until("the question") { model.muchOfBackup != null }
            assertEquals(Triple("Photos.zip", 61_000_000_000, null), Triple(model.muchOfBackup?.name, model.muchOfBackup?.length, model.mediaFetch))
            assertEquals(0, out.size())
            node.filesAs[get] = FakeControlNode.FileAs("attachment; filename=\"Photos.zip\"", photo)
            model.muchOfBackupSaid(true)
            until("the file") { model.mediaFetch?.state == "done" }
            assertArrayEquals(photo, out.toByteArray())
            // nothing of it in Kiwi's own storage
            assertTrue(app.cacheDir.walk().none { it.isFile && it.length() >= 200_000 })
        }
    }
}
