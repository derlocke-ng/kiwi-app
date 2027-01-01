package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.derlocke_ng.kiwi.Session
import io.github.derlocke_ng.kiwi.SessionViewModel.AwayMachine
import io.github.derlocke_ng.kiwi.core.AgeKey
import io.github.derlocke_ng.kiwi.core.Down
import io.github.derlocke_ng.kiwi.core.Job
import io.github.derlocke_ng.kiwi.core.Lock
import io.github.derlocke_ng.kiwi.core.Membership
import io.github.derlocke_ng.kiwi.core.Problem
import io.github.derlocke_ng.kiwi.unlock.Shows
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The line under the header bar: something restarts, waits for a person, or is busy. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h900dp-420dpi")
class NowBarTest {
    @get:Rule
    val compose = createComposeRule()

    private fun down(name: String, why: String = "reboot", control: Boolean = false, unlock: Boolean = false) = Down(name, why, "pixel", 1795014540L, control, unlock)

    @Test
    fun aPlannedRestartOfTheControlNodeIsNoSilence() {
        compose.setContent { NowBar(listOf(down("damson", control = true, unlock = true)), silent = true, seenAt = "15:08") }
        compose.onNodeWithText("damson is restarting").assertExists()
        compose.onAllNodesWithText("The control node does not answer").assertCountEquals(0)
        compose.onNodeWithText("damson is restarting").performClick()
        compose.onNodeWithText("It will wait for its password.").assertExists()
        compose.onNodeWithText("What you see here is from 15:08.").assertExists()
    }

    @Test
    fun anotherMachinesRestartDoesNotHideTheSilence() {
        compose.setContent { NowBar(listOf(down("quince", why = "update")), silent = true, seenAt = "15:08") }
        compose.onNodeWithText("quince is updating").assertExists()
        compose.onNodeWithText("The control node does not answer").assertExists()
    }

    @Test
    fun oneThatWaitsIsUnlockedRightThere() {
        var opened = ""
        var unlocked = ""
        compose.setContent { NowBar(listOf(down("quince", unlock = true)), waits = listOf("quince"), onMachine = { opened = it }, onUnlock = { unlocked = it }) }
        compose.onAllNodesWithText("quince is restarting").assertCountEquals(0)
        compose.onNodeWithText("Unlock disk").performClick()
        assertEquals("quince", unlocked)
        assertEquals("", opened)
        // beside the button it still leads to the machine
        compose.onNodeWithText("quince waits for unlock").performClick()
        assertEquals("quince", opened)
    }

    @Test
    fun aLaptopAwayFromHomeIsUnlockedRightThereToo() {
        var opened = ""
        var unlocked = ""
        val away = io.github.derlocke_ng.kiwi.core.Wait("book", 5, pc = true, away = true)
        val running = androidx.compose.runtime.mutableStateOf(emptyList<Job>())
        compose.setContent { NowBar(pcs = listOf(away), onPc = { opened = it }, onUnlock = { unlocked = it }, running = running.value) }
        compose.onNodeWithText("Away from home").assertExists()
        compose.onNodeWithText("Unlock disk").performClick()
        assertEquals("book" to "", unlocked to opened)
        compose.onNodeWithText("book waits for unlock").performClick()
        assertEquals("book", opened)
        running.value = listOf(Job("j-1", "unlock", listOf("book"), "pixel", "running"))
        compose.onAllNodesWithText("Unlock disk").assertCountEquals(0)
    }

    @Test
    fun whileItIsUnlockedThereIsNoSecondTapAndThenItStarts() {
        val opening = androidx.compose.runtime.mutableStateOf<String?>("damson")
        val waits = androidx.compose.runtime.mutableStateOf(listOf("damson"))
        val opened = androidx.compose.runtime.mutableStateOf(emptyList<String>())
        val ended = androidx.compose.runtime.mutableStateOf<Pair<String, io.github.derlocke_ng.kiwi.core.Unlocked>?>(null)
        compose.setContent { NowBar(listOf(down("damson", control = true, unlock = true)), waits = waits.value, silent = true, opened = opened.value, opening = opening.value, ended = ended.value) }
        compose.onAllNodesWithText("Unlock disk").assertCountEquals(0)
        compose.onAllNodesWithText("The control node does not answer").assertCountEquals(0)
        // refused: said here, and tried again here
        opening.value = null
        ended.value = "damson" to io.github.derlocke_ng.kiwi.core.Unlocked.Refused("")
        compose.onNodeWithText("The password was refused.").assertExists()
        compose.onNodeWithText("Unlock disk").assertExists()
        waits.value = emptyList()
        opened.value = listOf("damson")
        compose.onNodeWithText("damson is starting").assertExists()
        compose.onAllNodesWithText("damson is restarting").assertCountEquals(0)
    }

    @Test
    fun aJobStillRunningLeadsBackToIt() {
        var opened = ""
        compose.setContent { NowBar(running = listOf(Job("j-1", "apply", listOf("papaya"), "pixel", "running")), onJob = { opened = it }) }
        compose.onNodeWithText("Running").performClick()
        assertEquals("j-1", opened)
    }

    @Test
    fun theSilenceIsSaidOnce() {
        compose.setContent {
            CompositionLocalProvider(LocalSilent provides true) {
                Column {
                    NowBar(silent = true)
                    Trouble(Problem.NoAnswer, null)
                    Trouble(Problem.WrongPassword, null)
                }
            }
        }
        compose.onAllNodesWithText("does not answer", substring = true).assertCountEquals(1)
        compose.onNodeWithText("That is not the password.").assertExists()
    }

    /** A screen with nothing on it yet says so to the bar, and has the menu's word for its title until it is read. */
    @Test
    fun aScreenStillWaitingIsFromNoTime() {
        val bar = BarState().apply { named = "Devices" }
        val read = androidx.compose.runtime.mutableStateOf(false)
        compose.setContent { CompositionLocalProvider(LocalBar provides bar) { if (!read.value) BigLoading() else ScreenBar("Devices and more") } }
        compose.runOnIdle { assertEquals(1, bar.waiting); assertEquals("Devices", bar.shown) }
        compose.runOnIdle { read.value = true }
        compose.runOnIdle { assertEquals(0, bar.waiting); assertEquals("Devices and more", bar.shown) }
    }

    /** The job's page is open when its own restart takes the control node away: the line above says why. */
    @Test
    fun theRestartsOwnPageDoesNotSayThatNothingAnswers() {
        val job = Job("20261220-082738-a1", "reboot", listOf("damson"), "pixel", "running")
        compose.setContent {
            CompositionLocalProvider(LocalSilent provides true) {
                Column {
                    NowBar(listOf(down("damson", control = true)), silent = false)
                    JobScreen(io.github.derlocke_ng.kiwi.Followed(job.id, job, state = "running", problem = Problem.NoAnswer, passing = true, awaySince = 1), job.id, {}, {})
                }
            }
        }
        compose.onNodeWithText("damson is restarting").assertExists()
        compose.onAllNodesWithText("does not answer", substring = true).assertCountEquals(0)
    }

    /** The control node's own apply after its restart: nothing can stop it, so nothing offers to. */
    @Test
    fun aJobThatGoesOnByItselfHasNoStop() {
        val job = androidx.compose.runtime.mutableStateOf(Job("20261220-082738-a1", "apply", listOf("damson"), "pixel", "running"))
        compose.setContent {
            Column { JobScreen(io.github.derlocke_ng.kiwi.Followed(job.value.id, job.value, state = "running"), job.value.id, {}, {}, onStop = {}) }
        }
        compose.onNodeWithText("Stop", substring = true).assertExists()
        job.value = job.value.copy(goesOn = true)
        compose.onAllNodesWithText("Stop", substring = true).assertCountEquals(0)
    }

    @Test
    fun theUnlockListSaysWhichOneAndWhatItDoes() {
        val shown = androidx.compose.runtime.mutableStateOf(Shows.Silent)
        compose.setContent {
            AwayScreen(
                Session.Away(Membership("https://control.damson.home", "pixel", "", ""), setOf(Lock.Password), AgeKey.new()),
                listOf(AwayMachine("damson", shown.value)), null, null, {}, {}, restarting = "damson",
            )
        }
        compose.onNodeWithText("damson is restarting").assertExists()
        shown.value = Shows.Waits
        compose.onNodeWithText("damson waits for unlock").assertExists()
        shown.value = Shows.Opened
        compose.onNodeWithText("damson is starting").assertExists()
    }
}
