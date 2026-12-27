package io.github.derlocke_ng.kiwi.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class AnswersKeptTest {
    @Test
    fun aSecretAnswerNeverReachesTheSavedState() {
        val kept = answersKept(linkedMapOf("domain" to "papaya.home", "hoster_password" to "hunter2 hunter2"), setOf("hoster_password"))
        assertEquals(listOf("domain", "papaya.home", "hoster_password", ""), kept)
    }
}
