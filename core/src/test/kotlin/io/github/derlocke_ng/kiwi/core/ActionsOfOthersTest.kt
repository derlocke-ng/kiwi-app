package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** A tag can be moved to other code by whoever owns it, and these programs see what signs and publishes Kiwi: each stands as one commit. */
class ActionsOfOthersTest {
    @Test
    fun `each is one commit`() {
        val files = File("../.github/workflows").listFiles { f -> f.extension in setOf("yml", "yaml") }.orEmpty().sorted()
        assertTrue("no workflows found", files.isNotEmpty())
        val used = files.flatMap { f -> Regex("""(?m)^\s*(?:- )?uses: *([^\s#]+)""").findAll(f.readText()).map { f.name to it.groupValues[1] } }
        assertTrue(used.isNotEmpty())
        assertEquals("not a commit, with the version beside it", emptyList<Any>(), used.filterNot { (_, u) -> u.startsWith("./") || Regex("@[0-9a-f]{40}$").containsMatchIn(u) })
    }
}
