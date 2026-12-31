package io.github.derlocke_ng.kiwi.core

/**
 * What a QR code held to Kiwi is for: whoever was handed one scans it, and need not know which of Kiwi's ways it
 * belongs to. Most of them carry something that is never written out.
 */
sealed interface Scanned {
    /** A controller invite, a phone's one code with its VPN included. */
    class Join(val link: String) : Scanned {
        override fun toString() = "Join(…)"
    }

    /** A network to use ([UseCode]). */
    class Use(val code: String) : Scanned {
        override fun toString() = "Use(…)"
    }

    /** A device's VPN config. */
    class Vpn(val config: String) : Scanned {
        override fun toString() = "Vpn(…)"
    }

    /** A first machine's screen ([Starter]), with the certificate it names. */
    class First(val code: String) : Scanned {
        override fun toString() = "First(…)"
    }

    /** The starter stick's screen, before it installs ([io.github.derlocke_ng.kiwi.core.Stick]): the code that lets its disk be erased. */
    class OfStick(val code: String) : Scanned {
        override fun toString() = "OfStick(…)"
    }

    /** A code of a Kiwi network that is not taken: an invite of a kiwi-server too old. */
    data class No(val problem: Problem) : Scanned

    companion object {
        /** What [text] is for, or null where it is none of Kiwi's codes. */
        fun of(text: String): Scanned? {
            val t = text.trim()
            Stick.code(t)?.let { return OfStick(it) }
            if (UseCode.parse(t) != null) return Use(t)
            runCatching { Invite.parse(t) }.getOrNull()?.let { return if (it.tooOld) No(Problem.OldInvite) else Join(t) }
            // an address alone is no code: only the one that names the certificate
            if (t.startsWith("https://") && runCatching { Starter.parse(t).pin }.getOrNull() != null) return First(t)
            if (runCatching { Wire.parse(t) }.isSuccess) return Vpn(t)
            return null
        }
    }
}
