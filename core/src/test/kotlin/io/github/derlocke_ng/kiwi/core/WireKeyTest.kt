package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Base64

class WireKeyTest {
    private fun hex(text: String) = text.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    private fun b64(bytes: ByteArray) = Base64.getEncoder().encodeToString(bytes)

    @Test
    fun `the public key is X25519's, as RFC 7748 has it`() {
        val alice = b64(hex("77076d0a7318a57d3c16c17251b26645df4c2f87ebc0992ab177fba51db92c2a"))
        assertEquals(b64(hex("8520f0098930a754748b7ddcb43ef75a0dbf3a0d26381af4eba4a98eaa9b4e6a")), WireKey.publicOf(alice))
    }

    @Test
    fun `a new key is clamped as WireGuard's, and new each time`() {
        val key = Base64.getDecoder().decode(WireKey.newPrivate())
        assertEquals(32, key.size)
        assertEquals(0, key[0].toInt() and 7)
        assertEquals(64, key[31].toInt() and 192)
        assertNotEquals(WireKey.newPrivate(), WireKey.newPrivate())
    }

    @Test
    fun `an empty private key is filled with the phone's own, one that is there is kept`() {
        val mine = WireKey.newPrivate()
        val empty = "[Interface]\nPrivateKey = \nAddress = 10.8.0.5/32\n\n[Peer]\nPublicKey = x\n"
        val filled = WireKey.fill(empty, mine)
        assertEquals(mine, WireKey.privateOf(filled))
        assertEquals(empty.replace("PrivateKey = ", "PrivateKey = $mine"), filled)
        val theirs = WireKey.newPrivate()
        assertEquals(theirs, WireKey.privateOf(WireKey.fill(empty.replace("PrivateKey = ", "PrivateKey = $theirs"), mine)))
        // no line at all: under [Interface]
        assertEquals(mine, WireKey.privateOf(WireKey.fill("[Interface]\nAddress = 10.8.0.5/32\n", mine)))
        assertNull(WireKey.privateOf(empty))
    }
}
