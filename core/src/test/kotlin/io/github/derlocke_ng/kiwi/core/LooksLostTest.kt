package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LooksLostTest {
    private fun health(name: String, state: State, run: String = "") =
        name to Health(name, state, emptyList(), emptyList(), troubles = listOf(Trouble("silent", "", listOf(ProblemAction("", run, "", "")))))

    @Test
    fun `only a machine silent for no known reason looks lost`() {
        val look = Look(null, mapOf(health("papaya", State.Down), health("quince", State.Down, "unlock"), health("lychee", State.Bad)), null)
        assertTrue(look.looksLost("papaya"))
        assertFalse("waits for unlock", look.looksLost("quince"))
        assertFalse(look.looksLost("lychee"))
        assertFalse("never seen", look.looksLost("sorbet"))
    }
}
