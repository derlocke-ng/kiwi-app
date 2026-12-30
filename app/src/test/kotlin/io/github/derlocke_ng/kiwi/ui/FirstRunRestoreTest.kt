package io.github.derlocke_ng.kiwi.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import io.github.derlocke_ng.kiwi.FirstRunState
import io.github.derlocke_ng.kiwi.core.FirstRun
import io.github.derlocke_ng.kiwi.core.Starter
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h1600dp-420dpi")
class FirstRunRestoreTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun theAnswersComeBackAfterAndroidEndedKiwi() {
        val json = Json.parseToJsonElement(javaClass.getResource("/setup/steps.json")!!.readText()) as JsonObject
        val form = FirstRun.formOf(json).let { f -> f.copy(steps = f.steps.filter { it.id == "backups" }) }
        // the view model reads the form again after a restart: an equal one, not the same object
        var state by androidx.compose.runtime.mutableStateOf(FirstRunState(starter = Starter("https://192.168.1.30", ByteArray(32)), form = form))
        val tester = StateRestorationTester(compose)
        tester.setContent { FirstRunScreen(state, "Pixel 9", {}, {}, { _, _, _, _, _ -> }, { _, _, _ -> }, {}, {}) }
        compose.onNode(hasText("Offsite URL", substring = true) and hasSetTextAction()).performTextInput("sftp://backup.example.org")
        compose.onNode(hasText("Setup code", substring = true) and hasSetTextAction()).performTextInput("ABCD-1234")

        tester.emulateSavedInstanceStateRestore()
        state = state.copy(form = form.copy())

        compose.onNodeWithText("sftp://backup.example.org").assertExists()
        // the setup code opens the machine: never kept, typed again
        compose.onNodeWithText("ABCD-1234").assertDoesNotExist()
    }
}
