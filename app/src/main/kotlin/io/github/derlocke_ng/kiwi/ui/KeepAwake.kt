package io.github.derlocke_ng.kiwi.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.delay

/**
 * While [on], the phone does not go dark by itself: its owner waits for a machine, and Kiwi looks for it only while it
 * is on the screen (the owner, 20 Dec 2026). For [forMs] at most: a phone left lying goes dark and locks as ever.
 */
@Composable
internal fun KeepAwake(on: Boolean, forMs: Long = 10 * 60_000L) {
    val view = LocalView.current
    var still by remember(on) { mutableStateOf(on) }
    LaunchedEffect(on) {
        if (on) {
            delay(forMs)
            still = false
        }
    }
    DisposableEffect(view, still) {
        view.keepScreenOn = still
        onDispose { view.keepScreenOn = false }
    }
}
