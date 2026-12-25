package io.github.derlocke_ng.kiwi

import java.io.InputStream
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * What another app shares into Kiwi, read from that app's own stream: it may be slow, or never end. One at a time, on a
 * thread of its own, and given up after [deadlineMs]: however often something is shared, no more than one thread waits,
 * and none of Kiwi's own. An app that does not even open its file holds its thread for good: [STUCK] of those are let
 * go, so that what others share is read all the same.
 */
internal class SharedRead(private val most: Int, private val deadlineMs: Long = 10_000) {
    private val busy = AtomicBoolean()
    private val stuck = java.util.concurrent.atomic.AtomicInteger()

    /** The text [open] gives; null where it is too long, too slow, or another one is still being read. Blocks. */
    fun text(open: () -> InputStream?): String? {
        if (!busy.compareAndSet(false, true)) return null
        val read = CompletableFuture<String?>()
        val from = java.util.concurrent.atomic.AtomicReference<InputStream?>()
        val given = AtomicBoolean()
        val reader = Thread({
            val text = try {
                open()?.also(from::set)?.use { whole(it) }
            } catch (e: Throwable) {
                null
            }
            // free before it is said: whoever gets this one may come with the next at once
            if (given.compareAndSet(false, true)) busy.set(false) else stuck.decrementAndGet()
            read.complete(text)
        }, "kiwi-shared").apply { isDaemon = true }
        reader.start()
        return try {
            read.get(deadlineMs, TimeUnit.MILLISECONDS)
        } catch (e: Exception) {
            val opened = from.get()
            runCatching { opened?.close() }
            // nothing opened, so nothing to close: the next one gets its turn, for so many of them
            if (opened == null && stuck.incrementAndGet() <= STUCK && given.compareAndSet(false, true)) {
                reader.interrupt()
                busy.set(false)
            } else if (opened == null) {
                stuck.decrementAndGet()
            }
            null
        }
    }

    private companion object {
        const val STUCK = 3
    }

    private fun whole(input: InputStream): String? {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) return out.toByteArray().decodeToString()
            out.write(buffer, 0, n)
            // more than a config or a link file ever is: no such thing
            if (out.size() > most) return null
        }
    }
}
