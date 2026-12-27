package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * A network this one is linked to: where its names end and its addresses, what this network
 * shares with it, who of it may come ([from], empty: all of it), whether this network's devices
 * leave to the Internet through it ([exit], only [exitGroups] where named), whether it may
 * leave through this one ([internet]), and its CA's mark with why it is offered or not.
 */
data class Partner(
    val name: String,
    val domain: String,
    val mesh: String,
    val share: List<String>,
    val from: List<String>,
    val exit: Boolean,
    val exitGroups: List<String>,
    val internet: Boolean,
    val caMark: String,
    val caWhy: String,
)

/** The linked networks through `/api/federation` (kiwi-server 2.213.0 and newer). A new one is linked by both networks' link files ([Federation.linkFile], [Federation.take]). */
/** A network linked by its link file: its name and domain, and what the control node said of it. */
data class Linked(
    val network: String,
    val domain: String,
    val said: List<String>,
    val again: Boolean,
    /** Its CA's mark (32 hex digits) where its CA is taken here, else empty; [caWhy]: why it is or is not. */
    val caMark: String = "",
    val caWhy: String = "",
    /**
     * What this network signed for the other's machines where both share a domain (kiwi-server 749): a file
     * ([SignedBack.file], its name) that goes back to the other network's admin. Nothing secret in it.
     */
    val signed: SignedBack? = null,
    /** The masters that wait for an Apply to bring the link in (kiwi-server 2.361). */
    val apply: List<String> = emptyList(),
) {
    companion object {
        /** Whether [text] is a link file of a linked network as kiwi-server writes it (`federation: 1`). */
        fun isLinkFile(text: String): Boolean = Regex("(?m)^federation(-signed)?:\\s*1\\s*$").containsMatchIn(text)
    }
}

/** A file for the other network's admin: its name and its text. */
data class SignedBack(val file: String, val text: String)

/** The link file names a network linked already: taken again only when asked ([network]: which). */
class LinkedAlready(val network: String, said: String) : TurnedDown(said)

object Federation {
    /**
     * This network's link file (kiwi-server 583, the page's "Download link file"): text for the
     * other network's owner. Nothing secret in it; it does not run out.
     */
    fun linkFile(api: ControlApi): String {
        val answer = api.call("POST", "/api/federation/invite", JsonObject(emptyMap()))
        return when (answer.status) {
            200 -> answer.text("card")?.takeIf { it.isNotBlank() } ?: throw KiwiException(Problem.BadAnswer)
            401, 403 -> throw KiwiException(Problem.LoggedOut)
            404, 405 -> throw KiwiException(Problem.OldControlNode)
            else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
        }
    }

    /** Take another network's link file: linked, or refused with why; [again] takes one linked already anew. */
    fun take(api: ControlApi, card: String, again: Boolean = false): Linked {
        val body = JsonObject(mapOf("card" to JsonPrimitive(card.trim())) + (if (again) mapOf("again" to JsonPrimitive(true)) else emptyMap()))
        val answer = api.call("POST", "/api/federation/accept", body)
        return when (answer.status) {
            200 -> Linked(
                answer.text("network").orEmpty(),
                answer.text("domain").orEmpty(),
                when (val s = answer.json["said"]) {
                    is kotlinx.serialization.json.JsonArray -> s.mapNotNull { (it as? JsonPrimitive)?.content }
                    is JsonPrimitive -> listOf(s.content)
                    else -> emptyList()
                }.filter { it.isNotBlank() },
                answer.json.flag("again"),
                caMark = answer.text("ca_mark").orEmpty(),
                caWhy = answer.text("ca_why").orEmpty(),
                apply = answer.json.texts("apply").filter { isControllerName(it) || isDeviceName(it) },
                signed = (answer.json["signed"] as? JsonObject)?.let { b ->
                    b.text("text")?.takeIf { it.isNotBlank() }?.let { SignedBack(b.text("file").orEmpty().ifEmpty { "signed.yml" }, it) }
                },
            )
            // linked already (it names the network); another 409 (a VPN subnet that clashes, the store closed) is a refusal
            409 -> answer.text("network")?.takeIf { it.isNotEmpty() }?.let { throw LinkedAlready(it, answer.text("error").orEmpty()) }
                ?: throw KiwiException(Problem.Refused, said = answer.text("error"))
            400 -> throw FormRefused(answer.text("error").orEmpty(), (answer.json["wrong"] as? JsonObject)?.mapValues { (it.value as? JsonPrimitive)?.content.orEmpty() }.orEmpty())
            401, 403 -> throw KiwiException(Problem.LoggedOut)
            404, 405 -> throw KiwiException(Problem.OldControlNode)
            else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
        }
    }

    fun read(api: ControlApi): List<Partner> {
        val j = answered(api.call("GET", "/api/federation"))
        return j.entries.mapNotNull { (name, v) ->
            val p = v as? JsonObject ?: return@mapNotNull null
            val exit = p["exit"]
            Partner(
                name = name,
                domain = p.text("domain").orEmpty(),
                mesh = p.text("mesh").orEmpty(),
                share = p.texts("share"),
                from = p.texts("from"),
                exit = (exit as? JsonArray)?.isNotEmpty() ?: ((exit as? JsonPrimitive)?.content == "true"),
                exitGroups = (exit as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content }.orEmpty(),
                internet = p.flag("internet"),
                caMark = p.text("ca_mark").orEmpty(),
                caWhy = p.text("ca_why").orEmpty(),
            )
        }.sortedBy { it.name }
    }

    /** Save who of [p] may come and the ways to the Internet; what it may reach is "who may reach what". */
    fun save(api: ControlApi, p: Partner) {
        val exit = if (!p.exit) JsonPrimitive(false) else if (p.exitGroups.isEmpty()) JsonPrimitive(true) else JsonArray(p.exitGroups.map { JsonPrimitive(it) })
        val rule = JsonObject(mapOf("from" to JsonArray(p.from.map { JsonPrimitive(it) }), "exit" to exit, "internet" to JsonPrimitive(p.internet)))
        answered(api.call("POST", "/api/federation", JsonObject(mapOf(p.name to rule))))
    }

    private fun answered(answer: Answer): JsonObject = when (answer.status) {
        200 -> answer.json
        401, 403 -> throw KiwiException(Problem.LoggedOut)
        404, 405 -> throw KiwiException(Problem.OldControlNode)
        else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
    }
}
