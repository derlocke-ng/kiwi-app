package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

/** One scan for every code of a Kiwi network. */
class ScannedTest {
    private val mark = "4029c9df3467d46d43962419a407be6f"
    private fun key(n: Int) = Base64.getEncoder().encodeToString(ByteArray(32) { n.toByte() })

    @Test
    fun `each code is known for what it is`() {
        assertTrue(Scanned.of("https://control.papaya.home/#join=w4g3zvdmeeu35c2fjya7.$mark") is Scanned.Join)
        assertTrue(Scanned.of(" kiwi://control.papaya.home/#join=w4g3zvdmeeu35c2fjya7.$mark\n") is Scanned.Join)
        assertTrue(Scanned.of("https://status.papaya.home/#use=$mark") is Scanned.Use)
        val pin = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32) { 7 })
        assertTrue(Scanned.of("https://192.168.1.30:8743/#fp=$pin") is Scanned.First)
        val config = "[Interface]\nPrivateKey = ${key(1)}\nAddress = 10.10.0.7/32\n\n[Peer]\nPublicKey = ${key(2)}\nAllowedIPs = 10.10.0.0/24\nEndpoint = 192.0.2.1:51820\n"
        val vpn = Scanned.of(config)
        assertTrue(vpn is Scanned.Vpn)
        assertFalse(vpn.toString().contains(key(1)))
    }

    @Test
    fun `an old invite says why, and anything else is no code of Kiwi's`() {
        assertEquals(Scanned.No(Problem.OldInvite), Scanned.of("https://control.papaya.home/#join=w4g3zvdmeeu35c2fjya7.4029c9df"))
        for (other in listOf("https://example.org/", "https://example.org/#fp=short", "WIFI:S:home;T:WPA;P:secret;;", "hello", "")) assertNull(other, Scanned.of(other))
    }
}
