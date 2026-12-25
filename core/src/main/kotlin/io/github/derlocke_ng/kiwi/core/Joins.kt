package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import java.security.MessageDigest

/**
 * The fingerprint of a controller key (kiwi-server's `docs/design/controllers.md`, "A device that is in says yes"):
 * the first 80 bits of the SHA-256 of the recipient as sent, RFC 4648 base32, four groups of four. The same on
 * every screen, so a person compares it between the joining phone and the device that allows it.
 */
object Fingerprint {
    private const val LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
    private val FORM = Regex("[A-Z2-7]{4}(-[A-Z2-7]{4}){3}")

    fun of(recipient: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(recipient.toByteArray(Charsets.UTF_8)).copyOf(10)
        val out = StringBuilder()
        var bits = 0
        var held = 0
        for (b in bytes) {
            held = (held shl 8) or (b.toInt() and 0xff)
            bits += 8
            while (bits >= 5) {
                out.append(LETTERS[(held shr (bits - 5)) and 31])
                bits -= 5
            }
        }
        return out.chunked(4).joinToString("-")
    }

    /** Whether [text] is one as the control node gives it. */
    fun looks(text: String?): Boolean = text != null && FORM.matches(text)
}

/** Where a join stands for the phone that waits ([Controller.hold]). */
enum class Hold {
    /** No device that is in has answered yet. */
    Waits,

    /** Allowed: it logs in as any controller. */
    Allowed,

    /** A device that is in said no. */
    Refused,

    /** Fifteen minutes and nobody answered, or never asked: the control node knows no such name. */
    Gone,

    /** The control node names another key for this name: not this phone's join. */
    Other,
}

/**
 * A new controller that waits for a yes: its name, its key's fingerprint, the invite it came with (its id, as
 * `/api/invites` shows it), since when, from where, and whether its code was tried [again] (by someone else too).
 */
data class JoinWait(val name: String, val fingerprint: String, val invite: String, val since: Long?, val from: String, val again: Boolean) {
    /** This request, apart from a later one of the same name. */
    val key: String get() = "$name@${since ?: 0}"
}

/** The new controllers that wait for a yes (`/api/controllers/waiting`, kiwi-server 953): any controller answers them. */
object Joins {
    /** Those that wait now; null from a control node that holds no join (older). */
    fun waiting(api: ControlApi): List<JoinWait>? {
        val answer = api.call("GET", "/api/controllers/waiting")
        return when (answer.status) {
            200 -> of(answer.json, "waiting")
            401, 403 -> throw KiwiException(Problem.LoggedOut)
            404, 405 -> if (answer.text("error") == null) null else throw KiwiException(Problem.Refused, said = answer.text("error"))
            else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
        }
    }

    /**
     * Allow it, or refuse it. Allowing one of two that came with the same code refuses the other (the control node's).
     * [fingerprint]: the one that was shown and compared; the control node lets no other key in by this yes.
     */
    fun answer(api: ControlApi, name: String, allow: Boolean, fingerprint: String) {
        if (!isControllerName(name)) throw KiwiException(Problem.BadName)
        val answer = api.call("POST", "/api/controllers/waiting/$name", JsonObject(mapOf("allow" to JsonPrimitive(allow), "fingerprint" to JsonPrimitive(fingerprint))))
        when (answer.status) {
            200 -> Unit
            401, 403 -> throw KiwiException(Problem.LoggedOut)
            else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
        }
    }

    /** The list [key] of [json]: `waiting` here, `joining` in the watch's look. What does not look right is left out. */
    fun of(json: JsonObject, key: String): List<JoinWait> = (json[key] as? JsonArray).orEmpty().mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        val name = o.text("name")?.takeIf { isControllerName(it) } ?: return@mapNotNull null
        val print = o.text("fingerprint")?.takeIf { Fingerprint.looks(it) } ?: return@mapNotNull null
        fun line(k: String) = o.text(k).orEmpty().filter { !it.isISOControl() }.take(80)
        JoinWait(name, print, line("invite"), (o["since"] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.toLong(), line("from"), o.flag("again"))
    }.take(MOST)

    private const val MOST = 20
}
