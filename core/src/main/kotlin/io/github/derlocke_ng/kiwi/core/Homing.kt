package io.github.derlocke_ng.kiwi.core

/** What [Homing] needs of the phone: its tunnel, a ping through it, and a ticket handed over through it. All of it blocks. */
interface HomeWays {
    /** The tunnel as [text] says, in place of the one that is up, behind the same interface. */
    fun up(text: String)

    /** Whether [address] answers a ping through the tunnel; [full]: one as big as the tunnel carries. */
    fun there(address: String, full: Boolean = false): Boolean

    fun hand(server: String, ticket: Ticket, node: HomeNode): Handed?
}

/**
 * The way home and back (kiwi-server, docs/design/pc-at-home.md): the node is tried while the masters still carry
 * everything, each master gets its ticket, and only then the node carries the phone. Where any of it fails, the masters
 * have it again, and nothing was lost but a moment.
 */
class Homing(private val ways: HomeWays) {
    /**
     * To [node], from the masters with [out] in use, at [now] (seconds since 1970). The masters that gave the phone's
     * address to the node, by their place in the config; null where it stays with them.
     */
    fun arrive(wire: Wire, out: Int, node: HomeNode, tickets: List<Ticket>, now: Long): Set<Int>? {
        val masters = wire.one?.masters?.takeIf { wire.goesHome } ?: return null
        // (without a ticket for each, the address would be at two places)
        val theirs = masters.map { AtHome.ticketFor(tickets, it, node, wire.phone, now) ?: return null }
        ways.up(wire.trying(node, out))
        // its key answers, and it takes packets as big as the masters do
        val took = if ((1..TRIES).any { ways.there(node.address, full = true) }) handed(masters, theirs, node, out) else null
        if (took != null) {
            ways.up(wire.athome(node))
            // the node carries it: a master is reached through it. (It moves the address within a second)
            if ((1..TRIES).any { took.any { i -> ways.there(masters[i].address) } }) return took
        }
        leave(wire, out)
        return null
    }

    /** The masters' answers: those that took the ticket; null where one refused it, or none answers. The one in use comes last: all goes through it until then. */
    private fun handed(masters: List<MasterAt>, tickets: List<Ticket>, node: HomeNode, out: Int): Set<Int>? {
        val took = mutableSetOf<Int>()
        for (i in masters.indices.sortedBy { it == out }) {
            // one that is silent knows nothing of the phone either: it gets its ticket when it is back
            if (!ways.there(masters[i].address)) continue
            if (ways.hand(masters[i].address, tickets[i], node)?.seconds == null) return null
            took += i
        }
        return took.takeIf { it.isNotEmpty() }
    }

    /** Newer [tickets] through the node, for the masters that took one. False where one of them has the phone's address elsewhere: home has to be come to anew. */
    fun renew(wire: Wire, node: HomeNode, tickets: List<Ticket>, took: Set<Int>, now: Long): Boolean {
        val masters = wire.one?.masters ?: return false
        return took.all { i ->
            val ticket = masters.getOrNull(i)?.let { AtHome.ticketFor(tickets, it, node, wire.phone, now) } ?: return@all true
            ways.hand(masters[i].address, ticket, node)?.no.isNullOrEmpty()
        }
    }

    /** Back to the masters, with [out] in use. No word is needed: the first packet tells each of them. */
    fun leave(wire: Wire, out: Int) = ways.up(wire.text(out))

    private companion object {
        const val TRIES = 3
    }
}

/**
 * Whether the node at home still carries the phone, by the tunnel's counters: what is sent and nothing comes back. Then
 * it is asked at every look ([Said.Ask]). After [GONE_MS] of silence it is asked twice more, and only a node that answers
 * neither is gone ([gone]): WireGuard itself answers traffic that goes one way only after ten seconds.
 */
class HomeSilence {
    enum class Said { Fine, Ask, Doubt }

    private var sent = -1L
    private var got = -1L
    private var since: Long? = null
    private var asked = 0

    /** The bytes sent to and got from the node so far, at [now] on a clock that stands still while the phone sleeps. */
    fun note(sentNow: Long, gotNow: Long, now: Long): Said {
        val more = sentNow - sent
        val first = sent < 0
        val heard = gotNow != got
        sent = sentNow
        got = gotNow
        if (first || heard) {
            since = null
            asked = 0
            return Said.Fine
        }
        val began = since ?: if (more > KEEPALIVE_BYTES) now.also { since = it } else return Said.Fine
        asked++
        // (a phone that slept meanwhile asks some times first)
        return if (now - began >= GONE_MS && asked > TRIES) Said.Doubt else Said.Ask
    }

    /** The last word on a node in [Said.Doubt]: two pings through the tunnel, a second each. One that answers stays. */
    fun gone(ping: () -> Boolean): Boolean {
        if (!ping() && !ping()) return true
        since = null
        asked = 0
        return false
    }

    companion object {
        const val GONE_MS = 5_000L
        private const val KEEPALIVE_BYTES = 32L
        private const val TRIES = 3
    }
}
