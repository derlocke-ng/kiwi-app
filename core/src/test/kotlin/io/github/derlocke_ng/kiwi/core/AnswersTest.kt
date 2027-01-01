package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** Two masters, 0 the config's own: what is sent and received says sooner than a handshake whether one is gone. */
class AnswersTest {
    private val nothing = Answers.Look()
    private val ask = Answers.Look(ask = true)

    @Test
    fun `sent and nothing back asks every master, and one that answers takes over after three tries`() {
        val a = Answers()
        assertEquals(nothing, a.note(listOf(1000, 100), listOf(9000, 100), 0, 0, 0))
        // in use, and answered
        assertEquals(nothing, a.note(listOf(5000, 100), listOf(90_000, 100), 0, 0, 2_000))
        // gone: something sent, nothing back
        assertEquals(ask, a.note(listOf(6000, 100), listOf(90_000, 100), 0, 0, 4_000))
        assertEquals(ask, a.note(listOf(6300, 200), listOf(90_000, 300), 0, 0, 6_000))
        assertEquals(ask, a.note(listOf(6600, 300), listOf(90_000, 500), 0, 0, 8_000))
        assertEquals(Answers.Look(to = 1), a.note(listOf(6900, 400), listOf(90_000, 700), 0, 0, 10_000))
    }

    @Test
    fun `where a move ends no connection it comes after a second and a half, and still after three tries`() {
        val a = Answers(wait = Answers.SOON_MS)
        a.note(listOf(1000, 100), listOf(9000, 100), 0, 0, 0)
        for (t in 1..3) assertEquals(ask, a.note(listOf(1000L + 300 * t, 100), listOf(9000, 100L + 100 * t), 0, 0, 500L * t))
        assertEquals(Answers.Look(to = 1), a.note(listOf(3000, 100), listOf(9000, 900), 0, 0, 2_000))
    }

    @Test
    fun `three tries even where the looks are far apart, and longer where the master cannot be asked`() {
        val a = Answers()
        a.note(listOf(1000, 100), listOf(9000, 100), 0, 0, 0)
        for (t in 1..3) assertEquals(ask, a.note(listOf(1000L + 300 * t, 100), listOf(9000, 100L + 100 * t), 0, 0, 5_000L * t))
        assertEquals(Answers.Look(to = 1), a.note(listOf(3000, 100), listOf(9000, 900), 0, 0, 20_000))

        val b = Answers()
        b.note(listOf(1000, 100), listOf(9000, 100), 0, 0, 0, canAsk = false)
        for (t in 1..8) assertEquals(ask, b.note(listOf(1000L + 300 * t, 100), listOf(9000, 100L + 100 * t), 0, 0, 2_000L * t, canAsk = false))
        assertEquals(Answers.Look(to = 1), b.note(listOf(4000, 100), listOf(9000, 1100), 0, 0, 18_000, canAsk = false))
    }

    @Test
    fun `a phone without a network moves nowhere, however long`() {
        val a = Answers()
        a.note(listOf(1000, 100), listOf(9000, 100), 0, 0, 0)
        // (the handshake is made anew once, and never again in the same silence)
        for (t in 1..60) assertEquals(ask.copy(anew = t == 4), a.note(listOf(1000L + 300 * t, 100L + 300 * t), listOf(9000, 100), 0, 0, 5_000L * t))
        // its own master answers again: all is well, and an answer of the other from before counts for nothing later
        assertEquals(nothing, a.note(listOf(30_000, 30_000), listOf(9500, 400), 0, 0, 305_000))
        assertEquals(ask, a.note(listOf(31_000, 30_000), listOf(9500, 400), 0, 0, 310_000))
        assertEquals(ask, a.note(listOf(32_000, 30_300), listOf(9500, 400), 0, 0, 325_000))
    }

    @Test
    fun `nobody answers for two seconds, and the handshake is made anew once in each silence`() {
        val a = Answers(wait = Answers.SOON_MS)
        a.note(listOf(1000), listOf(9000), 0, 0, 0)
        for (t in 1..12) assertEquals(ask.copy(anew = t == 5), a.note(listOf(1000L + 300 * t), listOf(9000), 0, 0, 500L * t))
        assertEquals(nothing, a.note(listOf(9000), listOf(9500), 0, 0, 6_500))
        for (t in 1..12) assertEquals(ask.copy(anew = t == 5), a.note(listOf(9000L + 300 * t), listOf(9500), 0, 0, 7_000L + 500L * t))
        // a master without a name server to ask: what was sent may want no answer
        val b = Answers()
        b.note(listOf(1000), listOf(9000), 0, 0, 0, canAsk = false)
        for (t in 1..60) assertEquals(false, b.note(listOf(1000L + 300 * t), listOf(9000), 0, 0, 500L * t, canAsk = false).anew)
    }

    @Test
    fun `an idle phone sends keepalives only, and asks nobody`() {
        val a = Answers()
        for (t in 0..100) assertEquals(nothing, a.note(listOf(1000L + 32 * t, 0), listOf(9000, 0), 0, 0, 25_000L * t))
    }

    @Test
    fun `a lost packet or a slow answer is not a master gone`() {
        val a = Answers()
        a.note(listOf(1000, 100), listOf(9000, 100), 0, 0, 0)
        assertEquals(ask, a.note(listOf(1100, 100), listOf(9000, 100), 0, 0, 5_000))
        assertEquals(ask, a.note(listOf(1200, 200), listOf(9000, 200), 0, 0, 7_000))
        assertEquals(nothing, a.note(listOf(1300, 300), listOf(9032, 300), 0, 0, 9_000))
    }

    @Test
    fun `the other one gone while left through, the config's own comes first`() {
        val a = Answers()
        a.note(listOf(0, 1000, 0), listOf(0, 9000, 0), 1, 2, 0)
        for (t in 1..3) a.note(listOf(0, 1000L + 1000 * t, 0), listOf(0, 9000, 0), 1, 2, 5_000L * t)
        assertEquals(Answers.Look(to = 2), a.note(listOf(100, 5000, 100), listOf(200, 9000, 200), 1, 2, 20_000))
    }
}
