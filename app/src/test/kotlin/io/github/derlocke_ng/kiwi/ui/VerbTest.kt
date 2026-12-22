package io.github.derlocke_ng.kiwi.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The button of a question says what it does. */
class VerbTest {
    @Test
    fun `a question's verb is its button`() {
        assertEquals("Apply", verbOf("Apply to crumble now?"))
        assertEquals("Update", verbOf("Update every machine now?"))
        assertEquals("Turn off", verbOf("Turn off the Tang server on crumble?"))
        assertEquals("Remove", verbOf("Remove laptop? "))
    }

    @Test
    fun `what is no order keeps the plain yes`() {
        assertNull(verbOf("Are you sure?"))
        assertNull(verbOf("The page moves. Go on?"))
        assertNull(verbOf("crumble restarts now?"))
        assertNull(verbOf("Restore vault on papaya"))
    }
}
