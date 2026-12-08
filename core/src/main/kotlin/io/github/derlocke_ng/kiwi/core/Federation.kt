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

/** The linked networks through `/api/federation` (kiwi-server 2.213.0 and newer). Linking a new one needs both fleets: that stays with the control page. */
object Federation {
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
