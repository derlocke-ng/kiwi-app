package io.github.derlocke_ng.kiwi.core

import java.net.DatagramSocket
import java.net.InetAddress

/**
 * A master by a DNS name is followed to a new address (kiwi-server's `docs/design/master-at-home.md`, backlog 476): a master at
 * home whose line gets a new address now and then. The phone's tunnel took the name's address when it started; while a master is
 * silent, its name is asked again, every [every] at most, and an address that is not the one in use is taken.
 *
 * Where it is asked ([first]): through a master that answers, else at the DNS servers of the phone's own networks, under the VPN.
 * The resolver inside the tunnel would send the question to the master that is gone. As kiwi-server's machine agent (`follow`).
 *
 * An answer that holds the address in use changes nothing; one of several addresses of a name is no move. After a move nothing is
 * moved again for [hold]: two answers that alternate cost one move per [hold], and only while the master stays silent. A wrong
 * address costs time, not safety: WireGuard takes no answer without the master's key.
 */
class Follow(private val every: Long = EVERY_MS, private val hold: Long = HOLD_MS) {
    private val asked = mutableMapOf<String, Long>()
    private val moved = mutableMapOf<String, Long>()

    /** Whether [name] is to be asked now; counts as asked. */
    @Synchronized
    fun due(name: String, now: Long): Boolean {
        moved[name]?.let { if (now - it < hold) return false }
        asked[name]?.let { if (now - it < every) return false }
        asked[name] = now
        return true
    }

    /** The address to take for [name], whose tunnel goes to [inUse], where it was [found] at these addresses; null: none. */
    @Synchronized
    fun take(name: String, inUse: String?, found: List<String>, now: Long): String? {
        if (found.isEmpty() || inUse in found) return null
        moved[name] = now
        // the same every time, whatever order a server gives them in
        return found.sorted().first()
    }

    companion object {
        /** How often a silent master's name is asked: the mesh app asks every 5 s, a desktop with every report. */
        const val EVERY_MS = 10_000L

        /** After a move: time for WireGuard to shake hands at the new address (it tries every 5 s). */
        const val HOLD_MS = 60_000L

        /** A master that has not shaken hands this long since the tunnel started (it was asked at once) is silent. */
        const val FIRST_MS = 30_000L

        private const val ASK_MS = 3_000

        /** Whether the master [i] is silent: the one left through by [quiet], any by its last handshake ([heard]). */
        fun silent(i: Int, current: Int, quiet: Boolean, heard: List<Long?>, now: Long, started: Long): Boolean {
            if (i == current && quiet) return true
            if (now - started < FIRST_MS) return false
            val last = heard.getOrNull(i) ?: return true
            return now - last > Wire.STALE_MS
        }

        /** The host of an endpoint, where it is a name ("" for an address, which nothing follows). */
        fun nameOf(endpoint: String): String {
            val host = endpoint.substringBeforeLast(':')
            if (host.startsWith("[") || Regex("[0-9.]+").matches(host)) return ""
            return host.lowercase().trimEnd('.')
        }

        /** The first of [ways] that knows [name]'s IPv4 addresses; nothing where none does. */
        fun first(name: String, ways: List<(String) -> List<String>>): List<String> {
            for (way in ways) {
                val got = runCatching { way(name) }.getOrDefault(emptyList())
                if (got.isNotEmpty()) return got.distinct()
            }
            return emptyList()
        }

        /** [name]'s IPv4 addresses, as the DNS server [server] gives them, asked from [from] or through what [bind] ties the socket to. */
        fun ask(name: String, server: InetAddress, from: InetAddress? = null, port: Int = 53, bind: (DatagramSocket) -> Unit = {}): List<String> =
            DnsQuery.addresses(name, server, port, from, ASK_MS, bind).mapNotNull { it.hostAddress }
    }
}
