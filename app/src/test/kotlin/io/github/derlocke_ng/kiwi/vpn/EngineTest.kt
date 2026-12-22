package io.github.derlocke_ng.kiwi.vpn

import com.wireguard.android.backend.GoBackend
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier

/** Kiwi calls wireguard-go as the WireGuard library does: a new version of it must still have these, or the VPN fails. */
class EngineTest {
    @Test
    fun `the library still has wireguard-go's functions as Kiwi calls them`() {
        val int = Int::class.javaPrimitiveType!!
        val text = String::class.java
        for ((name, types, gives) in listOf(
            Triple("wgTurnOn", arrayOf(text, int, text), int),
            Triple("wgTurnOff", arrayOf(int), Void.TYPE),
            Triple("wgGetSocketV4", arrayOf(int), int),
            Triple("wgGetSocketV6", arrayOf(int), int),
            Triple("wgGetConfig", arrayOf(int), text),
        )) {
            val m = GoBackend::class.java.getDeclaredMethod(name, *types)
            assertEquals(name, gives, m.returnType)
            assertTrue(name, Modifier.isStatic(m.modifiers) && Modifier.isNative(m.modifiers))
        }
    }

    @Test
    fun `Android's interface stays where only what is behind it changes`() {
        val key = "A".repeat(43) + "="
        fun config(dns: String, first: String, second: String, port: Int = 51820) = com.wireguard.config.Config.parse(
            """
            [Interface]
            PrivateKey = $key
            Address = 10.8.5.4/16
            DNS = $dns

            [Peer]
            PublicKey = $key
            AllowedIPs = $first
            Endpoint = 203.0.113.7:$port

            [Peer]
            PublicKey = ${"B".repeat(42)}A=
            AllowedIPs = $second
            Endpoint = 203.0.113.9:51820
            """.trimIndent().byteInputStream(),
        )
        val home = Engine.shape(config("10.8.0.53", "10.8.0.1/32, 10.8.0.0/16, 0.0.0.0/0", "10.8.0.2/32"))
        assertEquals(home, Engine.shape(config("10.8.0.53", "10.8.0.1/32", "10.8.0.2/32, 10.8.0.0/16, 0.0.0.0/0", port = 51821)))
        // another name server, or less led into it: Android has to be told
        assertTrue(home != Engine.shape(config("10.8.0.2", "10.8.0.1/32, 10.8.0.0/16, 0.0.0.0/0", "10.8.0.2/32")))
        assertTrue(home != Engine.shape(config("10.8.0.53", "10.8.0.1/32, 10.8.0.0/16", "10.8.0.2/32")))
    }

    @Test
    fun `no master has a keepalive where everything goes through one of them`() {
        val a = "public_key=aa\nallowed_ip=10.8.0.1/32\nendpoint=203.0.113.7:51820\npersistent_keepalive_interval=25\n"
        val b = "public_key=bb\nallowed_ip=10.8.0.2/32\nallowed_ip=0.0.0.0/0\nendpoint=203.0.113.9:51820\npersistent_keepalive_interval=25\n"
        val head = "private_key=cc\nreplace_peers=true\n"
        assertEquals((head + a + b).replace("persistent_keepalive_interval=25\n", ""), Engine.held(head + a + b))
        // a split tunnel: its masters are reached beside it, so nothing is held
        assertEquals(head + a, Engine.held(head + a))
    }
}
