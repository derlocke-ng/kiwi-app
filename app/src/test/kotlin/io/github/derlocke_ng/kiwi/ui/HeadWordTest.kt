package io.github.derlocke_ng.kiwi.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class HeadWordTest {
    @Test
    fun `a column's head reads as a word before its value`() {
        assertEquals("VPN address", headWord("VPN ADDRESS"))
        assertEquals("Operating system", headWord("OPERATING SYSTEM"))
        assertEquals("OS updates", headWord("OS UPDATES"))
        assertEquals("Last seen", headWord("Last seen"))
    }
}
