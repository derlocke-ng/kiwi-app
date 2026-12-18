package io.github.derlocke_ng.kiwi.core

import java.util.Base64

/** What passed between the phone and one master: bytes, and the last handshake in milliseconds since 1970 (null: none). */
data class PeerStats(val got: Long, val sent: Long, val heard: Long?)

/** wireguard-go's own account of a running tunnel (its UAPI's `key=value` lines), by each master's public key. */
object WireStats {
    fun parse(text: String): Map<String, PeerStats> {
        val out = mutableMapOf<String, PeerStats>()
        var key: String? = null
        var got = 0L
        var sent = 0L
        var seconds = 0L
        var nanos = 0L
        fun keep() {
            key?.let { out[it] = PeerStats(got, sent, (seconds * 1000 + nanos / 1_000_000).takeIf { at -> at > 0 }) }
        }
        for (line in text.lineSequence()) {
            val value = line.substringAfter('=', "")
            when (line.substringBefore('=')) {
                "public_key" -> {
                    keep()
                    key = base64(value)
                    got = 0
                    sent = 0
                    seconds = 0
                    nanos = 0
                }
                "rx_bytes" -> got = value.toLongOrNull() ?: 0
                "tx_bytes" -> sent = value.toLongOrNull() ?: 0
                "last_handshake_time_sec" -> seconds = value.toLongOrNull() ?: 0
                "last_handshake_time_nsec" -> nanos = value.toLongOrNull() ?: 0
            }
        }
        keep()
        return out
    }

    private fun base64(hex: String): String? =
        if (hex.length != 64 || hex.any { Character.digit(it, 16) < 0 }) null
        else Base64.getEncoder().encodeToString(ByteArray(32) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() })
}
