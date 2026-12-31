package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class KeptFileTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `a kept file is replaced whole, and what cannot be written leaves the old one`() {
        val file = File(folder.root, "kept.json")
        file.replaceWith("one, and longer".toByteArray())
        file.replaceWith("two".toByteArray())
        assertArrayEquals("two".toByteArray(), file.readBytes())
        assertEquals(listOf("kept.json"), folder.root.list()!!.toList())
        // the place for the new one is taken: as a full phone, nothing is written
        File(folder.root, "kept.json.new").mkdir()
        assertThrows(IOException::class.java) { file.replaceWith("three".toByteArray()) }
        assertEquals("two", file.readText())
    }
}
