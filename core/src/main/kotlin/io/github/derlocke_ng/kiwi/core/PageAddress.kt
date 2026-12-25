package io.github.derlocke_ng.kiwi.core

import java.net.URI

/**
 * The control page got another name (kiwi-server's `docs/control-reference.md`): the control node says its page's address
 * with each login (`page` in the answer to hello), and this phone goes there once the control node in charge answers there
 * with a certificate of the network's CA. Until then the address is kept as [Membership.next], for when the one before is
 * silent: the new name is served only once the control node's machine is applied.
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
}
