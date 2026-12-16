package io.github.derlocke_ng.kiwi.core

import kotlin.math.abs

/** How far a clock is off, as it is said: "23 minutes ahead". The words' limits are kiwi-server's (`clock_words`). */
data class ClockOff(val ahead: Boolean, val many: Int, val unit: Span) {
    enum class Span { Minutes, Hours, Days }

    companion object {
        /** [seconds] above 0: ahead; below 0: behind; 0: not off. */
        fun of(seconds: Long): ClockOff? {
            if (seconds == 0L) return null
            val minutes = abs(seconds) / 60
            val (many, unit) = when {
                minutes < 120 -> minutes to Span.Minutes
                minutes < 2880 -> minutes / 60 to Span.Hours
                else -> minutes / 1440 to Span.Days
            }
            return ClockOff(seconds > 0, many.toInt(), unit)
        }
    }
}

/**
 * Whether this phone's own clock is right: WireGuard takes no connection dated before the last one it took, and a
 * certificate holds from a day to a day. Measured against the time the phone has from the network ([network]), which
 * needs no VPN; else against the last answer of a machine whose certificate was checked (its `Date`).
 */
object PhoneClock {
    /** Off by less than this is not said: kiwi-server takes a report up to five minutes off. */
    private const val FINE_MS = 5 * 60_000L

    /** 1 January 2026: a time before it is no time from a network, but a clock that starts at 1970. */
    private const val KNOWN_MS = 1_767_225_600_000L

    /** The phone's time of day, and a clock that runs on while it sleeps and that nobody sets: milliseconds. */
    @Volatile var wall: () -> Long = System::currentTimeMillis
    @Volatile var steady: () -> Long = { System.nanoTime() / 1_000_000 }

    /** The time as the phone has it from the network, whatever its clock is set to; null where it has none. */
    @Volatile var network: () -> Long? = { null }

    private class Heard(val time: Long, val at: Long)

    @Volatile private var heard: Heard? = null

    /** A checked answer said it is [time] now. */
    fun heard(time: Long) {
        heard = Heard(time, steady())
    }

    /** How far the phone's clock is off; null where it is right, or nothing is known to measure it against. */
    fun off(): ClockOff? {
        val now = network()?.takeIf { it > KNOWN_MS } ?: heard?.let { it.time + (steady() - it.at) } ?: return null
        val off = wall() - now
        return if (abs(off) > FINE_MS) ClockOff.of(off / 1000) else null
    }

    /** As at the start (for the tests). */
    internal fun forget() {
        heard = null
        wall = System::currentTimeMillis
        network = { null }
    }
}
