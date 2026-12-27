package io.github.derlocke_ng.kiwi.core

/**
 * The names a page opened in Kiwi may lead to: the network's own ([own]) and those under a linked network's domain
 * ([linked]). One answer for the first page, its files and the [Tunnel]: when the tunnel had a rule of its own it knew no
 * linked name, and every service of a linked network was refused (until 27 Dec 2026). Asked anew each time, as a rotation or
 * a newly read registry changes them while a page is open.
 */
class PageNames(private val own: (host: String) -> Boolean, private val linked: () -> List<String>) {
    fun has(host: String): Boolean = own(host) || ofLinked(host)

    /** Whether [host] is under a linked network's domain; the domain itself is no service. */
    private fun ofLinked(host: String): Boolean {
        val name = host.lowercase().trimEnd('.')
        return linked().any { it.isNotEmpty() && name.endsWith(".$it") }
    }

    /**
     * Whether the tunnel lets this through: web ports only (443, 8443, and the [opened] page's own). Any app on the phone
     * can knock at it, and must not reach a machine's SSH or the like through Kiwi.
     */
    fun through(host: String, port: Int, opened: Int = -1): Boolean = (port == 443 || port == 8443 || port == opened) && has(host)
}
