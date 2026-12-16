package io.github.derlocke_ng.kiwi

import io.github.derlocke_ng.kiwi.core.FormRefused
import io.github.derlocke_ng.kiwi.core.KiwiException
import io.github.derlocke_ng.kiwi.core.LinkedAlready
import io.github.derlocke_ng.kiwi.core.Problem
import io.github.derlocke_ng.kiwi.core.SetupRefused
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** What the control node said about an answer reaches the screen that asked, never as an error of Kiwi's. */
class IoTest {
    @Test
    fun `a wrong setup code stays one`() {
        val e = assertThrows(SetupRefused::class.java) { runBlocking { io { throw SetupRefused("no", mapOf("code" to "That is not the setup code.")) } } }
        assertEquals("That is not the setup code.", e.wrong["code"])
    }

    @Test
    fun `a form's wrong field and a network linked already stay what they are`() {
        assertEquals("taken", assertThrows(FormRefused::class.java) { runBlocking { io { throw FormRefused("no", mapOf("name" to "taken")) } } }.wrong["name"])
        assertEquals("kiwi2", assertThrows(LinkedAlready::class.java) { runBlocking { io { throw LinkedAlready("kiwi2", "no") } } }.network)
    }

    @Test
    fun `anything else is an error nobody expected`() {
        assertEquals(Problem.Unexpected, assertThrows(KiwiException::class.java) { runBlocking { io { error("oops") } } }.problem)
        assertEquals(Problem.NoAnswer, assertThrows(KiwiException::class.java) { runBlocking { io { throw KiwiException(Problem.NoAnswer) } } }.problem)
    }
}
