package io.github.derlocke_ng.kiwi.ui

import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KeepAwakeTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun onlyWhileSomethingIsWaitedForAndNotForever() {
        var on by mutableStateOf(false)
        lateinit var view: View
        compose.mainClock.autoAdvance = false
        compose.setContent { view = LocalView.current; KeepAwake(on, forMs = 5_000) }
        compose.mainClock.advanceTimeBy(100)
        assertFalse(view.keepScreenOn)
        on = true
        compose.mainClock.advanceTimeBy(1_000)
        assertTrue(view.keepScreenOn)
        compose.mainClock.advanceTimeBy(6_000)
        assertFalse(view.keepScreenOn)
        on = false
        compose.mainClock.advanceTimeBy(100)
        on = true
        compose.mainClock.advanceTimeBy(100)
        assertTrue(view.keepScreenOn)
        on = false
        compose.mainClock.advanceTimeBy(100)
        assertFalse(view.keepScreenOn)
    }
}
