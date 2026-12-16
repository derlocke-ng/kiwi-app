package io.github.derlocke_ng.kiwi.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** About Kiwi names every library a release ships (app/build.gradle.kts: shippedLibraries), each with its licence's text. */
class LicencesTest {
    private val shipped = File(System.getProperty("kiwi.shipped")!!).readLines().filter { it.isNotBlank() }
    private val texts = File("src/main/assets/licences")

    private fun Library.ships(module: String) = from.any { f ->
        if (':' in f) module == f else module.substringBefore(':').let { it == f || it.startsWith("$f.") }
    }

    @Test
    fun `every library shipped has its licence`() {
        assertTrue("$shipped", shipped.size > 50)
        assertEquals("add these to Libraries (About.kt)", emptyList<String>(), shipped.filter { m -> Libraries.none { it.ships(m) } })
        // and none is named that is gone
        assertEquals(emptyList<String>(), Libraries.filter { l -> l.from.isNotEmpty() && shipped.none { l.ships(it) } }.map { it.name })
    }

    @Test
    fun `every licence has its text, and no text is left over`() {
        assertEquals((Libraries.map { it.text } + "kiwi").toSet(), texts.list()!!.map { it.removeSuffix(".txt") }.toSet())
        assertTrue(texts.listFiles()!!.all { it.length() > 100 })
        assertEquals(File("../LICENSE").readText(), File(texts, "kiwi.txt").readText())
    }

    @Test
    fun `a paragraph keeps its words`() {
        assertEquals(listOf("A B", "c d e"), paragraphsOf("  A\n  B\n\n \nc d\n e\n"))
        val gpl = File("../LICENSE").readText()
        assertEquals(gpl.split(Regex("\\s+")).filter { it.isNotEmpty() }, paragraphsOf(gpl).flatMap { it.split(Regex("\\s+")) })
    }
}
