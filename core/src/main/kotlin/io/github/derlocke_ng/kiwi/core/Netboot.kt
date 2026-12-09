package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import java.time.Instant
import java.time.ZoneId

/**
 * A machine's reinstall over the network, as `GET /api/machines/{name}/netboot` gives it
 * (kiwi-server pull request 594). [state]: none, waiting (its installer is being made or waits
 * on the control node), held (its netboot node holds it: the disk is wiped at its next network
 * boot), fetched (it installs itself), failed ([why]). [until]: how long it waits, seconds since
 * 1970, or null. [node]: the netboot node it uses. [can]: a reinstall can be asked for as things
 * are, else [cantWhy], the control node's reason without the machine's own name in front.
 */
data class NetbootState(
    val state: String,
    val until: Long?,
    val node: String,
    val why: String,
    val job: String,
    val can: Boolean,
    val cantWhy: String,
) {
    /** It waits on its netboot node, or its installer is being made: Cancel takes it back. */
    val waits: Boolean get() = state == "waiting" || state == "held"
}

object Netboot {
    private fun path(name: String): String {
        if (!isDeviceName(name)) throw KiwiException(Problem.BadName)
        return "/api/machines/$name/netboot"
    }

    /** Where its reinstall is at, and whether one can be asked for; null from an older control node. */
    fun state(api: ControlApi, name: String): NetbootState? {
        val answer = api.call("GET", path(name))
        if (answer.status in setOf(404, 405) && answer.text("error") == null) return null
        val j = answered(answer)
        val why = j.text("cant_why").orEmpty().removePrefix("$name: ")
        return NetbootState(
            state = j.text("state").orEmpty().ifEmpty { "none" },
            until = (j["until"] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.toLong(),
            node = j.text("node").orEmpty(),
            why = j.text("why").orEmpty(),
            job = j.text("job").orEmpty(),
            can = (j["can"] as? JsonPrimitive)?.booleanOrNull == true,
            cantWhy = why.replaceFirstChar { it.uppercase() },
        )
    }

    /** Reinstall it over the network: its disk is wiped at its next network boot. [restart]: at once, once its netboot node holds the installer. The job. */
    fun start(api: ControlApi, name: String, restart: Boolean): String =
        job(answered(api.call("POST", path(name), JsonObject(mapOf("restart" to JsonPrimitive(restart))), readSeconds = 60)))

    /** It waits for no reinstall any more. The job that tells its netboot node. */
    fun cancel(api: ControlApi, name: String): String =
        job(answered(api.call("DELETE", path(name), readSeconds = 60)))

    /** [until] as a clock in [zone]: "HH:MM", and whether that is a later day than [now]'s. */
    fun clockAt(until: Long, now: Long, zone: ZoneId): Pair<String, Boolean> {
        val at = Instant.ofEpochSecond(until).atZone(zone)
        val today = Instant.ofEpochSecond(now).atZone(zone).toLocalDate()
        return "%02d:%02d".format(at.hour, at.minute) to at.toLocalDate().isAfter(today)
    }

    // the job goes into a path to be followed: only a job id as the control node makes them
    private fun job(j: JsonObject): String = j.text("job")?.takeIf { Jobs.isJobId(it) } ?: throw KiwiException(Problem.BadAnswer)

    private fun answered(answer: Answer): JsonObject = when (answer.status) {
        200 -> answer.json
        401, 403 -> throw KiwiException(Problem.LoggedOut)
        404, 405 -> if (answer.text("error") == null) throw KiwiException(Problem.OldControlNode) else throw KiwiException(Problem.Refused, said = answer.text("error"))
        // the secret store is closed, or a gateway: the control node is not there for this now
        502, 503, 504 -> throw KiwiException(Problem.NoAnswer, said = answer.text("error"))
        else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
    }
}
