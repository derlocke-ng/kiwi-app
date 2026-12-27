package io.github.derlocke_ng.kiwi.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class PastedInviteTest {
    private val invite = "https://control.papaya.home/#join=abcdefgh23456789.${"ab".repeat(16)}"

    @Test
    fun aHeldInviteOutlivesItsField() {
        assertEquals(invite, linkAfter("", invite))
        assertEquals(invite, linkAfter(invite, ""))
        // while it is none yet, the field is what somebody types
        assertEquals("", linkAfter("https://contr", ""))
        assertEquals("https://control", linkAfter("https://contr", "https://control"))
    }

    @Test
    fun anInviteHalfTypedIsNoneYet() {
        for (n in 1 until invite.length) assertEquals(invite.take(n), null, wholeInvite(invite.take(n)))
        assertEquals("https://control.papaya.home", wholeInvite(invite)?.url)
    }
}
