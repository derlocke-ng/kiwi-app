package io.github.derlocke_ng.kiwi.vpn

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.ServiceConnection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.net.InetAddress

/** What brings the VPN back after a start of the phone or an update of Kiwi, where Android or a name server stands in the way. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class ServiceStartTest {
    /** Android as it is to an app in or out of sight: what was asked of it, in order. */
    private class Asked(base: Context, var refuses: Boolean) : ContextWrapper(base) {
        val said = mutableListOf<String>()

        override fun startService(service: Intent): ComponentName? {
            if (refuses) throw IllegalStateException("Not allowed to start service: app is in background")
            said += "started"
            return ComponentName(this, "x")
        }

        override fun bindService(service: Intent, conn: ServiceConnection, flags: Int): Boolean {
            said += "bound"
            return true
        }

        override fun unbindService(conn: ServiceConnection) {
            said += "let go"
        }
    }

    private fun asked(refuses: Boolean) = Asked(RuntimeEnvironment.getApplication(), refuses)

    @Test
    fun `the service is started, and where Android refuses that it is bound to until the tunnel is up`() {
        val seen = asked(refuses = false)
        ServiceStart(seen, Intent()).run { begin(); carried(); letGo() }
        assertEquals(listOf("started"), seen.said)

        val unseen = asked(refuses = true)
        val start = ServiceStart(unseen, Intent())
        start.begin()
        // the tunnel is up: Kiwi counts as in use
        unseen.refuses = false
        start.carried()
        start.letGo()
        assertEquals(listOf("bound", "started", "let go"), unseen.said)
    }

    @Test
    fun `still refused, the service is held until the tunnel goes, and never twice`() {
        val asked = asked(refuses = true)
        val start = ServiceStart(asked, Intent())
        start.begin()
        start.carried()
        assertEquals(listOf("bound"), asked.said)
        start.begin()
        assertEquals(listOf("bound", "bound", "let go"), asked.said)
        start.letGo()
        start.letGo()
        assertEquals(listOf("bound", "bound", "let go", "let go"), asked.said)
    }

    @Test
    fun `a master whose name is found nowhere holds nobody up`() {
        val begun = System.nanoTime()
        val found = Engine.found(setOf("a.example", "b.example", "six.example", "gone.example"), 700) { host ->
            when (host) {
                "a.example" -> listOf(InetAddress.getByName("2001:db8::1"), InetAddress.getByName("192.0.2.1"))
                "six.example" -> listOf(InetAddress.getByName("2001:db8::6"))
                "gone.example" -> throw java.net.UnknownHostException(host)
                // a silent name server: the question goes on far longer than anybody waits
                else -> Thread.sleep(20_000).let { emptyList() }
            }
        }
        assertEquals("192.0.2.1", found["a.example"])
        assertEquals("[2001:db8:0:0:0:0:0:6]", found["six.example"])
        assertEquals("", found["b.example"])
        assertEquals("", found["gone.example"])
        assertTrue((System.nanoTime() - begun) / 1_000_000 < 5_000)
    }
}
