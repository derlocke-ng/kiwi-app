package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * The one header bar of the app (the owner, 13 Dec 2026: "an app inside an app"): what the screen
 * shown says in it, its title, its line and its buttons, instead of a bar of its own under it.
 */
class BarState {
    var title: String? by mutableStateOf(null)
    var sub: String by mutableStateOf("")
    var actions: (@Composable RowScope.() -> Unit)? by mutableStateOf(null)
    internal var owner: Any? by mutableStateOf(null)

    /** The screen shown now, and the title one of Kiwi's own screens gave with [Title], by the screen it is on. */
    var screen: String? by mutableStateOf(null)
    internal var own: Pair<String?, String>? by mutableStateOf(null)
    internal var ownSub: String by mutableStateOf("")

    /** Whether there is a header bar on the screen: without one a title stands on the page itself, large. */
    var there = false

    /** The menu's word for the place shown: its title until the place itself is read and says it. */
    var named: String? by mutableStateOf(null)

    /** How many parts of the shown screen have nothing to show yet ([BigLoading]). */
    internal var waiting: Int by mutableStateOf(0)

    /** What the header bar says: a place's title, else the shown screen's own, else the menu's word for it. */
    val shown: String? get() = title?.takeIf { it.isNotEmpty() } ?: own?.takeIf { it.first == screen }?.second ?: named

    /** The line under it. */
    val shownSub: String get() = if (!title.isNullOrEmpty()) sub else if (own?.first == screen) ownSub else ""
}

val LocalBar = staticCompositionLocalOf { BarState() }

/** The shown screen's title, line and buttons, in the app's header bar while it is on the screen. */
@Composable
fun ScreenBar(title: String, sub: String = "", actions: (@Composable RowScope.() -> Unit)? = null) {
    val bar = LocalBar.current
    val me = remember { Any() }
    SideEffect {
        bar.owner = me
        bar.title = title
        bar.sub = sub
        bar.actions = actions
    }
    DisposableEffect(me) {
        onDispose {
            if (bar.owner === me) {
                bar.owner = null
                bar.title = null
                bar.sub = ""
                bar.actions = null
            }
        }
    }
}
