package io.github.derlocke_ng.kiwi.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.derlocke_ng.kiwi.BackupFolder
import io.github.derlocke_ng.kiwi.BackupLook
import io.github.derlocke_ng.kiwi.core.BackupAsk
import io.github.derlocke_ng.kiwi.core.Places
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h1600dp-420dpi")
class BackupScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val none = PlaceWays({ _, _, _ -> }, { _, _, _, _ -> }, {}, {}, {}, {})
    private fun folder(name: String) = BackupFolder(1, BackupAsk("/api/machines/papaya/backups/ls", "{}"), Places.of(Json.parseToJsonElement(javaClass.getResource("/places/$name.json")!!.readText()) as JsonObject)!!)

    @Test
    fun `a folder opens by a tap, a file is ticked, and both go into one ZIP`() {
        var look by mutableStateOf(BackupLook(listOf(folder("backup_files"))))
        val opened = mutableListOf<Pair<BackupAsk, Boolean>>()
        var got = Triple("", "", "")
        var sized = false
        compose.setContent {
            BackupScreen(look, BackupWays(open = { a, d -> opened += a to d }, tick = { at, t -> look = look.with(at = at, ticked = t) }, download = { p, q, l, s -> got = Triple(p, q, l); sized = s }), none, fetching = false)
        }
        compose.onNodeWithText("Holiday Norway").performScrollTo().performClick()
        assertTrue(opened.single().second && "\"Holiday Norway\"]" in opened.single().first.q)
        compose.onNodeWithText("Changed").performScrollTo().performClick()
        compose.onNodeWithText("Name").performClick()
        assertTrue(!opened.last().second && "\"sort\":\"name\"" in opened.last().first.q)

        compose.onNodeWithText("VID_2069.mp4").performScrollTo().performClick()
        compose.onNodeWithText("182 MB").assertExists()
        compose.onNodeWithText("Download").performClick()
        assertEquals("/api/machines/papaya/backups/download" to "VID_2069.mp4", got.first to got.third)
        assertTrue(got.second, got.second.endsWith("\"names\":[\"VID_2069.mp4\"]}"))

        assertTrue(sized)

        compose.onNodeWithContentDescription("Select Holiday Norway").performScrollTo().performClick()
        compose.onNodeWithText("182 MB · 1 folder").assertExists()
        compose.onNodeWithText("Download as ZIP").performClick()
        // (a folder's size nobody knows yet)
        assertEquals("Photos.zip" to false, got.third to sized)
        assertTrue(got.second, got.second.endsWith("\"names\":[\"VID_2069.mp4\",\"Holiday Norway\"]}"))
        compose.onNodeWithText("Clear").performClick()
        compose.onNodeWithText("Download as ZIP").assertDoesNotExist()
        assertEquals(2, opened.size)
    }

    @Test
    fun `a download that runs is waited for, and a tick of another folder is not this one's`() {
        val here = folder("backup_files").answer.place!!.objs("parts").first().o("here").toString()
        var look by mutableStateOf(BackupLook(listOf(folder("backup_files")), at = here, ticked = mapOf("\"VID_2069.mp4\"" to 182_000_000L)))
        compose.setContent { BackupScreen(look, BackupWays(), none, fetching = true) }
        compose.onNodeWithText("Download").assertIsNotEnabled()
        look = look.with(at = "elsewhere")
        compose.waitForIdle()
        compose.onNode(hasText("Download")).assertDoesNotExist()
    }
}
