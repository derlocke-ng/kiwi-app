package io.github.derlocke_ng.kiwi

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import io.github.derlocke_ng.kiwi.ui.KiwiApp
import io.github.derlocke_ng.kiwi.ui.theme.KiwiTheme
import java.io.File

// A FragmentActivity: the fingerprint and screen lock prompt needs one.
class MainActivity : FragmentActivity() {
    private val model: SessionViewModel by viewModels()
    private var leftAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        keepCrashes(File(filesDir, CRASH_FILE))
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            KiwiTheme {
                KiwiApp(model)
            }
        }
        if (savedInstanceState == null) takeLink(intent)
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
        if (intent.getStringExtra(OPEN) == OPEN_VPN) {
            model.openVpn()
            return
        }
        if (intent.action == Intent.ACTION_SEND) {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: sharedFile(intent)
            if (text != null) model.offerShared(text)
            return
        }
        val data = intent.takeIf { it.action == Intent.ACTION_VIEW }?.dataString ?: return
        if (data.startsWith("kiwi://")) model.offerLink(data)
    }

    /** A shared file's text: a config or a link file is a few KB; more is no such thing. */
    private fun sharedFile(intent: Intent): String? {
        @Suppress("DEPRECATION")
        val uri = (if (android.os.Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, android.net.Uri::class.java) else intent.getParcelableExtra(Intent.EXTRA_STREAM)) ?: return null
        return runCatching {
            contentResolver.openInputStream(uri)?.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8192)
                while (out.size() < 64 * 1024) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                }
                out.toByteArray().decodeToString()
            }
        }.getOrNull()
    }

    override fun onStop() {
        super.onStop()
        leftAt = SystemClock.elapsedRealtime()
        model.foreground(false)
    }

    override fun onStart() {
        super.onStart()
        // out of sight for a while: locked again
        if (leftAt != 0L && SystemClock.elapsedRealtime() - leftAt > LOCK_AFTER_MS) model.lock()
        leftAt = 0L
        model.foreground(true)
    }

    companion object {
        /** What the tile asks Kiwi to open. */
        const val OPEN = "open"
        const val OPEN_VPN = "vpn"

        /** In the app's own files: what the app said when it last stopped by itself. */
        const val CRASH_FILE = "crash.txt"
        private const val LOCK_AFTER_MS = 5 * 60 * 1000L
        private var keeping = false

        /** Before the app stops over an error, write the error down: the next start shows it. */
        private fun keepCrashes(file: File) {
            if (keeping) return
            keeping = true
            val before = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, error ->
                runCatching { file.writeText(Log.getStackTraceString(error).take(6000)) }
                before?.uncaughtException(thread, error)
            }
        }
    }
}
