package io.github.derlocke_ng.kiwi.ui

import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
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
        // with the clock held, a change is seen only once it is said and time goes on
        fun turn(to: Boolean, ms: Long) {
            compose.runOnUiThread { on = to }
            Snapshot.sendApplyNotifications()
            compose.mainClock.advanceTimeBy(ms)
        }
        compose.mainClock.advanceTimeBy(100)
        assertFalse(view.keepScreenOn)
        turn(true, 1_000)
        assertTrue(view.keepScreenOn)
        compose.mainClock.advanceTimeBy(6_000)
        assertFalse(view.keepScreenOn)
        // another wait is a new one
        turn(false, 100)
        turn(true, 100)
        assertTrue(view.keepScreenOn)
        turn(false, 100)
        assertFalse(view.keepScreenOn)
    }
}
