package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.long

/**
 * The wrong tries at Kiwi's own password or PIN, and the wait after too many. Nothing is ever erased, and nobody is locked
 * out for good: a wait ends by itself, half an hour at most.
 *
 * A try is written down before it is looked at ([begin]), so ending Kiwi in between takes none back. The time is counted by
 * the phone's own running clock, never by the date, which anybody holding the phone can set. A restart starts that clock
 * anew: a wait begins again then, so a restart only makes it longer. Whoever can change Kiwi's files (root) can set all this
 * back: against that only a real password helps, not six digits.
 */
class LockTries(private val kept: Kept, private val clock: Clock) {
    /** Where the count rests, whole or not at all; [read] is null where nothing was kept yet, and throws where it cannot be read. */
    interface Kept {
        fun read(): String?

        /** Whether it is on the disk now. */
        fun write(text: String): Boolean

        /** Since when nothing gets onto the disk, by the running clock; as long as Kiwi runs. */
        var stuck: Long?
            get() = null
            set(_) {}
    }

    /** The phone's running clock, asleep too, in milliseconds since its start; and which start that was. */
    interface Clock {
        fun running(): Long
        fun boot(): Int
    }

    private data class Count(val wrong: Int, val waitMs: Long, val since: Long, val boot: Int)

    /** How long until the next try may be made, in milliseconds; 0: now. */
    @Synchronized
    fun waits(): Long {
        val c = count()
        val now = clock.running()
        // no count outlives Kiwi while the phone is full: then every single try costs the first wait, and ending Kiwi helps nobody
        val full = kept.stuck?.let { (it + WAITS.first() - now).coerceIn(0, WAITS.first()) } ?: 0
        if (c.waitMs == 0L) return full
        // a restart meanwhile, seen by the count of starts, or by a clock that is behind where it does not count them
        if (c.boot != clock.boot() || now < c.since) {
            write(c.copy(since = now, boot = clock.boot()))
            return maxOf(c.waitMs, full)
        }
        val left = c.since + c.waitMs - now
        // over is over: a restart begins no wait again that was waited for already
        if (left <= 0) write(c.copy(waitMs = 0))
        return maxOf(left, full)
    }

    /** How many more wrong ones before a wait. */
    @Synchronized
    fun left(): Int = (FREE - count().wrong).coerceAtLeast(1)

    /**
     * A try begins, counted as wrong until [right] says otherwise. What it returns puts the count back, for a try that was
     * never looked at (the phone's Keystore did not answer). [TooSoon] where there is still a wait.
     */
    @Synchronized
    fun begin(): () -> Unit {
        waits().let { if (it > 0) throw TooSoon(it) }
        val before = count()
        val wrong = before.wrong + 1
        val waited = kept.stuck != null
        if (!write(Count(wrong, waitAfter(wrong), clock.running(), clock.boot()))) {
            kept.stuck = clock.running()
            if (!waited) {
                write(before)
                throw TooSoon(WAITS.first())
            }
        } else {
            kept.stuck = null
        }
        return { synchronized(this) { write(before); Unit } }
    }

    /** It was the right one: the count is over. */
    @Synchronized
    fun right() {
        // (on a full phone the owner waited once: not again before Kiwi ends)
        kept.stuck = if (write(NONE)) null else clock.running() - WAITS.first()
    }

    private fun count(): Count = try {
        kept.read()?.let(::parse) ?: NONE
    } catch (e: Exception) {
        // not to be read, though there is one: the shortest wait, once, and never "wrong for ever"
        Count(FREE, WAITS.first(), clock.running(), clock.boot()).also(::write)
    }

    private fun write(c: Count): Boolean = kept.write(
        JsonObject(mapOf("wrong" to JsonPrimitive(c.wrong), "wait" to JsonPrimitive(c.waitMs), "since" to JsonPrimitive(c.since), "boot" to JsonPrimitive(c.boot))).toString(),
    )

    private fun parse(text: String): Count {
        val j = Json.parseToJsonElement(text).jsonObject
        fun number(key: String) = (j.getValue(key) as JsonPrimitive).long
        return Count(number("wrong").toInt().coerceAtLeast(0), number("wait").coerceIn(0, WAITS.last()), number("since"), number("boot").toInt())
    }

    companion object {
        /** So many wrong ones without any wait. */
        const val FREE = 5
        private val WAITS = longArrayOf(30_000, 60_000, 5 * 60_000, 15 * 60_000, 30 * 60_000)
        private val NONE = Count(0, 0, 0, 0)

        private fun waitAfter(wrong: Int): Long = if (wrong < FREE) 0 else WAITS[(wrong - FREE).coerceAtMost(WAITS.size - 1)]
    }
}

/** A try at Kiwi's password while there is still a wait of [ms]. */
class TooSoon(val ms: Long) : Exception()

/**
 * The count in a file of Kiwi's own, on the disk before anything goes on. Not sealed: whoever can write to Kiwi's files can put
 * an old one back as well, and a key that fails must never stand between the owner and the right password. Neither must a phone
 * that is full: the count is written over the one before then, which needs no room, and kept in memory where even that fails;
 * each try waits then ([LockTries.Kept.stuck]).
 */
class TriesFile(private val file: java.io.File) : LockTries.Kept {
    override fun read(): String? = unwritten[file.path] ?: if (file.isFile) file.readText() else null

    override var stuck: Long?
        get() = since[file.path]
        set(at) { if (at == null) since.remove(file.path) else since[file.path] = at }

    override fun write(text: String): Boolean {
        // (always as long as any count: so one can be written over another)
        val bytes = text.padEnd(LENGTH).toByteArray()
        try {
            val next = java.io.File(file.path + ".new")
            java.io.FileOutputStream(next).use { out ->
                out.write(bytes)
                out.fd.sync()
            }
            java.nio.file.Files.move(next.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE)
            unwritten.remove(file.path)
            return true
        } catch (e: java.io.IOException) {
            try {
                if (!file.isFile) throw e
                java.io.RandomAccessFile(file, "rw").use { it.write(bytes); it.fd.sync() }
                unwritten.remove(file.path)
                return true
            } catch (e: java.io.IOException) {
                unwritten[file.path] = text
                return false
            }
        }
    }

    private companion object {
        const val LENGTH = 160
        val unwritten = java.util.concurrent.ConcurrentHashMap<String, String>()
        val since = java.util.concurrent.ConcurrentHashMap<String, Long>()
    }
}
