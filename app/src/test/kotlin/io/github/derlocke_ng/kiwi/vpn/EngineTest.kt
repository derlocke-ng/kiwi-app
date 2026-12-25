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
        // at home one peer has all of it: a range inside another one says nothing more
        assertEquals(home, Engine.shape(config("10.8.0.53", "0.0.0.0/0", "10.8.0.2/32")))
    }

    @Test
    fun `nothing goes beside a full tunnel, however many masters there are`() {
        assertTrue(Engine.goesBeside(listOf("10.8.0.0/16", "10.9.0.0/16")))
        // IPv4 alone led into it: IPv6 stays shut, it does not go its own way
        assertTrue(!Engine.goesBeside(listOf("0.0.0.0/0")))
        assertTrue(!Engine.goesBeside(listOf("0.0.0.0/0", "::/0", "10.8.0.0/16")))
    }

    @Test
    fun `a tunnel behind the same interface starts without keepalives, and is asked where it leads`() {
        val go = "private_key=cc\npublic_key=aa\nallowed_ip=10.8.0.1/32\npersistent_keepalive_interval=25\npublic_key=bb\npersistent_keepalive_interval=25\n"
        assertEquals("private_key=cc\npublic_key=aa\nallowed_ip=10.8.0.1/32\npublic_key=bb\n", Engine.held(go))

        val a = "A".repeat(43) + "="
        val b = "B".repeat(42) + "A="
        fun config(first: String, second: String) = com.wireguard.config.Config.parse(
            "[Interface]\nPrivateKey = $a\nAddress = 10.8.5.4/16\n[Peer]\nPublicKey = $a\nAllowedIPs = $first\n[Peer]\nPublicKey = $b\nAllowedIPs = $second\n".byteInputStream(),
        )
        val dns = java.net.InetAddress.getByName("10.8.0.53")
        assertEquals(b, Engine.leads(config("10.8.0.1/32", "10.8.0.2/32, 10.8.0.0/16"), dns))
        assertEquals(a, Engine.leads(config("10.8.0.0/26", "10.8.0.0/16, 0.0.0.0/0"), dns))
        assertEquals(null, Engine.leads(config("10.8.0.1/32", "10.9.0.0/16"), dns))
    }
}
