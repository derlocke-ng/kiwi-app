package io.github.derlocke_ng.kiwi.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ReadableLogTest {
    @Test
    fun `a log reads on a phone without colours and redraws`() {
        val log = "\u001B[1;32mok\u001B[0m: quince\npulling  10%\r pulling 55%\r pulling 100%\r\nTASK [x] ***"
        assertEquals("ok: quince\n pulling 100%\nTASK [x] ***", readableLog(log))
    }
}
