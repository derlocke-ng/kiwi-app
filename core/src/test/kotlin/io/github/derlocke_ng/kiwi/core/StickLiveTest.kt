package io.github.derlocke_ng.kiwi.core

import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * The starter stick's own page (kiwi-server's `PAGE_SH`, `targets/coreos/starter.py`), one process a connection as systemd starts it.
 * Only where that script is given: KIWI_STICK_PAGE. The rest of the time [StickTest] speaks for it.
 */
class StickLiveTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val script = System.getenv("KIWI_STICK_PAGE").orEmpty()

    private fun stick(test: (dir: File, url: String) -> Unit) {
        assumeTrue("no script of the stick given", script.isNotEmpty())
        val dir = folder.newFolder()
        ServerSocket(0, 20, InetAddress.getLoopbackAddress()).use { server ->
            thread(isDaemon = true) {
                while (true) {
                    val socket = runCatching { server.accept() }.getOrNull() ?: break
                    thread(isDaemon = true) {
                        socket.use {
                            val page = ProcessBuilder("bash", script).apply { environment()["KIWI_PAGE_DIR"] = dir.path }.start()
                            thread(isDaemon = true) {
                                runCatching {
                                    val some = ByteArray(4096)
                                    while (true) {
                                        val n = it.getInputStream().read(some)
                                        if (n < 0) break
                                        page.outputStream.write(some, 0, n)
                                        page.outputStream.flush()
                                    }
                                }
                            }
                            page.inputStream.copyTo(it.getOutputStream())
                            page.waitFor(10, TimeUnit.SECONDS)
                        }
                    }
                }
            }
            test(dir, "http://localhost:${server.localPort}")
        }
    }

    private fun File.asks(state: String, n: String, disks: String = "", holds: String = "", says: String = "kiwi: one disk here.\nIt is erased.") {
        listOf("message" to says, "nonce" to n, "choices" to disks, "holds" to holds, "code" to "a1b2c3", "wrong" to "", "state" to state)
            .forEach { (name, text) -> resolve(name).writeText(if (text.isEmpty()) "" else text + "\n") }
        resolve("yes").delete()
    }

    @Test
    fun `one disk - asked, a wrong code, then the right one`() = stick { dir, url ->
        dir.asks("ask", "17", "1|vda 40G \"QEMU\" <Disk> & more", "1|Windows (NTFS), 3 partitions")
        val seen = Stick.look(url = url)
        assertEquals(Stick.Asks.Erase, seen.asks)
        assertEquals(Stick.Disk(1, "vda 40G \"QEMU\" <Disk> & more", "Windows (NTFS), 3 partitions"), seen.disks.single())
        assertEquals(listOf("one disk here.", "It is erased."), seen.message)
        assertEquals(Stick.Answered.WrongCode, Stick.yes(seen, "ffffff", url = url))
        assertFalse(dir.resolve("yes").exists())
        assertEquals(Stick.Answered.Installs, Stick.yes(seen, "A1B2C3".lowercase(), url = url))
        assertTrue(dir.resolve("yes").exists())
        assertEquals(true, Stick.look(url = url).installs)
    }

    @Test
    fun `several disks - the one that was pressed, and never by an old question`() = stick { dir, url ->
        dir.asks("choose", "18", "1|sda 1T\n2|nvme0n1 500G", "1|\n2|Fedora")
        val seen = Stick.look(url = url)
        assertEquals(Stick.Asks.Choose, seen.asks)
        assertEquals(listOf("", "Fedora"), seen.disks.map { it.holds })
        dir.asks("choose", "19", "1|nvme0n1 500G\n2|sda 1T", "1|Fedora\n2|")
        assertEquals(Stick.Answered.AnotherQuestion, Stick.yes(seen, "a1b2c3", seen.disks[1], url = url))
        assertFalse(dir.resolve("yes").exists())
        val now = Stick.look(url = url)
        assertEquals(Stick.Answered.Installs, Stick.yes(now, "a1b2c3", now.disks[1], url = url))
        assertEquals("2", dir.resolve("yes").readText().trim())
    }

    @Test
    fun `no encryption is asked again, and five wrong codes lock it`() = stick { dir, url ->
        dir.asks("plain", "20")
        val seen = Stick.look(url = url)
        assertEquals(Stick.Asks.Plain, seen.asks)
        val said = List(5) { Stick.yes(seen, "00000$it", url = url) }
        assertEquals(List(4) { Stick.Answered.WrongCode } + Stick.Answered.Locked, said)
        assertTrue(Stick.look(url = url).locked)
        assertEquals(Stick.Answered.Locked, Stick.yes(seen, "a1b2c3", url = url))
        assertFalse(dir.resolve("yes").exists())
    }
}
