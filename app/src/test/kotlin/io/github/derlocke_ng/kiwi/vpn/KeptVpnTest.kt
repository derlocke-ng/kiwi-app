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
}
