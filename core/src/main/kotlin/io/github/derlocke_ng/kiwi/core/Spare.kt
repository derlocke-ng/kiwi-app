package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.doubleOrNull

/** The spare control node, as it says itself without a login: its machine, and when (epoch s) its copy of the network is from; null: none it could use. */
data class SpareSeen(val name: String, val copyAt: Long?)

/** What answers at the control node's other name. */
sealed interface OtherName {
    /** The control node itself: the spare took over, or both names changed places. */
    data object Control : OtherName

    data class Waits(val spare: SpareSeen) : OtherName
}

/** How a takeover goes: its [step] in the spare's words, or why it did not ([error]). [busy]: the control node answers and has something running: [Spare.take] with `anyway` goes on without its newest changes. */
data class TakeStep(val step: String, val error: String, val busy: Boolean)

/**
 * The spare control node (kiwi-server, docs/design/control-twice.md). A network has two names for it, `control.DOMAIN`
 * and `control-spare.DOMAIN`, one leads to each machine and both change in the same moment. So whoever finds the wrong
 * machine at one of them finds the control node at the other.
 */
object Spare {
    private const val CONTROL = "https://control."
    private const val OTHER = "https://control-spare."

    /** Whether [url] is by the spare's name. */
    internal fun isSpares(url: String): Boolean = url.startsWith(OTHER)

    /** The other of the two names for the page at [url]; null where it is none of them (a first machine's address). */
    fun other(url: String): String? = when {
        url.startsWith(CONTROL) -> OTHER + url.removePrefix(CONTROL)
        url.startsWith(OTHER) -> CONTROL + url.removePrefix(OTHER)
        else -> null
    }

    /**
     * Where a replaced control node, asked at [base], sends a controller ([body] of its 409 `not-in-charge`): only ever to
     * the other of the network's two names, whatever it says. One that was off while its spare took over may know no address
     * (`url` empty): the other name all the same. Null: that is not what it said.
     */
    internal fun sentTo(base: String, body: String): String? {
        if (!refused(body)) return null
        val url = runCatching { Json.parseToJsonElement(body).jsonObject.text("url") }.getOrNull()?.trimEnd('/')
        return other(base)?.takeIf { url.isNullOrEmpty() || it == url }
    }

    internal fun refused(body: String): Boolean =
        runCatching { Json.parseToJsonElement(body).jsonObject.text("error") }.getOrNull() == "not-in-charge"

    private fun api(membership: Membership, lookup: Lookup, token: String? = null): ControlApi? {
        if (membership.pin != null || membership.caPem.isBlank()) return null
        return other(membership.url)?.let { ControlApi(it, membership.caPem, token, lookup) }
    }

    /** What answers at the other name than [membership]'s; null: nothing, or a network without a spare. Blocks. */
    fun look(membership: Membership, lookup: Lookup): OtherName? {
        val api = api(membership, lookup) ?: return null
        return try {
            val charge = api.call("GET", "/api/charge", readSeconds = 8)
            when {
                charge.status != 200 -> null
                charge.text("role") == "acting" -> OtherName.Control
                charge.text("role") != "spare" -> null
                else -> {
                    val said = api.call("GET", "/api/spare", readSeconds = 8)
                    val name = said.text("name").orEmpty()
                    if (said.status != 200 || !said.json.yes("spare") || !isControllerName(name)) null
                    else OtherName.Waits(SpareSeen(name, (said.json["copy_at"] as? JsonPrimitive)?.doubleOrNull?.toLong()?.takeIf { it > 0 }))
                }
            }
        } catch (e: KiwiException) {
            null
        }
    }

    /** A takeover begun: [how] says how it goes, for who began it. */
    class Taking internal constructor(private val api: ControlApi) {
        /** Null: it is the spare no longer (it starts as the control node), or does not answer for a moment. Blocks. */
        fun how(): TakeStep? {
            val said = try {
                api.call("GET", "/api/spare", readSeconds = 8)
            } catch (e: KiwiException) {
                return null
            }
            if (said.status != 200 || !said.json.yes("spare")) return null
            return TakeStep(said.text("step").orEmpty(), said.text("error").orEmpty(), !said.text("busy").isNullOrEmpty())
        }
    }

    /** The spare takes over, a person asked for it with the control page's [password]. Blocks. */
    fun take(membership: Membership, password: String, anyway: Boolean, lookup: Lookup): Taking {
        val api = api(membership, lookup) ?: throw KiwiException(Problem.NoAnswer)
        val answer = api.call("POST", "/api/spare/take", JsonObject(mapOf("password" to JsonPrimitive(password), "anyway" to JsonPrimitive(anyway))), readSeconds = 120)
        val said = answer.text("error")
        when (answer.status) {
            202 -> Unit
            403 -> throw if (said == "wrong password") KiwiException(Problem.WrongPassword) else if (said == "on the VPN only") KiwiException(Problem.VpnOnly) else KiwiException(Problem.Refused, said = said)
            else -> throw KiwiException(Problem.Refused, said = said)
        }
        api.token = answer.text("ticket") ?: throw KiwiException(Problem.BadAnswer)
        return Taking(api)
    }

    private fun JsonObject.yes(key: String): Boolean = (this[key] as? JsonPrimitive)?.content == "true"
}
