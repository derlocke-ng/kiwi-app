package io.github.derlocke_ng.kiwi.vpn

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import io.github.derlocke_ng.kiwi.FakeSealer
import io.github.derlocke_ng.kiwi.core.KiwiException
import io.github.derlocke_ng.kiwi.core.Problem
import io.github.derlocke_ng.kiwi.core.VpnKept
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.util.Base64

/** The VPN kept on the phone outlives a moment in which it cannot be read. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class KeptVpnTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val file get() = File(folder.root, "vpn.bin")

    private fun key(n: Int): String = Base64.getEncoder().encodeToString(ByteArray(32) { (it + n).toByte() })
    private fun config(n: Int) = "[Interface]\nPrivateKey = ${key(n)}\nAddress = 10.8.0.$n/32\n\n[Peer]\nPublicKey = ${key(99)}\nAllowedIPs = 10.8.0.0/16\nEndpoint = 203.0.113.7:51820\n"

    /** Runs [what] as a screen does, the main thread going on meanwhile. */
    private fun onMain(what: suspend () -> Unit) {
        var done = false
        CoroutineScope(Dispatchers.Main).launch { what(); done = true }
        until { done }
    }

    private fun until(what: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (!what()) {
            check(System.currentTimeMillis() < end) { "waited too long" }
            shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(50))
            Thread.sleep(5)
        }
    }

    @Test
    fun `a join that fails leaves a VPN that could not be read where it is`() {
        val sealer = FakeSealer()
        VpnStore(file, sealer).write(VpnKept(config(5), name = "pixel", sum = "s"))
        val rests = file.readBytes()
        sealer.busy = Int.MAX_VALUE
        val vpn = KiwiVpn(app, VpnStore(file, sealer))
        until { vpn.loaded }
        assertEquals(Problem.KeptUnread, vpn.seen.problem)
        onMain {
            // as SessionViewModel.join does with a phone's one code, even where it did not stop at `unread`
            val before = vpn.keptNow()
            assertTrue(vpn.unread)
            assertFalse(vpn.use(config(6), "pixel-join"))
            vpn.restore(before)
        }
        // what restore began goes on by itself
        until { !vpn.seen.busy }
        assertTrue("deleted", file.isFile)
        assertArrayEquals(rests, file.readBytes())
        assertFalse("its key deleted", sealer.gone)
        sealer.busy = 0
        assertEquals("pixel", VpnStore(file, sealer).read()?.name)
    }

    @Test
    fun `a VPN that could not be read at the start is read again by itself`() {
        val sealer = FakeSealer()
        VpnStore(file, sealer).write(VpnKept(config(5), name = "pixel", sum = "s"))
        sealer.busy = 2
        val vpn = KiwiVpn(app, VpnStore(file, sealer))
        until { vpn.loaded }
        assertTrue(vpn.seen.unread && !vpn.seen.has)
        until { vpn.seen.has }
        assertEquals("pixel", vpn.seen.name)
        assertFalse(vpn.seen.unread)
        assertNull(vpn.seen.problem)
    }

    @Test
    fun `a key made for a place and not used yet is not made again over it`() {
        val sealer = FakeSealer()
        val vpn = KiwiVpn(app, VpnStore(file, sealer))
        until { vpn.loaded }
        val made = vpn.keyFor("pixel")
        sealer.busy = 1
        assertEquals(Problem.KeptUnread, assertThrows(KiwiException::class.java) { vpn.keyFor("pixel") }.problem)
        assertEquals(made, vpn.keyFor("pixel"))
    }

    @Test
    fun `one sealed by a key that is gone is no more in the way, and an owner's own removal removes`() {
        val sealer = FakeSealer()
        VpnStore(file, sealer).write(VpnKept(config(5), name = "pixel"))
        sealer.gone = true
        val store = VpnStore(file, sealer)
        assertNull(store.read())
        assertFalse(store.unreadable)
        store.write(VpnKept(config(6), name = "new"))
        sealer.gone = false
        assertEquals("new", store.read()?.name)
        store.forget()
        assertFalse(file.exists())
    }

    /** A tunnel that comes up with every config but those it is told to refuse, the one before running on then. */
    private class Refusing(private val onChange: (Boolean) -> Unit) : Tunnels {
        var refuse: (String) -> Boolean = { false }
        var running: String? = null
        override val unasked = false
        override fun up(text: String) {
            if (refuse(text)) throw com.wireguard.android.backend.BackendException(com.wireguard.android.backend.BackendException.Reason.TUN_CREATION_ERROR)
            running = text
            onChange(true)
        }
        override fun down() { running = null; onChange(false) }
        override fun stats(): Map<String, io.github.derlocke_ng.kiwi.core.PeerStats> = emptyMap()
        override fun blocks(): Boolean? = null
        override fun alwaysOn(): Boolean? = null
        override fun dialled(host: String): String? = null
        override fun moved(host: String, address: String) = false
        override fun anew() = false
    }

    @Test
    fun `a change that cannot start shows the tunnel that runs on, and why, until it can`() {
        var tunnel: Refusing? = null
        val vpn = KiwiVpn(app, VpnStore(file, FakeSealer())) { Refusing(it).also { made -> tunnel = made } }
        until { vpn.loaded }
        vpn.take(config(5), "pixel")
        until { vpn.seen.has && !vpn.seen.busy }
        vpn.switch(true)
        until { vpn.seen.on && !vpn.seen.busy }
        assertEquals(listOf("10.8.0.5"), vpn.seen.addresses)
        // the control node's new config (another address) cannot start: the one before runs on, and is what is shown
        tunnel!!.refuse = { "10.8.0.6" in it }
        vpn.take(config(6), "pixel")
        until { !vpn.seen.busy && vpn.seen.problem != null }
        assertTrue("10.8.0.5" in tunnel!!.running.orEmpty())
        assertTrue(vpn.seen.on)
        assertEquals(listOf("10.8.0.5"), vpn.seen.addresses)
        assertEquals(Problem.VpnFailed, vpn.seen.problem)
        // anything else kept meanwhile (the network's domain, after a login) keeps both
        vpn.domainIs("papaya.home")
        until { !vpn.seen.busy }
        assertEquals("10.8.0.5", vpn.sourceTo("10.8.0.1"))
        assertEquals(listOf("10.8.0.5"), vpn.seen.addresses)
        assertEquals(Problem.VpnFailed, vpn.seen.problem)
        // the new config is the one kept: tried again, it starts, and is shown
        tunnel!!.refuse = { false }
        vpn.switch(true)
        until { !vpn.seen.busy && vpn.seen.problem == null }
        assertTrue("10.8.0.6" in tunnel!!.running.orEmpty())
        assertEquals(listOf("10.8.0.6"), vpn.seen.addresses)
        vpn.switch(false)
        until { !vpn.seen.on && !vpn.seen.busy }
    }

    /** A tunnel with one master that had a session and now says nothing, whatever is sent; shaken hands anew, it starts at nought. */
    private class Silent(private val key: String, private val onChange: (Boolean) -> Unit) : Tunnels {
        var sent = 1_000L
        var heard: Long? = 1L
        var anew = 0
        override val unasked = false
        override fun up(text: String) = onChange(true)
        override fun down() = onChange(false)
        override fun stats() = mapOf(key to io.github.derlocke_ng.kiwi.core.PeerStats(if (heard == null) 0L else 9_000L, sent, heard)).also { sent += 300 }
        override fun blocks(): Boolean? = null
        override fun alwaysOn(): Boolean? = null
        override fun dialled(host: String): String? = null
        override fun moved(host: String, address: String) = false
        override fun anew(): Boolean { anew++; heard = null; sent = 0; onChange(true); return true }
    }

    @Test
    fun `a master silent while the phone is used has its handshake made anew, once`() {
        val cm = app.getSystemService(android.net.ConnectivityManager::class.java)
        val reaches = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance()
        shadowOf(reaches).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, reaches)
        var tunnel: Silent? = null
        val vpn = KiwiVpn(app, VpnStore(file, FakeSealer())) { Silent(key(99), it).also { made -> tunnel = made } }
        until { vpn.loaded }
        vpn.take(config(5).replace("/32\n", "/32\nDNS = 10.8.0.1\n"), "pixel")
        until { vpn.seen.has && !vpn.seen.busy }
        vpn.switch(true)
        until { vpn.seen.on && !vpn.seen.busy }
        vpn.used()
        until { tunnel!!.anew == 1 }
        // still silent for two minutes, with no session by now: nothing more is tried
        repeat(240) { shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(500)); Thread.sleep(2) }
        assertEquals(1, tunnel!!.anew)
        vpn.switch(false)
        until { !vpn.seen.on && !vpn.seen.busy }
    }

    @Test
    fun `a VPN Android no longer allows is told once, until it is up again`() {
        val notes = shadowOf(app.getSystemService(android.app.NotificationManager::class.java))
        fun started() = KiwiVpn(app, VpnStore(file, FakeSealer())) { Refusing(it) }.also { vpn -> until { vpn.settled.isCompleted } }
        VpnStore(file, FakeSealer()).write(VpnKept(config(5), name = "pixel", on = true))
        try {
            org.robolectric.shadows.ShadowVpnService.setPrepareResult(android.content.Intent("allow"))
            val vpn = started()
            assertEquals(Problem.VpnNotAllowed, vpn.seen.problem)
            assertFalse(vpn.seen.on)
            assertEquals(1, notes.size())
            // the phone starts again, the note wiped away: its owner knows
            app.getSystemService(android.app.NotificationManager::class.java).cancelAll()
            started()
            assertEquals(0, notes.size())
            // allowed and up; then forgotten anew: told anew
            org.robolectric.shadows.ShadowVpnService.setPrepareResult(null)
            val up = started()
            until { up.seen.on }
            org.robolectric.shadows.ShadowVpnService.setPrepareResult(android.content.Intent("allow"))
            started()
            assertEquals(1, notes.size())
            // up again: the note goes
            org.robolectric.shadows.ShadowVpnService.setPrepareResult(null)
            val again = started()
            until { again.seen.on }
            assertEquals(0, notes.size())
        } finally {
            org.robolectric.shadows.ShadowVpnService.setPrepareResult(null)
        }
        // switched off by its owner: nothing to tell
        VpnStore(file, FakeSealer()).write(VpnKept(config(5), name = "pixel", on = false))
        org.robolectric.shadows.ShadowVpnService.setPrepareResult(android.content.Intent("allow"))
        started()
        org.robolectric.shadows.ShadowVpnService.setPrepareResult(null)
        assertEquals(0, notes.size())
    }
}
