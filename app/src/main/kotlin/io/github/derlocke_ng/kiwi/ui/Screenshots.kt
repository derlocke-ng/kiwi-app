package io.github.derlocke_ng.kiwi.ui

import android.content.Context
import android.view.Window
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import java.util.WeakHashMap

/**
 * What keeps Kiwi's window out of screenshots, recordings and the list of recent apps: the owner's setting for all
 * of Kiwi ([block]), and each screen that shows a secret while it is there ([KeepOutOfScreenshots]). One of them
 * ending never opens the window while another still holds it.
 */
internal object Screenshots {
    private val held = WeakHashMap<Window, Int>()
    private val blocked = WeakHashMap<Window, Boolean>()

    private fun prefs(context: Context) = context.getSharedPreferences("screenshots", Context.MODE_PRIVATE)

    /** The owner's setting (More, Kiwi lock): off until it is turned on. */
    fun isBlocked(context: Context): Boolean = prefs(context).getBoolean("block", false)

    fun setBlocked(context: Context, on: Boolean) = prefs(context).edit().putBoolean("block", on).apply()

    fun block(window: Window, on: Boolean) {
        blocked[window] = on
        show(window)
    }

    fun hold(window: Window) {
        held[window] = (held[window] ?: 0) + 1
        show(window)
    }

    fun letGo(window: Window) {
        held[window] = ((held[window] ?: 0) - 1).coerceAtLeast(0)
        show(window)
    }

    /**
     * Kiwi has a lock ([has]): Android's list of recent apps shows no picture of what stood behind it. Android 13 and newer have
     * a word for that alone; before, the window is held while Kiwi is not in front ([front]), as Android takes the picture then.
     */
    fun behindLock(activity: android.app.Activity, has: Boolean, front: Boolean) {
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            activity.setRecentsScreenshotEnabled(!has)
            return
        }
        val window = activity.window
        val cover = has && !front
        if (cover == (covered[window] == true)) return
        covered[window] = cover
        if (cover) hold(window) else letGo(window)
    }

    private val covered = WeakHashMap<Window, Boolean>()

    private fun show(window: Window) {
        if (blocked[window] == true || (held[window] ?: 0) > 0) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}

/** Whether a page asks who is there: a password is typed on it (the control page's, a service's, the accounts'). */
internal fun asksForLogin(url: String): Boolean {
    val path = runCatching { java.net.URI(url).path }.getOrNull().orEmpty()
    return path.split('/').any { it == "login" || it == "signin" }
}

/** While this is shown, Kiwi's window stays out of screenshots: a password, a code or a key is on it. */
@Composable
internal fun KeepOutOfScreenshots() {
    // (not where it is only drawn: a picture has no window to keep)
    val window = LocalActivity.current?.window?.takeUnless { LocalInspectionMode.current }
    // a dialog has a window of its own, which looked at Kiwi's only as it opened: before this holds that one
    val dialog = (LocalView.current.parent as? DialogWindowProvider)?.window?.takeUnless { LocalInspectionMode.current }
    DisposableEffect(window, dialog) {
        val both = listOfNotNull(window, dialog)
        both.forEach(Screenshots::hold)
        onDispose { both.forEach(Screenshots::letGo) }
    }
}
