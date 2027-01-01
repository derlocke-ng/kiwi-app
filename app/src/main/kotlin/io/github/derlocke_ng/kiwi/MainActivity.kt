package io.github.derlocke_ng.kiwi

import android.content.Intent
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import androidx.lifecycle.lifecycleScope
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import io.github.derlocke_ng.kiwi.ui.KiwiApp
import io.github.derlocke_ng.kiwi.ui.Screenshots
import io.github.derlocke_ng.kiwi.ui.theme.KiwiTheme
import java.io.File

// A FragmentActivity: the fingerprint and screen lock prompt needs one.
class MainActivity : FragmentActivity() {
    private val model: SessionViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        atStart { keepCrashes(File(filesDir, CRASH_FILE)) }
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // the window's flag before its first frame; and the model, which finds what Kiwi keeps
        atStart {
            Screenshots.block(window, Screenshots.isBlocked(this))
            model
        }
        setContent {
            KiwiTheme {
                // under every screen: one that draws no ground of its own had black words on the window's grey
                Surface(Modifier.fillMaxSize()) { KiwiApp(model) }
                // Kiwi was ended out of sight, and is found locked only after it has the focus
                androidx.compose.runtime.LaunchedEffect(model.session is Session.Locked) {
                    if (model.session is Session.Locked && hasWindowFocus()) io.github.derlocke_ng.kiwi.ui.forgetCopied(this@MainActivity)
                }
                // joined, or left the network, while it is looked at
                androidx.compose.runtime.LaunchedEffect(model.session is Session.Out || model.session is Session.Visiting) {
                    if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) behindLock(true)
                }
            }
        }
        // a task brought back from Recents carries its first intent again: no old link or share taken twice
        if (savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) takeLink(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        takeLink(intent)
    }

    /**
     * A kiwi:// link (a controller invite, a phone's one code) goes to joining; something shared
     * into Kiwi (an invite, a VPN config, a link file) where it belongs; the tile's tap to the VPN.
     */
    private fun takeLink(intent: Intent?) {
        intent ?: return
        // taken once: an invite or a one-time VPN key does not stay with the activity
        setIntent(Intent(this, MainActivity::class.java))
        if (intent.getStringExtra(OPEN) == OPEN_VPN) {
            model.openVpn()
            return
        }
        // a note of a machine waiting for unlock: its page, once Kiwi is open
        // a note of something odd: the audit log, where it stands with the rest of that day
        if (intent.getStringExtra(OPEN) == OPEN_LOG) {
            model.openLog()
            return
        }
        if (intent.getStringExtra(OPEN) == OPEN_MACHINE) {
            intent.getStringExtra(MACHINE)?.let(model::openMachine)
            return
        }
        if (intent.getStringExtra(OPEN) == OPEN_DESKTOP) {
            intent.getStringExtra(MACHINE)?.let(model::openDesktop)
            return
        }
        if (intent.action == Intent.ACTION_SEND) {
            // a shared file is read away from the screen's thread: a slow or endless one never freezes Kiwi
            lifecycleScope.launch {
                val text = withContext(Dispatchers.IO) { sharedFile(intent) } ?: intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
                if (text != null) model.offerShared(text)
            }
            return
        }
        val data = intent.takeIf { it.action == Intent.ACTION_VIEW }?.dataString ?: return
        if (data.startsWith("kiwi://")) model.offerLink(data)
    }

    /** A shared file's text: a config or a link file is a few KB; more is no such thing. */
    private fun sharedFile(intent: Intent): String? {
        @Suppress("DEPRECATION")
        val uri = (if (android.os.Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, android.net.Uri::class.java) else intent.getParcelableExtra(Intent.EXTRA_STREAM)) ?: return null
        return SHARED.text { contentResolver.openInputStream(uri) }
    }

    // (what is not known yet, as Kiwi starts, counts as a lock)
    private fun behindLock(front: Boolean) = Screenshots.behindLock(this, model.session !is Session.Out && model.session !is Session.Visiting, front)

    override fun onPause() {
        behindLock(false)
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        behindLock(true)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // (locked while it was out of sight: only now does Android say whose the copy is)
        if (hasFocus && model.session is Session.Locked) io.github.derlocke_ng.kiwi.ui.forgetCopied(this)
    }

    override fun onStop() {
        super.onStop()
        // kept by the model: a new activity (dark theme at night, another wallpaper) still knows it
        model.leftAt = SystemClock.elapsedRealtime()
        model.foreground(false)
    }

    override fun onStart() {
        super.onStart()
        // out of sight for a while: locked again
        if (model.leftAt != 0L && model.goneTooLong(SystemClock.elapsedRealtime() - model.leftAt)) model.lock(Session.Why.Idle)
        model.leftAt = 0L
        model.foreground(true)
    }

    companion object {
        private const val MAX_SHARED = 64 * 1024

        /** One for all of Kiwi: each share may come with an activity of its own. */
        private val SHARED = SharedRead(MAX_SHARED)

        /** What the tile asks Kiwi to open. */
        const val OPEN = "open"
        const val OPEN_VPN = "vpn"
        const val OPEN_MACHINE = "machine"
        const val OPEN_DESKTOP = "desktop"
        const val OPEN_LOG = "log"
        const val MACHINE = "name"

        /** In the app's own files: what the app said when it last stopped by itself. */
        const val CRASH_FILE = "crash.txt"
        private var keeping = false

        /** Before the app stops over an error, write the error down: the next start shows it. */
        private fun keepCrashes(file: File) {
            if (keeping) return
            keeping = true
            val before = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, error ->
                runCatching { file.writeText(crashText(error)) }
                before?.uncaughtException(thread, error)
            }
        }
    }
}

/**
 * What is kept of a crash: which error, and where in the code. Never its message: that may name an address, a machine or a
 * piece of an answer, and this text rests in the clear and is there to be passed on.
 */
internal fun crashText(error: Throwable): String = buildString {
    var e: Throwable? = error
    var depth = 0
    while (e != null && depth++ < 6) {
        if (depth > 1) append("Caused by: ")
        appendLine(e.javaClass.name)
        e.stackTrace.take(40).forEach { appendLine("\tat $it") }
        e = e.cause.takeIf { it !== e }
    }
}.take(6000)
