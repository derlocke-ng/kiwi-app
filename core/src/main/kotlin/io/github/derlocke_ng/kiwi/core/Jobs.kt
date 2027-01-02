package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * A piece of a job's log from [Jobs.log]: the text from where the last piece ended, where this one ends, and how the job
 * is; while it waits in the control node's queue, for what ([waits], its words; "" where it does not say).
 */
data class LogPiece(val text: String, val offset: Long, val state: String, val waits: String = "")

/**
 * Actions as jobs (`POST /api/jobs`): the same actions as the control page's buttons, run on
 * the control node. The app starts them and follows their logs; it never runs one itself.
 */
object Jobs {
    /** How a job ends: it ran through, or it did not. Before that it is "waiting", then "running". */
    val ENDED = setOf("ok", "failed", "restarted", "stopped")

    /** An SSH host key's fingerprint as the control node names it, with its kind: "SHA256:… (ED25519)". */
    private val HOST_KEY = Regex("SHA256:[A-Za-z0-9+/]{43}( \\([A-Za-z0-9-]{1,20}\\))?")

    /** What a job's name looks like: its day and time, then a few hex digits (20261118-054012-a1b2c3). */
    fun isJobId(id: String): Boolean = Regex("[0-9]{8}-[0-9]{6}-[0-9a-f]{1,16}").matches(id)

    /**
     * Start [action] on [hosts] (none: what the action means for the whole network). Returns the job's name.
     * [again]: a server installed before is installed again, everything on it gone. Never Kiwi's own guess: the control
     * node's step says it ([StepAction.again]), with the mark of the question answered ([confirmed]); without it a setup only sets up. [SwitchWaits] where a key's switch would cut devices off.
     */
    fun start(
        api: ControlApi, action: String, hosts: List<String> = emptyList(), at: String = "", module: String = "", only: Boolean = false,
        again: Boolean = false, confirmed: String = "",
    ): String {
        if (hosts.any { !isControllerName(it) && !isDeviceName(it) }) throw KiwiException(Problem.BadName)
        val body = JsonObject(
            mapOf(
                "action" to JsonPrimitive(action),
                "hosts" to JsonArray(hosts.map { JsonPrimitive(it) }),
                "at" to JsonPrimitive(at),
                "module" to JsonPrimitive(module),
            ) + (if (only) mapOf("only" to JsonPrimitive(true)) else emptyMap()) + (if (again) mapOf("again" to JsonPrimitive(true)) else emptyMap()) +
                (if (confirmed.isNotEmpty()) mapOf("confirmed" to JsonPrimitive(confirmed)) else emptyMap()),
        )
        val answer = api.call("POST", "/api/jobs", body)
        SwitchWaits.of(answer)?.let { throw it }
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
            (j["retry"] as? JsonObject)?.let { r -> Retry(r.texts("hosts"), r.texts("skip"), r.text("ask").orEmpty()) }?.takeIf { it.hosts.isNotEmpty() },
            "retry" in j,
            person = j.text("person").orEmpty(),
            waits = waitsOf(j),
            said = j.text("said").orEmpty(),
            error = j.text("error").orEmpty(),
            goesOn = (j["goes_on"] as? JsonPrimitive)?.content == "true",
            hostKeys = if (j.text("reason") == "host-key-new") j.texts("fingerprints").filter(HOST_KEY::matches) else emptyList(),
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

    /** What Retry runs again, as the page counts it: what failed and what was not reached; of one that was cut off, what it was at too. */
    fun unfinished(job: Job, state: String): List<String> {
        val open = if (state in setOf("restarted", "stopped")) setOf("failed", "left", "waiting", "running") else setOf("failed", "left")
        val summary = job.summary ?: return emptyList()
        val hosts = (summary.steps.filter { it.state in open }.map { it.name } + summary.left).distinct()
        return hosts.takeIf { state in setOf("failed", "restarted", "stopped") && mayRunAgain(job, it) }.orEmpty()
    }

    /**
     * Whether [job] can run again on [hosts] by its action alone: several machines for Apply and Update only, and
     * nothing that was asked with more than machines (a snapshot's time, an app): that would be another job.
     */
    fun mayRunAgain(job: Job, hosts: List<String>): Boolean =
        job.module.isNullOrEmpty() && when (hosts.size) {
            0 -> false
            1 -> job.action in MANY || job.action in PLAIN
            else -> job.action in MANY
        }

    private val MANY = setOf("apply", "update")
    private val PLAIN = setOf("status", "plan", "check", "backup", "unlock", "wake", "reboot", "mtu")

    /**
     * The job [id] again as it was asked (its app, its snapshot), on the machines its `retry` names; with [skip] without
     * those that failed (kiwi-server 2.411): the new job's name.
     */
    fun again(api: ControlApi, id: String, skip: Boolean): String {
        if (!isJobId(id)) throw KiwiException(Problem.BadAnswer)
        val j = answered(api.call("POST", "/api/jobs/$id/again", JsonObject(if (skip) mapOf("skip" to JsonPrimitive(true)) else emptyMap())))
        return j.text("job")?.takeIf { isJobId(it) } ?: throw KiwiException(Problem.BadAnswer)
    }

    /**
     * The same [action] again on [hosts], as the page's Retry and Skip do: the new job's name. Several machines go to
     * `/run-many`: `/run` takes one, and would run the last of them only.
     */
    fun again(api: ControlApi, action: String, hosts: List<String>): String {
        if (hosts.isEmpty() || hosts.any { !isControllerName(it) && !isDeviceName(it) } || !Regex("[a-z][a-z0-9-]{0,31}").matches(action)) {
            throw KiwiException(Problem.BadName)
        }
        if (hosts.size > 1 && action !in MANY) throw KiwiException(Problem.JobRefused)
        return when (val sent = Places.send(api, if (action in MANY) "/run-many" else "/run", listOf("action" to action) + hosts.map { "host" to it })) {
            is Sent.Job -> sent.id.takeIf { isJobId(it) } ?: throw KiwiException(Problem.BadAnswer)
            is Sent.Said -> throw KiwiException(Problem.JobRefused, said = sent.text.ifEmpty { null })
            else -> throw KiwiException(Problem.BadAnswer)
        }
    }

    /** The log of a job from [offset] on: called again with the offset it gives, it follows the job. */
    fun log(api: ControlApi, id: String, offset: Long = 0): LogPiece {
        if (!isJobId(id)) throw KiwiException(Problem.BadAnswer)
        val j = answered(api.call("GET", "/api/jobs/$id/log?offset=${offset.coerceAtLeast(0)}"))
        return LogPiece(j.text("text").orEmpty(), (j["offset"] as? JsonPrimitive)?.longOrNull ?: offset, j.text("state").orEmpty(), waitsOf(j))
    }

    /** What a waiting job waits for, in the control node's words ("2 jobs before it"): only while it does. */
    private fun waitsOf(j: JsonObject): String = j.text("waits").orEmpty().trim().trimEnd('.').takeIf { j.text("state") == "waiting" }.orEmpty()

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
