package io.github.derlocke_ng.kiwi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger

class SharedReadTest {
    /** A stream that never ends and says nothing, until [let] goes. */
    private class Endless(private val let: CountDownLatch) : InputStream() {
        override fun read(): Int {
            let.await()
            return -1
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int = read()
    }

    @Test
    fun aStreamThatNeverEndsHoldsOneThreadAndNobodyElse() {
        val let = CountDownLatch(1)
        val opened = AtomicInteger()
        val shared = SharedRead(1024, deadlineMs = 200)
        val from = System.nanoTime()
        assertNull(shared.text { opened.incrementAndGet(); Endless(let) })
        // more of them while the first still hangs: turned away at once, not even opened
        repeat(50) { assertNull(shared.text { opened.incrementAndGet(); Endless(let) }) }
        assertEquals(1, opened.get())
        assertTrue((System.nanoTime() - from) / 1_000_000 < 3_000)
        let.countDown()
        // it ended: the next one is read again
        var text: String? = null
        for (i in 1..50) {
            text = shared.text { ByteArrayInputStream("[Interface]".toByteArray()) }
            if (text != null) break
            Thread.sleep(20)
        }
        assertEquals("[Interface]", text)
    }

    @Test
    fun anAppThatNeverOpensItsFileKeepsNobodyElseOut() {
        val let = CountDownLatch(1)
        val shared = SharedRead(1024, deadlineMs = 100)
        repeat(3) {
            assertNull(shared.text { while (let.count > 0) runCatching { let.await() }; null })
            assertEquals("[Interface]", shared.text { ByteArrayInputStream("[Interface]".toByteArray()) })
        }
        // but not without end: a fourth holds the place
        assertNull(shared.text { while (let.count > 0) runCatching { let.await() }; null })
        assertNull(shared.text { ByteArrayInputStream("[Interface]".toByteArray()) })
        let.countDown()
        var text: String? = null
        for (i in 1..50) {
            text = shared.text { ByteArrayInputStream("[Interface]".toByteArray()) }
            if (text != null) break
            Thread.sleep(20)
        }
        assertEquals("[Interface]", text)
    }

    @Test
    fun oneRightAfterTheOtherIsReadToo() {
        val shared = SharedRead(1024)
        repeat(2_000) { i -> assertEquals("$i", shared.text { ByteArrayInputStream("$i".toByteArray()) }) }
    }

    @Test
    fun tooLongOrNoneAtAllIsNothing() {
        val shared = SharedRead(10)
        assertNull(shared.text { ByteArrayInputStream(ByteArray(11)) })
        assertNull(shared.text { null })
        assertNull(shared.text { throw SecurityException("not yours") })
        assertEquals("1234567890", shared.text { ByteArrayInputStream("1234567890".toByteArray()) })
    }
}
