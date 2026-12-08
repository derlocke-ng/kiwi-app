package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/** A machine a rule can name: its services (`cloud`, for cloud.papaya), and whether it is a master (masters are not named). */
data class Reachable(val name: String, val services: List<String>, val master: Boolean)

/**
 * Someone a rule is about: a group of the VPN ("group"), a linked network ("network") or a
 * group of the home network ("lan"); with what it may reach, as the fleet file says it, and the
 * page's sentence for it.
 */
data class Who(
    val kind: String,
    val name: String,
    val range: String,
    val reach: List<String>,
    val says: String,
    val devices: List<String>,
    val peers: Boolean,
    val internet: Boolean,
    val admin: Boolean,
)

/** Who may reach what (`kiwi-server access --porcelain`): every who, and the machines a rule can name. */
data class AccessView(val master: String, val who: List<Who>, val machines: List<Reachable>)

/** One machine in a reach: all of it, some of its services, some of its ports. */
data class MachineReach(val whole: Boolean = false, val services: Set<String> = emptySet(), val ports: List<String> = emptyList())

/**
 * A reach list as a page shows it (kiwi-server access.shape), and back: [all] everything,
 * [apps] every app, per machine its part, and [other] what is written in a way the page does
 * not take apart (an address, a linked network's machine): kept as it is.
 */
data class Reach(
    val all: Boolean,
    val apps: Boolean,
    val machines: Map<String, MachineReach>,
    val other: List<String>,
    /** Every node, also the ones added later (`nodes`): kept as that, never as a list of today's machines. */
    val nodes: Boolean = false,
) {
    fun list(): List<String> {
        if (all) return listOf("all")
        val out = mutableListOf<String>()
        if (apps) out += "apps"
        if (nodes) out += "nodes"
        for ((name, m) in machines) {
            if (!nodes) {
                if (m.whole) out += name else out += m.services.sorted().map { "$it.$name" }
            }
            out += m.ports.map { "$name:$it" }
        }
        return out + other
    }

    companion object {
        fun of(reach: List<String>, machines: List<Reachable>): Reach {
            val named = machines.filter { !it.master }.map { it.name }.toSet()
            val parts = named.associateWith { MachineReach() }.toMutableMap()
            val other = mutableListOf<String>()
            for (e in reach) {
                val host = e.substringBefore(':')
                val port = e.substringAfter(':', "")
                val service = host.substringBefore('.', "")
                val machine = host.substringAfter('.', "")
                when {
                    e == "all" || e == "apps" -> Unit
                    e == "nodes" -> Unit
                    host in parts -> parts[host] = parts.getValue(host).let { if (port.isNotEmpty()) it.copy(ports = it.ports + port) else it.copy(whole = true) }
                    machine in parts && port.isEmpty() && service.isNotEmpty() && !Regex("[0-9.]+").matches(host) ->
                        parts[machine] = parts.getValue(machine).let { it.copy(services = it.services + service) }
                    else -> other += e
                }
            }
            return Reach("all" in reach, "apps" in reach, parts, other, nodes = "nodes" in reach)
        }
    }
}

/** Who may reach what, read and changed through `/api/access` (kiwi-server 2.213.0 and newer). */
object Access {
    fun read(api: ControlApi): AccessView {
        val j = answered(api.call("GET", "/api/access"))
        return AccessView(
            master = j.text("master").orEmpty(),
            who = j.objects("who").mapNotNull { w ->
                val name = w.text("name")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                Who(
                    kind = w.text("kind").orEmpty().ifEmpty { "group" },
                    name = name,
                    range = w.text("range").orEmpty(),
                    reach = w.texts("reach"),
                    says = w.text("says").orEmpty(),
                    devices = w.texts("devices"),
                    peers = w.flag("peers"),
                    internet = w.flag("internet"),
                    admin = w.flag("admin"),
                )
            },
            machines = j.objects("machines").mapNotNull { m ->
                m.text("name")?.takeIf { it.isNotEmpty() }?.let { Reachable(it, m.texts("services"), m.flag("master")) }
            },
        )
    }

    /** What [who] may reach now; for a group of the VPN also whether its devices reach each other, the Internet, the admin pages. */
    fun save(api: ControlApi, who: Who): List<String> {
        val rule = mutableMapOf<String, kotlinx.serialization.json.JsonElement>("reach" to JsonArray(who.reach.map { JsonPrimitive(it) }))
        if (who.kind == "group") {
            rule["peers"] = JsonPrimitive(who.peers)
            rule["internet"] = JsonPrimitive(who.internet)
        }
        if (who.kind != "network") rule["admin"] = JsonPrimitive(who.admin)
        return post(api, JsonObject(mapOf("who" to JsonObject(mapOf(who.name to JsonObject(rule))))))
    }

    /** A new group of the VPN, starting with nothing, every app or everything ([startAs]: nothing, apps, all). */
    fun newGroup(api: ControlApi, name: String, startAs: String): List<String> {
        if (!Regex("[a-z0-9][a-z0-9-]{0,30}").matches(name)) throw KiwiException(Problem.BadName)
        return post(api, JsonObject(mapOf("new" to JsonPrimitive(name), "new_as" to JsonPrimitive(startAs))))
    }

    private fun post(api: ControlApi, body: JsonObject): List<String> = answered(api.call("POST", "/api/access", body)).texts("saved")

    private fun answered(answer: Answer): JsonObject = when (answer.status) {
        200 -> answer.json
        401, 403 -> throw KiwiException(Problem.LoggedOut)
        404, 405 -> throw KiwiException(Problem.OldControlNode)
        else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
    }

}
