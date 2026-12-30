package io.github.derlocke_ng.kiwi.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.derlocke_ng.kiwi.Followed
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.Job
import io.github.derlocke_ng.kiwi.core.Retry
import io.github.derlocke_ng.kiwi.core.Snapshot
import io.github.derlocke_ng.kiwi.core.Snapshots
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Restoring from Kiwi: what is replaced is said before, and Retry asks the control node's own question. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h1400dp-420dpi")
class RestoreTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun thePagesLinksLeadToKiwisRestore() {
        assertEquals("machines/papaya/snapshots", kiwiRoute("/backups/papaya"))
        assertEquals("more/backups", kiwiRoute("/backups"))
        assertEquals(null, kiwiRoute("/backups/network.tar"))
        // a list of machines to back up to is the page's own, not the restore of one (kiwi-server after 2.450)
        assertEquals(null, kiwiRoute("/backups/papaya/to"))
    }

    @Test
    fun restoreAllNamesEachAppAndItsDay() {
        var all = 0
        val found = Snapshots("papaya", mapOf("cloud" to listOf(Snapshot("2026-12-19T03:15:00", listOf("quince")), Snapshot("2026-12-18T03:15:00", listOf("quince")))), listOf("mango"))
        compose.setContent { SnapshotsScreen("papaya", Shown(value = found), false, {}, onRestoreAll = { all++ }) { _, _ -> } }
        compose.onNodeWithText("Restore all…").performClick()
        compose.onNodeWithText("cloud: 2026-12-19 03:15").assertExists()
        assertEquals(0, all)
        compose.onNodeWithText("Restore all").performClick()
        assertEquals(1, all)
    }

    @Test
    fun aBackupMachineThatDidNotAnswerIsNoNoneYet() {
        compose.setContent { SnapshotsScreen("papaya", Shown(value = Snapshots("papaya", emptyMap(), listOf("mango"))), false, {}) { _, _ -> } }
        compose.onAllNodesWithText("No backups yet", substring = true).assertCountEquals(0)
        compose.onNodeWithText("Try again").assertExists()
    }

    @Test
    fun retryAsksFirstWhereTheControlNodeSaysSo() {
        val skipped = mutableListOf<Boolean>()
        val job = Job("20261220-100000-a1", "restore", listOf("papaya"), "pixel", "failed", "vault", retry = Retry(listOf("papaya"), emptyList(), "Restore vault?"), retrySaid = true)
        compose.setContent { JobScreen(Followed(job.id, job, state = "failed"), job.id, {}, {}, onAgainById = { skipped += it }) }
        compose.onNodeWithText("Retry").performClick()
        assertEquals(emptyList<Boolean>(), skipped)
        compose.onNodeWithText("Restore vault?").assertExists()
        compose.onNodeWithText("Yes").performClick()
        assertEquals(listOf(false), skipped)
    }
}
