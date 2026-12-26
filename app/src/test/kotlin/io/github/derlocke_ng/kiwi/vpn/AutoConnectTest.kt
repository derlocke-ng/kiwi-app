package io.github.derlocke_ng.kiwi.vpn

import android.app.Application
import android.content.ComponentName
import android.content.ContextWrapper
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import io.github.derlocke_ng.kiwi.FakeSealer
import io.github.derlocke_ng.kiwi.core.Home
import io.github.derlocke_ng.kiwi.core.VpnKept
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.util.Base64

/** Auto-connect that the phone did not let start is said, and starts again once Kiwi is opened. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class AutoConnectTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val app: Application = ApplicationProvider.getApplicationContext()

    private fun key(n: Int): String = Base64.getEncoder().encodeToString(ByteArray(32) { (it + n).toByte() })
    private val config = "[Interface]\nPrivateKey = ${key(5)}\nAddress = 10.8.0.5/32\n\n[Peer]\nPublicKey = ${key(99)}\nAllowedIPs = 10.8.0.0/16\nEndpoint = 203.0.113.7:51820\n"

    private fun until(what: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (!what()) {
            check(System.currentTimeMillis() < end) { "waited too long" }
            shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(50))
            Thread.sleep(5)
        }
    }

    /** As Android 12 and newer answer a start from the background. */
    private val background = object : ContextWrapper(app) {
        override fun startForegroundService(service: Intent): ComponentName = throw IllegalStateException("ForegroundServiceStartNotAllowedException")
    }

    @After
    fun off() = AutoService.stop(app)

    @Test
    fun `a start the phone refused is said, and opening Kiwi starts it`() {
        val file = File(folder.root, "vpn.bin")
        VpnStore(file, FakeSealer()).write(VpnKept(config, name = "pixel", home = Home("control.papaya.home", "pem")))
        val vpn = KiwiVpn(app, VpnStore(file, FakeSealer()))
        until { vpn.loaded && vpn.seen.auto }
        assertEquals(AutoService.State.Starting, AutoService.state)
        assertFalse(vpn.seen.autoRefused)

        AutoService.start(background)
        assertEquals(AutoService.State.Refused, AutoService.state)
        until { vpn.seen.autoRefused }

        vpn.inSight()
        assertEquals(AutoService.State.Starting, AutoService.state)
        until { !vpn.seen.autoRefused }
        val service = Robolectric.buildService(AutoService::class.java).create()
        assertEquals(AutoService.State.Watching, AutoService.state)
        // watching already: opening Kiwi again starts nothing
        shadowOf(app).clearStartedServices()
        vpn.inSight()
        assertTrue(shadowOf(app).nextStartedService == null)
        service.destroy()
        assertEquals(AutoService.State.Off, AutoService.state)
    }
}
