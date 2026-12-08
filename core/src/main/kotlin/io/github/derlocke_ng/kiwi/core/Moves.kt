package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** A part of a machine that another machine keeps ready: its copy's [age] in seconds, null while there is none. */
data class Standby(val part: String, val readyOn: String, val age: Long?)

/** What a machine's part can do, as its Services tab: its [parts], the machines of its kind ([targets]), and its [standby]. */
data class MoveChoice(val parts: List<String>, val targets: List<String>, val standby: List<Standby>)

/**
 * What moving a part would do, as the Move page shows it, before anything is done: [steps] in
 * order and [notes]; [stops] not empty: it cannot be done as things are. [name] is the name it keeps.
 */
data class MovePlan(val part: String, val name: String, val steps: List<String>, val notes: List<String>, val stops: List<String>)

/** Move a part, Keep it ready (kiwi-server's pull request 560); the move and the switch are jobs. */
object Moves {
    /** `GET /api/hosts/{name}/move`; null from an older control node. */
    fun choice(api: ControlApi, host: String): MoveChoice? {
        val j = answered(api.call("GET", "/api/hosts/${checked(host)}/move")) ?: return null
        return MoveChoice(j.texts("parts"), j.texts("targets"), standby(j))
    }

    /** `GET /api/hosts/{name}/move?part=&to=[&gone=1]`: [gone], the machine is dead and the part comes from its newest backup. */
    fun plan(api: ControlApi, host: String, part: String, to: String, gone: Boolean): MovePlan {
        if (!isModuleName(part)) throw KiwiException(Problem.BadName)
        val j = answered(api.call("GET", "/api/hosts/${checked(host)}/move?part=$part&to=${checked(to)}" + if (gone) "&gone=1" else ""))
            ?: throw KiwiException(Problem.OldControlNode)
        return MovePlan(j.text("part").orEmpty().ifEmpty { part }, j.text("name").orEmpty(), j.texts("steps"), j.texts("notes"), j.texts("stops"))
    }

    /** `POST /api/hosts/{name}/keep-ready`: [to] keeps [part] ready, then both are applied. Returns the job. */
    fun keepReady(api: ControlApi, host: String, part: String, to: String): String {
        if (!isModuleName(part)) throw KiwiException(Problem.BadName)
        val body = JsonObject(mapOf("part" to JsonPrimitive(part), "to" to JsonPrimitive(checked(to))))
        val j = answered(api.call("POST", "/api/hosts/${checked(host)}/keep-ready", body)) ?: throw KiwiException(Problem.OldControlNode)
        return j.text("job")?.takeIf { it.isNotEmpty() } ?: throw KiwiException(Problem.BadAnswer)
    }

    private fun checked(name: String): String = name.also { if (!isDeviceName(it)) throw KiwiException(Problem.BadName) }

    private fun isModuleName(part: String) = Regex("[a-z0-9][a-z0-9-]{0,40}").matches(part)

    private fun standby(j: JsonObject) = j.objects("standby").mapNotNull { s ->
        val part = s.text("part")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        val on = s.text("ready_on")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        Standby(part, on, (s["age"] as? JsonPrimitive)?.content?.toDoubleOrNull()?.toLong())
    }

    /** The answer, or null where the control node knows no such route (`{"detail": "Not Found"}`). */
    private fun answered(answer: Answer): JsonObject? = when (answer.status) {
        200 -> answer.json
        401, 403 -> throw KiwiException(Problem.LoggedOut)
        404, 405 -> if (answer.text("error") == null) null else throw KiwiException(Problem.Refused, said = answer.text("error"))
        else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
    }
}
