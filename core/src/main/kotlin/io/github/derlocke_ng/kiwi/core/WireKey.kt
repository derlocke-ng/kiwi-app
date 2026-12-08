package io.github.derlocke_ng.kiwi.core

import org.bouncycastle.math.ec.rfc7748.X25519
import java.security.SecureRandom
import java.util.Base64

/**
 * The phone's own WireGuard key: made on the phone, the private half never leaves it; only the
 * public half goes to the control node (`POST /api/devices` with `public_key`, kiwi-server 0.2
 * and newer), whose config then has an empty `PrivateKey` that the phone fills itself.
 */
object WireKey {
    /** A new private key, as WireGuard writes it: 32 bytes, clamped, in base64. */
    fun newPrivate(random: SecureRandom = SecureRandom()): String {
        val key = ByteArray(32).also { random.nextBytes(it) }
        key[0] = (key[0].toInt() and 248).toByte()
        key[31] = ((key[31].toInt() and 127) or 64).toByte()
        return Base64.getEncoder().encodeToString(key)
    }

    /** The public key of [private]. */
    fun publicOf(private: String): String {
        val key = Base64.getDecoder().decode(private)
        require(key.size == 32) { "not a WireGuard key" }
        val public = ByteArray(32)
        X25519.scalarMultBase(key, 0, public, 0)
        return Base64.getEncoder().encodeToString(public)
    }

    /**
     * The config with [private] where its `PrivateKey` is empty (the control node never had
     * it); a config that brings its own key is left as it is.
     */
    fun fill(config: String, private: String): String {
        val lines = config.lines()
        val at = lines.indexOfFirst { it.substringBefore('=').trim().equals("PrivateKey", true) }
        if (at >= 0) {
            if (lines[at].substringAfter('=', "").trim().isNotEmpty()) return config
            return (lines.take(at) + "PrivateKey = $private" + lines.drop(at + 1)).joinToString("\n")
        }
        // no line at all: right under [Interface]
        val head = lines.indexOfFirst { it.trim().equals("[Interface]", true) }
        if (head < 0) return config
        return (lines.take(head + 1) + "PrivateKey = $private" + lines.drop(head + 1)).joinToString("\n")
    }

    /** The private key a config carries, or null where it is empty. */
    fun privateOf(config: String): String? =
        config.lines().firstOrNull { it.substringBefore('=').trim().equals("PrivateKey", true) }
            ?.substringAfter('=', "")?.trim()?.takeIf { it.isNotEmpty() }
}
