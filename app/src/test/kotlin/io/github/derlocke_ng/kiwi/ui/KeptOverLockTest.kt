package io.github.derlocke_ng.kiwi.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Kiwi locks itself after a while away: unlocked, the job followed is on the screen again, as in KiwiApp. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KeptOverLockTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun theJobIsThereAgainAfterTheLock() {
        var locked by mutableStateOf(false)
        var go: ((String) -> Unit)? = null
        compose.setContent {
            val kept = rememberSaveableStateHolder()
            if (locked) Text("Locked")
            else kept.SaveableStateProvider("https://control.example.internal") {
                val nav = rememberNavController()
                go = { nav.navigate(it) }
                NavHost(nav, startDestination = "home") {
                    composable("home") { Text("Home") }
                    composable("job/{id}") { Text("Job " + it.arguments?.getString("id")) }
                }
            }
        }
        compose.runOnIdle { go!!("job/42") }
        compose.onNodeWithText("Job 42").assertExists()
        locked = true
        compose.onNodeWithText("Locked").assertExists()
        locked = false
        compose.onNodeWithText("Job 42").assertExists()
    }
}
