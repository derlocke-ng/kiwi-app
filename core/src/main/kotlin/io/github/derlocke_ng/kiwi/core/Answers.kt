package io.github.derlocke_ng.kiwi.core

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

/**
 * Whether the master the phone leaves through still answers, told from what is sent and received: its last handshake
 * is up to two minutes old anyway and says it only after [Wire.STALE_MS] (the owner, 18 Dec 2026: far too long).
 * WireGuard answers whatever it gets within ten seconds, so something sent and nothing back for [wait] is a master
 * that is gone, or a phone without a network. Which of the two, the other masters tell: all are asked, and only one
 * that answers meanwhile is moved to. An idle phone sends keepalives only and asks nobody.
 */
class Answers(private val wait: Long = 15_000L) {
    /** What to do after a look: the masters to ask now, and the one to move to, or null. */
    data class Look(val ask: Boolean = false, val to: Int? = null)

    private var sent: List<Long>? = null
    private var got: List<Long> = emptyList()
    private var since: Long? = null
    private var gotThen: List<Long> = emptyList()

    /** The bytes [sentNow] to and [gotNow] from each master so far; [current] is left through, [home] is the config's own. */
    fun note(sentNow: List<Long>, gotNow: List<Long>, current: Int, home: Int, now: Long): Look {
        val before = sent
        val gotBefore = got
        sent = sentNow
        got = gotNow
        if (before == null || before.size != sentNow.size || current !in sentNow.indices) return Look()
        if (gotNow[current] != gotBefore[current]) {
            since = null
            return Look()
        }
        val began = since
        if (began == null) {
            if (sentNow[current] - before[current] <= KEEPALIVE_BYTES) return Look()
            since = now
            gotThen = gotNow
            return Look(ask = true)
        }
        if (now - began < wait) return Look(ask = true)
        val there = (listOf(home) + gotNow.indices).firstOrNull { it != current && it in gotNow.indices && gotNow[it] > gotThen[it] }
        return Look(ask = there == null, to = there)
    }

    companion object {
        /** One WireGuard keepalive: at most one between two looks. */
        private const val KEEPALIVE_BYTES = 32L

        /** Ask something of the name server at [address]; that anything comes back is seen in the tunnel's counters. */
        fun ask(address: String) {
            val question = DnsQuery.question(1, "kiwi.invalid")
            DatagramSocket().use { it.send(DatagramPacket(question, question.size, InetAddress.getByName(address), 53)) }
        }
    }
}
