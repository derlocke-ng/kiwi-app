package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.concurrent.CountDownLatch

class OpenBackupTest {
    private val ls = "/api/machines/papaya/backups/ls"
    private val get = "/api/machines/papaya/backups/download"

    private fun loggedIn(node: FakeControlNode): ControlApi {
        val invite = Invite.parse(node.newInvite())
        val key = AgeKey.new()
        return Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
    }

    private fun problem(block: () -> Unit): KiwiException = assertThrows(KiwiException::class.java) { block() }

    private fun typed(body: String?) = body.orEmpty().split('&').associate { it.substringBefore('=') to java.net.URLDecoder.decode(it.substringAfter('='), "UTF-8") }

    @Test
    fun `only a backup's own buttons are questions to it`() {
        fun send(path: String, vararg fields: Pair<String, String>) = Act.Send(path, fields.toList())
        assertEquals(BackupAsk(ls, """{"app":"cloud"}"""), OpenBackup.askOf(send(ls, "q" to """{"app": "cloud"}""")))
        assertEquals("{}", OpenBackup.askOf(send("/api/machines/papaya/backups/open"))?.q)
        // a row's own question, where the folder's button has none
        assertEquals("""{"app":"cloud","path":["anna"]}""", OpenBackup.askOf(send(ls), Json.parseToJsonElement("""{"app":"cloud","path":["anna"]}""").jsonObject)?.q)
        for (other in listOf("/run", "/api/machines/papaya/backups/download", "/api/machines/../backups/ls", "/api/machines/papaya/backups/ls/x")) assertNull(OpenBackup.askOf(send(other)))
        assertTrue(OpenBackup.getsFiles(send(get)) && !OpenBackup.getsFiles(send(ls)) && !OpenBackup.getsFiles(null))
        // what it asks for names a person's folders: no line of a log has it
        assertEquals("BackupAsk", BackupAsk(ls, """{"path":["anna"]}""").toString())
    }

    @Test
    fun `a folder comes as a place, and a refusal in the control node's words`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            val place = """"place": {"key": "backup-files", "title": "Files (Nextcloud)", "parts": [%s]}, "said": "", "here": "/", "acts": {}"""
            node.answerAs[ls] = 200 to "{${place.format("""{"kind": "files", "rows": []}""")}}"
            val ask = BackupAsk(ls, """{"app":"cloud","path":["anna","Grüße & more"]}""")
            assertEquals("Files (Nextcloud)", (OpenBackup.look(api, ask).place!!["title"] as kotlinx.serialization.json.JsonPrimitive).content)
            assertEquals(mapOf("q" to ask.q), typed(node.bodies[ls]))
            assertTrue("files" in node.saysItCan[ls]!!.split(','))
            for (status in listOf(400, 403, 404, 429, 507)) {
                node.answerAs[ls] = status to "{${place.format("")}, \"error\": \"This folder is not in this backup.\"}"
                val e = problem { OpenBackup.look(api, ask) }
                assertEquals(Problem.Refused to "This folder is not in this backup.", e.problem to e.words)
            }
            // nothing that is no backup's is asked
            assertEquals(Problem.BadAnswer, problem { OpenBackup.look(api, BackupAsk("/run", "{}")) }.problem)
        }
    }

    @Test
    fun `a file comes whole under its own name, or not at all`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            val photo = ByteArray(300_000) { (it % 251).toByte() }
            node.filesAs[get] = FakeControlNode.FileAs("attachment; filename=\"_ber uns.jpg\"; filename*=UTF-8''%C3%9Cber%20uns%2B1.jpg", photo)
            val here = Json.parseToJsonElement("""{"app":"cloud","id":"a1","root":0,"path":["anna","files"]}""").jsonObject
            val q = OpenBackup.download(here, listOf("\"Über uns+1.jpg\"", "2"))
            val out = ByteArrayOutputStream()
            var named = ""
            val far = mutableListOf<Long>()
            OpenBackup.fetch(api, get, q, { name, length -> named = "$name $length"; out }, { done, _ -> far += done })
            assertEquals("Über uns+1.jpg 300000", named)
            assertArrayEquals(photo, out.toByteArray())
            assertEquals(300_000L, far.last())
            assertEquals("""{"app":"cloud","id":"a1","root":0,"path":["anna","files"],"names":["Über uns+1.jpg",2]}""", typed(node.bodies[get])["q"])

            // it broke off: said, never taken for the whole file
            node.filesAs[get] = FakeControlNode.FileAs("attachment; filename=\"x.zip\"", photo, length = 400_000)
            assertEquals(Problem.BrokeOff, problem { OpenBackup.fetch(api, get, q, { _, _ -> ByteArrayOutputStream() }, { _, _ -> }) }.problem)

            // the phone is full: nothing of the connection
            node.filesAs[get] = FakeControlNode.FileAs("attachment; filename=\"x.zip\"", photo)
            val full = object : java.io.OutputStream() { override fun write(b: Int) = throw java.io.IOException("ENOSPC") }
            assertEquals(Problem.NotSaved, problem { OpenBackup.fetch(api, get, q, { _, _ -> full }, { _, _ -> }) }.problem)

            // no file but why there is none: nothing is opened for it
            node.filesAs.clear()
            node.answerAs[get] = 413 to """{"place": null, "error": "At most 500 files and folders in one download."}"""
            val e = problem { OpenBackup.fetch(api, get, q, { _, _ -> error("opened") }, { _, _ -> }) }
            assertEquals(Problem.Refused to "At most 500 files and folders in one download.", e.problem to e.words)
            // a page that is none of it
            node.answerAs[get] = 200 to "<html>"
            assertEquals(Problem.BadAnswer, problem { OpenBackup.fetch(api, get, q, { _, _ -> error("opened") }, { _, _ -> }) }.problem)
        }
    }

    @Test
    fun `cancelled, it is stopped and no silence of the control node`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            val hold = CountDownLatch(1)
            node.filesAs[get] = FakeControlNode.FileAs("attachment; filename=\"x.zip\"", ByteArray(1000), length = 2000, hold = hold)
            var cancel: () -> Unit = {}
            val e = problem { OpenBackup.fetch(api, get, "{}", { _, _ -> ByteArrayOutputStream().also { Thread { Thread.sleep(200); cancel() }.start() } }, { _, _ -> }) { cancel = it } }
            hold.countDown()
            assertEquals(Problem.Stopped, e.problem)
        }
    }

    @Test
    fun `a name keeps its script and its ending, and is never a path`() {
        for ((said, kept) in listOf(
            "IMG_2071.jpg" to "IMG_2071.jpg", "Über uns.pdf" to "Über uns.pdf", "写真 1.png" to "写真 1.png",
            "../../etc/passwd" to "_.._etc_passwd", ".bashrc" to "bashrc", "a/b\\c:d.txt" to "a_b_c_d.txt", "" to "backup", "..." to "backup",
            "invoice\u202Egpj.exe" to "invoice_gpj.exe", "two\nlines.txt" to "two_lines.txt", "trail. " to "trail",
        )) assertEquals(kept, OpenBackup.fileName(said))
        val long = OpenBackup.fileName("ü".repeat(300) + ".jpeg")
        assertTrue(long.endsWith(".jpeg") && long.toByteArray().size in 190..200)
        val faces = OpenBackup.fileName("😀".repeat(100))
        assertEquals(200, faces.toByteArray().size)
    }
}
