package io.github.derlocke_ng.kiwi.core

import java.io.IOException
import java.net.InetAddress

/**
 * A master that stops on purpose says so 35 seconds before (kiwi-stack 0.9.85, kiwi-server's `docs/design/two-masters.md`):
 * it answers no ping, and its name server answers `_kiwi-leaving.DOMAIN`. A phone that asks in that time leaves through
 * the other master before anything breaks. The ping comes first and the name only where none came back: a question each
 * time would stand in the master's Pi-hole log for 91 days.
 */
class Leaving {
    private var next = 0L
    private var wait = EVERY_MS

    /** Whether the master is due for a look at [now], on a clock that stands still while the phone sleeps. */
    fun due(now: Long): Boolean = now >= next

    /**
     * One look at [now]: the master to leave through instead of [current], or null. [ask]: each master's name server;
     * [pings]: whether one answers a ping; [says]: whether one says that it stops, null where it says nothing at all.
     * A master that answers no ping and does not stop either is asked ever more rarely.
     */
    fun look(now: Long, current: Int, ask: List<Wire.Ask?>, pings: (Wire.Ask) -> Boolean, says: (Wire.Ask) -> Boolean?): Int? {
        val mine = ask.getOrNull(current)
        if (mine == null || pings(mine)) {
            wait = EVERY_MS
            next = now + wait
            return null
        }
        if (says(mine) != true) {
            wait = (wait * 2).coerceAtMost(MOST_MS)
            next = now + wait
            return null
        }
        wait = EVERY_MS
        next = now + wait
        // one that answers and does not stop as well
        return ask.indices.firstOrNull { i -> i != current && ask[i]?.let(says) == false }
    }

    companion object {
        const val NAME = "_kiwi-leaving"

        /** Three looks fit into the 35 seconds. */
        const val EVERY_MS = 10_000L
        const val MOST_MS = 10 * 60_000L

        /** Whether the master behind [ask] says that it stops; null where its name server does not answer. */
        fun says(ask: Wire.Ask, domain: String, port: Int = 53): Boolean? = try {
            DnsQuery.addresses("$NAME.$domain", InetAddress.getByName(ask.server), port, ask.from?.let { InetAddress.getByName(it) }, 1_000).isNotEmpty()
        } catch (e: IOException) {
            null
        }
    }
}
