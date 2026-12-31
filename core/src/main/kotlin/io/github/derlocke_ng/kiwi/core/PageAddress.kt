package io.github.derlocke_ng.kiwi.core

import java.net.URI
import java.util.concurrent.ExecutorCompletionService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * The control page got another name (kiwi-server's `docs/control-reference.md`): the control node says its page's address
 * with each login (`page` in the answer to hello), and this phone goes there once the control node in charge answers there
 * with a certificate of the network's CA. Until then the address is kept as [Membership.next], for when the one before is
 * silent: the new name is served only once the control node's machine is applied.
 *
 * A phone that did not log in between the change and the end of the old name heard none of that, and stood outside for good (the owner's
 * own, 30 Dec 2026). So a closed Kiwi asks too ([heard], no login needed), and where the name it has is gone it looks for the page at the
 * names it may have by now ([find]).
 */
object PageAddress {
    /** What a login said, as an address to keep: `https://NAME` and nothing more; else null. */
    internal fun of(said: String?): String? {
        val uri = said?.trim()?.trimEnd('/')?.let { runCatching { URI(it) }.getOrNull() } ?: return null
        val host = uri.host?.lowercase() ?: return null
        val url = "https://" + host + if (uri.port > 0) ":${uri.port}" else ""
        return url.takeIf { it.equals(uri.toString(), ignoreCase = true) }
    }

    /** Whether the control node in charge answers at [url], checked against [me]'s CA. Blocks, some seconds at most. */
    fun answers(url: String, me: Membership, lookup: Lookup): Boolean {
        if (me.pin != null || me.caPem.isBlank()) return false
        return try {
            val charge = ControlApi(url, me.caPem, lookup = lookup).call("GET", "/api/charge", readSeconds = 5)
            charge.status == 200 && charge.text("role") == "acting"
        } catch (e: KiwiException) {
            false
        }
    }

    /** [me] as it is kept after a login that [said] the page's address; null: as before. Asks there, and blocks. */
    fun follow(me: Membership, said: String?, lookup: Lookup): Membership? {
        // (a first machine's page: where that one goes is told by its setup steps)
        if (me.pin != null) return null
        val page = of(said) ?: return null
        return when {
            page == me.url.trimEnd('/') -> me.copy(next = null)
            answers(page, me, lookup) -> me.copy(url = page, next = null)
            else -> me.copy(next = page)
        }.takeIf { it != me }
    }

    /** [me] at the address said before, where the control node answers by now while the one before is silent; else null. Blocks. */
    fun since(me: Membership, lookup: Lookup): Membership? =
        me.next?.takeIf { answers(it, me, lookup) }?.let { me.copy(url = it, next = null) }

    /**
     * What the control node says of its page's address to anybody (`url` in `GET /api/charge`), for a phone nobody logs in on: [me] as it
     * is kept then, or null: as before. Not the spare's name, which only stands in until the masters lead the page's own there. Blocks.
     */
    fun heard(me: Membership, lookup: Lookup): Membership? {
        if (me.pin != null || me.caPem.isBlank()) return null
        val said = try {
            ControlApi(me.url, me.caPem, lookup = lookup).call("GET", "/api/charge", readSeconds = 5)
        } catch (e: KiwiException) {
            return null
        }
        if (said.status != 200 || said.text("role") != "acting") return null
        return follow(me, said.text("url")?.takeIf { of(it) != Spare.other(me.url.trimEnd('/')) }, lookup)
    }

    /**
     * The names the page may have by now, where [url] is gone: `control.` and `control-spare.` under each domain above the one it had
     * (`control.damson.internal`: `control.internal`). On the Internet only under a domain somebody holds, never under `com` itself.
     * The other name of the same domain is the spare's ([Spare.look]).
     */
    internal fun others(url: String): List<String> {
        val uri = runCatching { URI(url) }.getOrNull() ?: return emptyList()
        val host = uri.host?.lowercase()?.trimEnd('.') ?: return emptyList()
        if (':' in host || Regex("[0-9.]+").matches(host)) return emptyList()
        val port = if (uri.port > 0) ":${uri.port}" else ""
        val labels = host.split('.')
        return (1 until labels.size).map { labels.drop(it) }
            .filter { it.size > 1 || !PublicDomains.has(it.last()) }
            .flatMap { up -> listOf("control", "control-spare").map { "https://$it.${up.joinToString(".")}$port" } }
            .filter { it != "https://$host$port" && it != Spare.other("https://$host$port") }
            .distinct().take(MOST_NAMES)
    }

    /**
     * [me] at the page's present address, where the one it has is silent or no longer the page's: the one said before, else one of [others];
     * null: none of them answers. Every one is checked as the page itself is (the network's CA, the name, the control node in charge) and asked
     * at the control node's addresses at home too, all at once, some seconds at most. Blocks.
     */
    fun find(me: Membership, lookup: Lookup): Membership? {
        if (me.pin != null || me.caPem.isBlank()) return null
        val all = (listOfNotNull(me.next) + others(me.url)).distinct().filter { it != me.url.trimEnd('/') }
        if (all.isEmpty()) return null
        val asking = Executors.newFixedThreadPool(all.size) { work -> Thread(work, "kiwi-page").apply { isDaemon = true } }
        try {
            val there = ExecutorCompletionService<String?>(asking)
            val was = URI(me.url).host.orEmpty()
            all.forEach { url -> there.submit { url.takeIf { answers(it, me, lookup.alsoFor(was, URI(it).host.orEmpty())) } } }
            val until = System.nanoTime() + TimeUnit.SECONDS.toNanos(FIND_SECONDS)
            // the spare's name may lead to the control node as well: it is no page's address to keep, so only where no other one answers
            var spare: String? = null
            for (n in all) {
                val one = there.poll(until - System.nanoTime(), TimeUnit.NANOSECONDS) ?: break
                val found = runCatching { one.get() }.getOrNull() ?: continue
                if (found == me.next || !Spare.isSpares(found)) return me.copy(url = found, next = null)
                spare = spare ?: found
            }
            return spare?.let { me.copy(url = it, next = null) }
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            return null
        } finally {
            asking.shutdownNow()
        }
    }

    /** An address as a person types it: `control.papaya.home`, with or without `https://` and what stands behind the name; null: none. */
    fun typed(text: String): String? {
        val bare = text.trim().removePrefix("https://").removePrefix("http://").substringBefore('/').lowercase()
        if (!Regex("[a-z0-9]([a-z0-9.-]{0,250}[a-z0-9])?(:[0-9]{1,5})?").matches(bare) || '.' !in bare) return null
        return of("https://$bare")
    }

    private const val MOST_NAMES = 8
    private const val FIND_SECONDS = 8L
}
