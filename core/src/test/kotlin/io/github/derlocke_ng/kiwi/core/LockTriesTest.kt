package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** Wrong tries at Kiwi's own password: counted before they are looked at, and no way around the wait. */
class LockTriesTest {
    private var now = 1_000_000L
    private var start = 7
    private var file: String? = null
    private val clock = object : LockTries.Clock {
        override fun running() = now
        override fun boot() = start
    }
    private val kept = object : LockTries.Kept {
        override fun read() = file
        override fun write(text: String) = true.also { file = text }
    }

    /** Kiwi as it is after each start: nothing but the file is remembered. */
    private val tries get() = LockTries(kept, clock)

    private fun wrong(times: Int) = repeat(times) { now += tries.waits(); tries.begin() }

    @Test
    fun `five are free, then the waits grow to half an hour and no further`() {
        assertEquals(5, tries.left())
        wrong(3)
        assertEquals(2, tries.left())
        assertEquals(0, tries.waits())
        wrong(2)
        for (seconds in listOf(30, 60, 300, 900, 1800, 1800)) {
            assertEquals(seconds * 1000L, tries.waits())
            assertEquals(seconds * 1000L, assertThrows(TooSoon::class.java) { tries.begin() }.ms)
            wrong(1)
        }
    }

    @Test
    fun `the right one ends the count`() {
        wrong(6)
        now += tries.waits()
        tries.begin()
        tries.right()
        assertEquals(0, tries.waits())
        assertEquals(5, tries.left())
    }

    @Test
    fun `a restart only makes a wait longer`() {
        wrong(7)
        now += 299_000
        assertEquals(1_000, tries.waits())
        now = 5_000
        start++
        assertEquals(300_000, tries.waits())
        now += 100_000
        assertEquals(200_000, tries.waits())
        // a phone that does not count its starts: its clock is behind
        now = 10
        assertEquals(300_000, tries.waits())
    }

    @Test
    fun `a try nobody looked at does not count`() {
        wrong(4)
        val back = tries.begin()
        assertEquals(30_000, tries.waits())
        back()
        assertEquals(0, tries.waits())
        assertEquals(1, tries.left())
    }

    @Test
    fun `a count that cannot be read costs one short wait, not the way in`() {
        for (broken in listOf("", "{}", "[1]", """{"wrong":"x"}""")) {
            file = broken
            assertEquals(30_000, tries.waits())
            now += 30_000
            assertEquals(0, tries.waits())
            tries.begin()
            tries.right()
            assertEquals(5, tries.left())
        }
        // a wait nobody ever gave: half an hour at most
        file = """{"wrong":9,"wait":99999999999,"since":$now,"boot":$start}"""
        assertEquals(1_800_000, tries.waits())
    }

    @Test
    fun `a full phone stands in nobody's way, and still counts`() {
        val file = java.io.File(java.nio.file.Files.createTempDirectory("tries").toFile(), "tries.json")
        fun over() = LockTries(TriesFile(file), clock)
        repeat(2) { over().begin() }
        assertEquals(3, over().left())
        // no new file can be written any more
        val blocked = java.io.File(file.path + ".new").apply { mkdirs() }
        repeat(3) { over().begin() }
        // written over the one before: Kiwi ended meanwhile begins no count anew
        assertEquals(true, file.readText().contains("\"wrong\":5"))
        assertEquals(30_000, over().waits())
        now += 30_000
        over().begin()
        over().right()
        assertEquals(5, over().left())
        blocked.delete()
        over().begin()
        assertEquals(4, over().left())
        assertEquals(true, file.readText().contains("\"wrong\":1"))
    }

    @Test
    fun `where nothing can be written at all, each try waits, and the owner once`() {
        val folder = java.io.File(java.nio.file.Files.createTempDirectory("tries").toFile(), "not-there")
        fun over() = LockTries(TriesFile(java.io.File(folder, "tries.json")), clock)
        // no count is kept over Kiwi's end here: the first try waits already, so ending Kiwi gives nobody free ones
        assertEquals(30_000, assertThrows(TooSoon::class.java) { over().begin() }.ms)
        assertEquals(30_000, over().waits())
        repeat(4) {
            now += over().waits()
            over().begin()
            assertEquals(30_000, over().waits())
            assertThrows(TooSoon::class.java) { over().begin() }
        }
        now += 30_000
        over().begin()
        over().right()
        assertEquals(5, over().left())
        // the right one: not made to wait again
        assertEquals(0, over().waits())
        over().begin()
    }

    @Test
    fun `a wait that is over does not begin again with a restart`() {
        val file = java.io.File(java.nio.file.Files.createTempDirectory("tries").toFile(), "tries.json")
        fun over() = LockTries(TriesFile(file), clock)
        repeat(5) { over().begin() }
        now += 30_000
        assertEquals(0, over().waits())
        start += 1
        now = 5
        assertEquals(0, over().waits())
        // and the next wrong one still waits, longer
        over().begin()
        assertEquals(true, over().waits() > 0)
    }
}
