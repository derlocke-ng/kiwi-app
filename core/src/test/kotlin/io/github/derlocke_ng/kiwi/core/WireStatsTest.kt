package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Base64

class WireStatsTest {
    private fun hex(n: Int) = (0 until 32).joinToString("") { "%02x".format((it + n) and 0xff) }
    private fun key(n: Int) = Base64.getEncoder().encodeToString(ByteArray(32) { (it + n).toByte() })

    @Test
    fun `each master's bytes and its last handshake`() {
        val text = """
            private_key=${hex(1)}
            listen_port=41234
            public_key=${hex(2)}
            preshared_key=${hex(3)}
            protocol_version=1
            endpoint=203.0.113.7:51820
            last_handshake_time_sec=1800000000
            last_handshake_time_nsec=250000000
            tx_bytes=4100
            rx_bytes=90210
            persistent_keepalive_interval=25
            allowed_ip=10.8.0.0/16
            public_key=${hex(4)}
            endpoint=[2001:db8::1]:51820
            last_handshake_time_sec=0
            last_handshake_time_nsec=0
            tx_bytes=148
            rx_bytes=0
        """.trimIndent()
        assertEquals(mapOf(key(2) to PeerStats(90210, 4100, 1_800_000_000_250L), key(4) to PeerStats(0, 148, null)), WireStats.parse(text))
        assertEquals(emptyMap<String, PeerStats>(), WireStats.parse(""))
        assertEquals(emptyMap<String, PeerStats>(), WireStats.parse("public_key=nonsense\nrx_bytes=5"))
    }
}
