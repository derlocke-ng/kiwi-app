package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

/**
 * A person's computer the network looks after (a client): whether its agent reports now ("on"),
 * did once ("away") or never; when it last did; what it runs; whether the network manages it.
 */
data class Computer(
    val name: String,
    val state: String,
    val seen: Long?,
    val os: String,
    val agent: String,
    val managed: Boolean,
    val boxOf: String,
    /** The site it reports from, as the Machines page places it, or "elsewhere"; empty from an older control node. */
    val where: String = "",
    /** How far its clock is off while its reports are refused for that (kiwi-server 2.367); [state] is then "away" or "never". */
    val clock: ClockOff? = null,
    /** It reports, and no time server keeps its clock right. */
    val unsynced: Boolean = false,
)

/** An order for an agent and what came of it: waiting, sent, ok, failed, gone (not taken in time); [said] its agent's words. */
data class Order(val host: String, val what: String, val state: String, val said: String, val at: Long?)

/** People's computers through `/api/clients`, `/api/orders` and `/api/client/invite`. */
object Computers {
    fun read(api: ControlApi): List<Computer> {
        val j = answered(api.call("GET", "/api/clients"))
        return j.objects("clients").mapNotNull { c ->
            val name = c.text("name")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val facts = c["facts"] as? JsonObject ?: JsonObject(emptyMap())
            Computer(
                name = name,
                state = c.text("state").orEmpty(),
                seen = (c["seen"] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.toLong(),
                os = facts.text("os").orEmpty(),
                agent = facts.text("agent").orEmpty(),
                managed = c.text("kind") == "managed",
                boxOf = c.text("box_of").orEmpty(),
                where = c.text("where").orEmpty(),
                clock = (c["clock_off"] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.let { ClockOff.of(it.toLong()) },
                unsynced = c.text("state") == "on" && facts.text("clock") == "no",
            )
        }
    }

    /** An order for a computer's agent: "update" its system, or "profile" (the network's CA and VPN set up again). Taken within a minute. */
    fun order(api: ControlApi, name: String, what: String) {
        if (!isDeviceName(name) || what !in setOf("update", "profile")) throw KiwiException(Problem.BadName)
        answered(api.call("POST", "/api/orders", JsonObject(mapOf("host" to JsonPrimitive(name), "what" to JsonPrimitive(what)))))
    }

    /** The orders of the last hours, newest last. */
    fun orders(api: ControlApi): List<Order> {
        val j = answered(api.call("GET", "/api/orders"))
        return j.objects("orders").mapNotNull { o ->
            val host = o.text("host")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            Order(host, o.text("what").orEmpty(), o.text("state").orEmpty(), o.text("said").orEmpty(), (o["at"] as? JsonPrimitive)?.content?.toDoubleOrNull()?.toLong())
        }
    }

    /** A computer's one-time join code, for Kiwi Agent on it: shown this once. */
    fun joinCode(api: ControlApi, name: String): ShownOnce? {
        if (!isDeviceName(name)) throw KiwiException(Problem.BadName)
        val j = answered(api.call("POST", "/api/client/invite", JsonObject(mapOf("name" to JsonPrimitive(name)))))
        val code = j.text("code")?.takeIf { it.isNotEmpty() } ?: return null
        return ShownOnce(name, code, "", "")
    }

    /** An invite for another computer that manages the network (a phone, a laptop with the app): its link, shown this once. */
    /** A desktop out of the network, as the page's Remove (kiwi-server 583). Returns the desktops left. */
    fun remove(api: ControlApi, name: String): List<Computer> {
        if (!isDeviceName(name)) throw KiwiException(Problem.BadName)
        val answer = api.call("DELETE", "/api/desktops/$name")
        if (answer.status == 404 && answer.text("error") == null) throw KiwiException(Problem.OldControlNode)
        answered(answer)
        return read(api)
    }

    fun invite(api: ControlApi): String =
        answered(api.call("POST", "/api/invite")).text("link")?.takeIf { it.startsWith("https://") && "#join=" in it } ?: throw KiwiException(Problem.BadAnswer)

    private fun answered(answer: Answer): JsonObject = when (answer.status) {
        200 -> answer.json
        401, 403 -> throw KiwiException(Problem.LoggedOut)
        404, 405 -> throw KiwiException(Problem.OldControlNode)
        else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
    }
}
