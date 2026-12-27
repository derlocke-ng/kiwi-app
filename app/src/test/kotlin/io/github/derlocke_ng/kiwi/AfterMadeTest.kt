package io.github.derlocke_ng.kiwi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * What an object starts while it is being made waits until it is whole ([AFTER_MADE]): in no `init`, nor in what one
 * calls, is work started that could run at once. A race that strikes one start in many shows in no other test.
 */
class AfterMadeTest {
    private val sources = File("src/main/kotlin").takeIf { it.isDirectory } ?: File("app/src/main/kotlin")

    /** The block that begins at line [from], by its indent. */
    private fun block(lines: List<String>, from: Int): List<String> {
        val indent = lines[from].takeWhile { it == ' ' }
        return lines.drop(from).let { all -> all.take(1 + all.drop(1).indexOfFirst { it == "$indent}" }.coerceAtLeast(0)) }
    }

    @Test
    fun nothingStartedInAnInitRunsBeforeTheObjectIsWhole() {
        val wrong = mutableListOf<String>()
        var seen = 0
        sources.walkTopDown().filter { it.extension == "kt" }.forEach { file ->
            val lines = file.readLines()
            lines.indices.filter { lines[it] == "    init {" }.forEach { at ->
                val init = block(lines, at)
                val called = init.mapNotNull { Regex("^        (\\w+)\\(\\)$").matchEntire(it)?.groupValues?.get(1) }
                val also = called.flatMap { name -> lines.indices.filter { Regex("^    (private |internal )?fun $name\\(\\).*\\{$").matches(lines[it]) }.flatMap { block(lines, it) } }
                (init + also).filter { "cope.launch" in it }.forEach { line ->
                    // (a listener's work comes later, when somebody tells it something)
                    if ("told = {" in line) return@forEach
                    seen++
                    if ("launch(AFTER_MADE)" !in line && "AFTER_MADE)" !in line) wrong += "${file.name}: ${line.trim()}"
                }
            }
        }
        assertEquals(emptyList<String>(), wrong)
        assertTrue("found only $seen", seen >= 4)
    }
}
