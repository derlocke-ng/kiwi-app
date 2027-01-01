package io.github.derlocke_ng.kiwi.core

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

/**
 * Whether the master the phone leaves through still answers, told from what is sent and received: its last handshake
 * is up to two minutes old anyway and says it only after [Wire.STALE_MS] (the owner, 18 Dec 2026: far too long).
 * Something sent and nothing back is a master that is gone, or a phone without a network. Which of the two, the other
 * masters tell: all are asked at their name servers, and only one that answers meanwhile is moved to. A master asked
 * [TRIES] times and silent for [wait] is gone: one lost packet is not. Where it has no name server to ask, only
 * WireGuard's own answer counts, which comes within ten seconds: [alone]. An idle phone sends keepalives only and
 * asks nobody.
 *
 * Where nobody answers, the master may have started anew and know nothing of the phone's session: WireGuard shakes hands
 * again only 15 seconds after the first word (kiwi-server's backlog 823). [Look.anew] says so once in a silence.
 */
class Answers(private val wait: Long = 2_000L, private val alone: Long = 15_000L) {
    /** What to do after a look: the masters to ask now, the one to move to, or null, and whether to shake hands anew. */
    data class Look(val ask: Boolean = false, val to: Int? = null, val anew: Boolean = false)

    private var sent: List<Long>? = null
    private var got: List<Long> = emptyList()
    private var since: Long? = null
    private var gotThen: List<Long> = emptyList()
    private var asked = 0
    private var renewed = false

    /** The bytes [sentNow] to and [gotNow] from each master so far; [current] is left through, [home] is the config's own; [canAsk]: the current one has a name server to ask. */
    fun note(sentNow: List<Long>, gotNow: List<Long>, current: Int, home: Int, now: Long, canAsk: Boolean = true): Look {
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
            asked = 1
            renewed = false
            return Look(ask = true)
        }
        if (asked < TRIES || now - began < (if (canAsk) wait else alone)) {
            asked++
            return Look(ask = true)
        }
        val there = (listOf(home) + gotNow.indices).firstOrNull { it != current && it in gotNow.indices && gotNow[it] > gotThen[it] }
        val anew = there == null && canAsk && !renewed && now - began >= ANEW_MS
        if (anew) renewed = true
        return Look(ask = there == null, to = there, anew = anew)
    }

    companion object {
        /**
         * The silence where a move to another master ends no connection: TCP asks again after about 3 seconds and then
         * after 6 or 7, and a move done by the first of them is hardly noticed (emulator, 22 Dec 2026: 7 s against 3).
         */
        const val SOON_MS = 1_000L

        /** The silence after which the handshake is made anew, no other master answering. */
        const val ANEW_MS = 2_000L

        /** One WireGuard keepalive: at most one between two looks. */
        private const val KEEPALIVE_BYTES = 32L

        private const val TRIES = 3

        /** Ask something of a master's name server; that anything comes back is seen in the tunnel's counters. */
        fun ask(it: Wire.Ask) {
            val question = DnsQuery.question(1, "kiwi.invalid")
            val socket = it.from?.let { own -> DatagramSocket(0, InetAddress.getByName(own)) } ?: DatagramSocket()
            socket.use { s -> s.send(DatagramPacket(question, question.size, InetAddress.getByName(it.server), 53)) }
        }
    }
}
