package io.github.derlocke_ng.kiwi.core

import java.security.MessageDigest

/**
 * An invite link from "Add controller": `https://control.<host>.<domain>/#join=<code>`.
 * The code's last part names the fleet's CA, so the fleet is checked before anything is sent.
 *
 * A phone's one QR code (kiwi-server's pull request 563) carries more after the `#`:
 * `&as=NAME` (the name to join as, and of the phone's own place on the VPN), `&group=GROUP`
 * (that place's group) and `&vpn=CONFIG`: a WireGuard config for a one-time place `NAME-join`,
 * zlib-compressed, base64url without padding. Through it the phone reaches the control node
 * before it has a place of its own. A network without a master leaves `vpn` out.
 */
class Invite(
    val url: String,
    val code: String,
    val name: String? = null,
    val group: String? = null,
    /** The one-time config, as text; it holds a private key: it is never logged and kept nowhere. */
    val vpn: String? = null,
) {
    /**
     * The start of the SHA-256 of the CA's PEM text, all of it compared. At least 32 hex digits (128
     * bits): the 8 an older kiwi-server put there could be forged by someone on the Wi-Fi where one joins.
     */
    val caMark: String get() = code.substringAfterLast('.').lowercase()

    /** Made by a kiwi-server that names its CA by too few digits: refused, a new invite is needed. */
    val tooOld: Boolean get() = !Regex("[0-9a-f]{32,64}").matches(caMark)

    fun isFrom(caPem: String): Boolean = !tooOld && sha256Hex(caPem.toByteArray()).startsWith(caMark)

    /** The name of the one-time place on the VPN. */
    val joinPlace: String? get() = name?.let { "$it-join" }

    override fun equals(other: Any?): Boolean =
        other is Invite && other.url == url && other.code == code && other.name == name && other.group == group && other.vpn == vpn

    override fun hashCode(): Int = listOf(url, code, name, group, vpn).hashCode()

    // the code opens the network for fifteen minutes and the config holds a key: neither goes into a log
    override fun toString(): String = "Invite($url${name?.let { " as $it" } ?: ""}${if (vpn != null) " with a one-time VPN" else ""})"

    companion object {
        /** The most a one-time config may unpack to: a config is a few hundred bytes. */
        private const val MOST = 16 * 1024

        fun parse(link: String): Invite {
            // the control page's "Open in Kiwi app" link is the same code under the app's own scheme
            val text = inQuery(link.trim()) ?: link.trim().let { if (it.startsWith("kiwi://")) "https://" + it.removePrefix("kiwi://") else it }
            val at = text.indexOf("#join=")
            if (at < 0) throw KiwiException(Problem.NotAnInvite)
            val url = text.substring(0, at).trimEnd('/')
            val parts = text.substring(at + 1).split('&').associate { it.substringBefore('=') to it.substringAfter('=', "") }
            val code = parts["join"].orEmpty().trim()
            // https only: the phone sends its key and the invite's code there
            if (!url.startsWith("https://") || url.length == 8 || !code.contains('.') || text.any { it.isWhitespace() }) {
                throw KiwiException(Problem.NotAnInvite)
            }
            fun decoded(text: String): String = try {
                java.net.URLDecoder.decode(text, "UTF-8")
            } catch (e: IllegalArgumentException) {
                throw KiwiException(Problem.NotAnInvite, e)
            }
            val name = parts["as"]?.let(::decoded)?.takeIf { it.isNotEmpty() }
            if (name != null && (!isControllerName(name) || !isDeviceName("$name-join"))) throw KiwiException(Problem.NotAnInvite)
            val group = parts["group"]?.let(::decoded)?.takeIf { it.isNotEmpty() }
            val vpn = parts["vpn"]?.takeIf { it.isNotEmpty() }?.let { unpack(it) }
            if (vpn != null && name == null) throw KiwiException(Problem.NotAnInvite)
            return Invite(url, code, name, group, vpn)
        }

        /**
         * `kiwi://HOST/?f=join%3D…`, as the page's link for Android gives it to Kiwi: an `intent:` link that names Kiwi's
         * package, so that no other app can take it, keeps the `#` for itself. The decoded `f` is what stands after the
         * `#` otherwise. Null for any other link.
         */
        private fun inQuery(link: String): String? {
            if (!link.startsWith("kiwi://") || '#' in link) return null
            val at = link.indexOf("/?f=")
            if (at < 0) return null
            val f = try {
                java.net.URLDecoder.decode(link.substring(at + 4).substringBefore('&'), "UTF-8")
            } catch (e: IllegalArgumentException) {
                throw KiwiException(Problem.NotAnInvite, e)
            }
            return "https://" + link.substring("kiwi://".length, at) + "/#" + f
        }

        /** base64url without padding, then zlib; and a WireGuard config it must be. */
        private fun unpack(packed: String): String {
            val bytes = try {
                java.util.Base64.getUrlDecoder().decode(packed)
            } catch (e: IllegalArgumentException) {
                throw KiwiException(Problem.NotAnInvite, e)
            }
            val inflater = java.util.zip.Inflater()
            val out = java.io.ByteArrayOutputStream()
            try {
                inflater.setInput(bytes)
                val buf = ByteArray(4096)
                while (!inflater.finished()) {
                    val n = inflater.inflate(buf)
                    if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) break
                    out.write(buf, 0, n)
                    if (out.size() > MOST) throw KiwiException(Problem.NotAnInvite)
                }
                if (!inflater.finished()) throw KiwiException(Problem.NotAnInvite)
            } catch (e: java.util.zip.DataFormatException) {
                throw KiwiException(Problem.NotAnInvite, e)
            } finally {
                inflater.end()
            }
            val config = out.toString(Charsets.UTF_8.name())
            try {
                Wire.parse(config)
            } catch (e: Exception) {
                throw KiwiException(Problem.NotAnInvite, e)
            }
            return config
        }
    }
}

/** A controller's name as the control node takes it. */
fun isControllerName(name: String): Boolean = Regex("[a-z0-9][a-z0-9-]{0,27}").matches(name)

/** A name the control node takes, made from any text (a phone's model, say). */
fun controllerNameFrom(text: String, fallback: String = "phone"): String {
    val name = text.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(28).trimEnd('-')
    return if (isControllerName(name)) name else fallback
}

internal fun sha256Hex(data: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }
