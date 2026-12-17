package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

/** A piece of a job's log from [Jobs.log]: the text from where the last piece ended, where this one ends, and how the job is. */
data class LogPiece(val text: String, val offset: Long, val state: String)

/**
 * Actions as jobs (`POST /api/jobs`): the same actions as the control page's buttons, run on
 * the control node. The app starts them and follows their logs; it never runs one itself.
 */
object Jobs {
    /** How a job ends: it ran through, or it did not. Before that it is "waiting", then "running". */
    val ENDED = setOf("ok", "failed", "restarted", "stopped")

    /** What a job's name looks like: its day and time, then a few hex digits (20261118-054012-a1b2c3). */
    fun isJobId(id: String): Boolean = Regex("[0-9]{8}-[0-9]{6}-[0-9a-f]{1,16}").matches(id)

    /** Start [action] on [hosts] (none: what the action means for the whole network). Returns the job's name. */
    fun start(api: ControlApi, action: String, hosts: List<String> = emptyList(), at: String = "", module: String = "", only: Boolean = false): String {
        if (hosts.any { !isControllerName(it) && !isDeviceName(it) }) throw KiwiException(Problem.BadName)
        val body = JsonObject(
            mapOf(
                "action" to JsonPrimitive(action),
                "hosts" to JsonArray(hosts.map { JsonPrimitive(it) }),
                "at" to JsonPrimitive(at),
                "module" to JsonPrimitive(module),
            ) + (if (only) mapOf("only" to JsonPrimitive(true)) else emptyMap()),
        )
        val answer = api.call("POST", "/api/jobs", body)
        val json = answered(answer)
        return json.text("job")?.takeIf { isJobId(it) } ?: throw KiwiException(Problem.BadAnswer)
    }

    /** How a job is now. */
    fun get(api: ControlApi, id: String): Job {
        if (!isJobId(id)) throw KiwiException(Problem.BadAnswer)
        val j = answered(api.call("GET", "/api/jobs/$id"))
        val summary = (j["summary"] as? JsonObject)?.let { s ->
            JobSummary(
                (s["steps"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>().mapNotNull { o ->
                    val name = o.text("name")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                    JobStep(name, o.text("state").orEmpty(), o.text("step").orEmpty(), o.text("error").orEmpty())
                },
                s.text("stopped").orEmpty(),
                s.texts("left").filter { isControllerName(it) || isDeviceName(it) },
            )
        }
        return Job(
            j.text("id") ?: id, j.text("action").orEmpty(), j.texts("hosts"), j.text("user").orEmpty(), j.text("state").orEmpty(), j.text("module"),
            summary, (j["restarts_control"] as? JsonPrimitive)?.content == "true",
        )
    }

    /** A job's log as text, only its errors, its changes or all of it (kiwi-server 648); all of it where the control node cannot filter. */
    fun shownLog(api: ControlApi, id: String, show: String): String {
        if (!isJobId(id) || show !in setOf("errors", "changes", "all")) throw KiwiException(Problem.BadAnswer)
        val (status, text) = api.text("/api/jobs/$id/log?text=1&show=$show")
        return when (status) {
            200 -> text
            401, 403 -> throw KiwiException(Problem.LoggedOut)
            404 -> throw KiwiException(Problem.JobRefused, said = "no such job")
            else -> throw KiwiException(Problem.BadAnswer)
        }
    }

    /** Stop a running job (kiwi-server 676): whether it was running. It ends as "stopped"; what it left can be retried. */
    fun stop(api: ControlApi, id: String): Boolean {
        if (!isJobId(id)) throw KiwiException(Problem.BadAnswer)
        return (answered(api.call("POST", "/api/jobs/$id/stop"))["stopped"] as? JsonPrimitive)?.content == "true"
    }

    /**
     * The same [action] again on [hosts], as the page's Retry and Skip do (`POST /run`, its form,
     * a host field for each machine): the new job's name.
     */
    fun again(api: ControlApi, action: String, hosts: List<String>): String {
        if (hosts.isEmpty() || hosts.any { !isControllerName(it) && !isDeviceName(it) } || !Regex("[a-z][a-z0-9-]{0,31}").matches(action)) {
            throw KiwiException(Problem.BadName)
        }
        return when (val sent = Places.send(api, "/run", listOf("action" to action) + hosts.map { "host" to it })) {
            is Sent.Job -> sent.id.takeIf { isJobId(it) } ?: throw KiwiException(Problem.BadAnswer)
            is Sent.Said -> throw KiwiException(Problem.JobRefused, said = sent.text.ifEmpty { null })
            else -> throw KiwiException(Problem.BadAnswer)
        }
    }

    /** The log of a job from [offset] on: called again with the offset it gives, it follows the job. */
    fun log(api: ControlApi, id: String, offset: Long = 0): LogPiece {
        if (!isJobId(id)) throw KiwiException(Problem.BadAnswer)
        val j = answered(api.call("GET", "/api/jobs/$id/log?offset=${offset.coerceAtLeast(0)}"))
        return LogPiece(j.text("text").orEmpty(), (j["offset"] as? JsonPrimitive)?.longOrNull ?: offset, j.text("state").orEmpty())
    }

    /** A job's whole log, as text: to keep or to pass on. */
    fun wholeLog(api: ControlApi, id: String): String {
        if (!isJobId(id)) throw KiwiException(Problem.BadAnswer)
        val (status, text) = api.text("/api/jobs/$id/log?text=1")
        return when (status) {
            200 -> text
            401, 403 -> throw KiwiException(Problem.LoggedOut)
            404 -> throw KiwiException(Problem.JobRefused, said = "no such job")
            else -> throw KiwiException(Problem.BadAnswer)
        }
    }

    /** What kind of thing an action is, as the control page's Activity sorts them: change, update, backup, start; else "". */
    fun kindOf(action: String): String = KIND[action].orEmpty()

    private val KIND = mapOf(
        "apply" to "change", "setup" to "change", "restore" to "change", "move" to "change", "move-gone" to "change",
        "switch" to "change", "remove" to "change", "adopt" to "change", "rotate" to "change", "rotate-seed" to "change",
        "rotate-ring" to "change", "rotate-luks" to "change", "erase" to "change", "update" to "update", "backup" to "backup", "save" to "backup",
        "prune" to "backup", "start-new" to "backup", "reboot" to "start", "wake" to "start", "poweroff" to "start", "unlock" to "start",
        "firmware" to "update", "firmware-now" to "update", "netboot" to "change",
    )

    private fun answered(answer: Answer): JsonObject = when (answer.status) {
        200 -> answer.json
        401, 403 -> throw KiwiException(Problem.LoggedOut)
        404 -> throw if (answer.text("error") == null) KiwiException(Problem.OldControlNode) else KiwiException(Problem.JobRefused, said = answer.text("error"))
        405 -> throw KiwiException(Problem.OldControlNode)
        // a gateway (Kiwi Server restarting, say): the control node is not there for a moment
        502, 503, 504 -> throw KiwiException(Problem.NoAnswer, said = answer.text("error"))
        else -> throw KiwiException(Problem.JobRefused, said = answer.text("error"))
    }
}
