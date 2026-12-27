package io.github.derlocke_ng.kiwi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** What Kiwi leaves on the phone's storage. */
class KeptCleanTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun aCrashIsKeptWithoutItsWords() {
        val text = crashText(IllegalStateException("https://control.papaya.home/?code=S3CRET", java.io.IOException("machine papaya, 10.0.0.7")))
        assertTrue(text, text.startsWith("java.lang.IllegalStateException\n\tat "))
        assertTrue(text, "Caused by: java.io.IOException" in text)
        assertTrue(text, "KeptCleanTest" in text)
        for (word in listOf("papaya", "S3CRET", "10.0.0.7", "https")) assertFalse(word, word in text)
    }

    @Test
    fun aCrashThatCausesItselfEnds() {
        val round = object : RuntimeException("x") { override val cause: Throwable get() = this }
        assertEquals(1, crashText(round).lines().count { !it.startsWith("\tat") && it.isNotBlank() })
    }

    @Test
    fun halfWrittenFilesOfAnEndedKiwiGo() {
        val files = folder.newFolder("files")
        val cache = folder.newFolder("cache")
        val now = System.currentTimeMillis()
        fun made(dir: File, name: String, ago: Long) = File(dir, name).apply { writeText("x"); setLastModified(now - ago) }
        val half = made(files, "controller.json.new", 120_000)
        val kept = made(files, "controller.json", 120_000)
        val writing = made(files, "vpn.bin.new", 1_000)
        val page = made(cache, "save.part", 120_000)
        sweep(files, cache, now)
        assertEquals(listOf(false, true, true, false), listOf(half, kept, writing, page).map { it.exists() })
    }
}
