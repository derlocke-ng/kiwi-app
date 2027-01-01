package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

/** A machine as the fleet file has it: one entry of `kiwi-server list --porcelain`. */
data class Machine(
    val name: String,
    val hostname: String,
    val role: String,
    val target: String,
    /** Where it stands on the way to a running machine, and the next step in words. */
    val phase: String,
    val next: String,
    val modules: List<String>,
    /** The web addresses of its services; [adminSites] are the ones for the owner only. */
    val sites: List<String>,
    val adminSites: Set<String>,
    val errors: List<String>,
    val warnings: List<String>,
    /** Where it stands: its site, "home" where none is set. */
    val site: String = "home",
    /** The master this machine stands by for (the same master on a second box), or empty. */
    val standbyOf: String = "",
    /** Its address on the VPN; with several masters in use, its address on each ([places], master to address). */
    val vpnIp: String = "",
    val places: List<Pair<String, String>> = emptyList(),
) {
    /** A master or a master's standby: the network's middle, listed above the sites. */
    val isMaster: Boolean get() = role == "master" || standbyOf.isNotEmpty()
}

/** A web address a machine serves. */
data class Service(val address: String, val machine: String, val admin: Boolean)

/** A master in use: its name and its mesh range. */
data class MasterInUse(val name: String, val mesh: String)

/**
 * The fleet as the control node lists it. [changed]: the machines whose changes a person still
 * has to apply (their settings changed, a new kiwi-server release, something that reaches
 * them); not those that keep themselves current. [masters]: the masters in use, each with its
 * range; [exits]: the master each VPN group's Internet leaves through.
 */
data class Network(
    val domain: String,
    val machines: List<Machine>,
    val changed: List<String> = emptyList(),
    val masters: List<MasterInUse> = emptyList(),
    val exits: Map<String, String> = emptyMap(),
    /** Machines that differ only by a newer kiwi-server release: Update everything brings it (not Apply). */
    val newerRelease: List<String> = emptyList(),
    /** Restored from a network backup and not yet published: nothing reaches the machines until then. */
    val restored: Restored? = null,
) {
    val services: List<Service>
        get() = machines.flatMap { m -> m.sites.map { Service(it, m.name, it in m.adminSites) } }
}

/**
 * A network restored from a network backup that waits to be published; [at] in seconds since 1970, where said. [controllers]:
 * whose key opens the secret store again; one removed since that backup is among them, and only a person can tell.
 */
data class Restored(val at: Long?, val controllers: List<String> = emptyList())

/** How a machine was at the last look. */
enum class State { Ok, Warn, Bad, Down, Unknown }

/**
 * A container on a machine as the last look saw it. [stack] it belongs to the machine's stack
 * (only those are started and stopped from here); [asleep] a game server nobody plays on.
 */
data class Container(val name: String, val image: String, val state: String, val health: String, val running: Boolean, val asleep: Boolean, val stack: Boolean) {
    /** Whether it works as it should: running and not unhealthy, or asleep. */
    val well: Boolean get() = asleep || (running && health != "unhealthy")
}

/** A machine that keeps other machines' backups: whose, how many versions of each, and how much room is left. */
data class BackupStore(val clients: List<Pair<String, Int>>, val freeKib: Long?)

/** One of Kiwi's own systemd units on a machine (the update, the runbook, the role): active, failed, inactive. */
data class KiwiUnit(val name: String, val active: String, val sub: String)

/** What the last look found on one machine: one entry of `kiwi-server status --porcelain`. */
data class Health(
    val machine: String,
    val state: State,
    val problems: List<String>,
    val notes: List<String>,
    val containers: List<Container> = emptyList(),
    val units: List<KiwiUnit> = emptyList(),
    val backupStore: BackupStore? = null,
    /** The same problems with what the page says to them: a hint and its buttons. */
    val troubles: List<Trouble> = emptyList(),
)

/**
 * What a person can do about a problem, as the page's buttons (kiwi-server's facts.ACTIONS):
 * a job to [run] on the machine (with [part] for one part), or a page of the control node
 * ([app] names it for an app: `unlock-picture`, `backups`, `recovery`).
 */
data class ProblemAction(val label: String, val run: String, val part: String, val app: String)

/** A problem of a machine with its [hint] in words and its [actions]. */
data class Trouble(val text: String, val hint: String, val actions: List<ProblemAction>)

/** The control node's last look at every machine. [at] is its time, in seconds since 1970. */
data class Look(val at: Long?, val health: Map<String, Health>, val error: String?, val emergencies: List<Emergency> = emptyList(), val down: List<Down> = emptyList()) {
    fun stateOf(machine: String): State = health[machine]?.state ?: State.Unknown

    /** Silent, and for no known reason: neither restarting as planned nor waiting for unlock. Its apps then come from their last backup. */
    fun looksLost(machine: String): Boolean =
        stateOf(machine) == State.Down && down.none { it.name == machine } && health[machine]?.troubles.orEmpty().none { t -> t.actions.any { it.run == "unlock" } }
}

/** A task the control node ran or runs: an apply, an update, a backup. */
/** [module] tells actions apart that share a name (a netboot job with "cancel" cancels a reinstall); null where the control node does not say. */
data class Job(
    val id: String,
    val action: String,
    val machines: List<String>,
    val user: String,
    val state: String,
    val module: String? = null,
    /** Each machine's part of it, where the control node says (kiwi-server 648). */
    val summary: JobSummary? = null,
    /** It applies the control node's own machine: the control node goes away for a moment and comes back. */
    val restartsControl: Boolean = false,
    /** What Retry and Skip run on, as the control node says it; null: no Retry, or not said ([retrySaid]). */
    val retry: Retry? = null,
    /** Whether the control node says it at all (kiwi-server 2.411): an older one leaves it to [Jobs.unfinished]. */
    val retrySaid: Boolean = false,
    /** Whom the controller that started it ([user]) belongs to (kiwi-server 970); "" where nobody is set, or an older one. */
    val person: String = "",
    /** Why it failed, in the control node's one sentence ("" where it says none). */
    val error: String = "",
    /** What it waits for in the control node's queue, in its words; "" where it does not wait or an older one does not say. */
    val waits: String = "",
    /** A master that was not told of the machine it set up or adopted, in the control node's words (kiwi-server 2.444); "" else. */
    val said: String = "",
    /** The control node's own apply, still running after the restart it made: nothing can stop it (kiwi-server after 2.450.0). */
    val goesOn: Boolean = false,
    /** It ended because nobody compared the machine's SSH host key yet: the ones it shows, Ed25519 first ([AdoptKey]). */
    val hostKeys: List<String> = emptyList(),
) {
    /** Who started it, as a person reads it: the person where one is known, else the controller. */
    val who: String get() = person.ifEmpty { user }
}

/** A job run again: on [hosts], or, skipping what failed, on [skip] (empty: no Skip); [ask]: the question before it, or "". */
data class Retry(val hosts: List<String>, val skip: List<String>, val ask: String)

/** A machine's part of a job: waiting, running, ok, failed, skipped (unreachable) or left (not reached); its step, its error in a line. */
data class JobStep(val name: String, val state: String, val step: String, val error: String)

/** What a job did on each machine; [stopped]: why it ended early; [left]: the machines it did not reach. */
data class JobSummary(val steps: List<JobStep>, val stopped: String, val left: List<String>)

/** One line of who did what, as the control node wrote it down. [time] is its own text. */
data class Entry(val time: String, val user: String, val what: String, val machines: List<String>)

/** The control node's Activity: the newest tasks and the newest lines of who did what. */
data class Activity(val jobs: List<Job>, val entries: List<Entry>)

/** A login of one of a machine's services. [password] is null where it has none to show. */
data class Login(val label: String, val address: String, val user: String, val password: String?, val note: String)

/** What the app reads from the control node. Nothing here changes anything there. */
object Reading {
    /** The machines of the fleet (`GET /api/machines`). */
    fun network(api: ControlApi): Network {
        val json = ask(api, "/api/machines")
        val machines = json.objects("hosts").map { h ->
            Machine(
                name = h.text("name") ?: throw KiwiException(Problem.BadAnswer),
                hostname = h.text("hostname").orEmpty(),
                role = h.text("role").orEmpty(),
                target = h.text("target").orEmpty(),
                phase = h.text("phase").orEmpty(),
                next = h.text("next").orEmpty(),
                modules = h.texts("modules"),
                sites = h.texts("sites"),
                adminSites = h.texts("admin_sites").toSet(),
                errors = h.texts("errors"),
                warnings = h.texts("warnings"),
                site = h.text("site").orEmpty().ifEmpty { "home" },
                standbyOf = h.text("standby_of").orEmpty(),
                vpnIp = h.text("vpn_ip").orEmpty(),
                places = h.objects("places").mapNotNull { p -> p.text("master")?.let { it to p.text("address").orEmpty() } },
            )
        }
        // a machine whose engine applies its whole role fetches what changed by itself (as the page's to_apply)
        val own = json.objects("hosts").filter { ((it["engine"] as? JsonObject)?.get("whole") as? JsonPrimitive)?.content == "true" }
            .mapNotNull { it.text("name") }.toSet()
        val changed = json.texts("changed").filter { it !in own && isControllerName(it) }
        val masters = json.objects("masters").mapNotNull { m -> m.text("name")?.let { MasterInUse(it, m.text("mesh").orEmpty()) } }
        val exits = (json["exits"] as? JsonObject).orEmpty().mapNotNull { (g, m) -> (m as? JsonPrimitive)?.takeIf { it.isString }?.let { g to it.content } }.toMap()
        val newer = json.texts("newer_release").filter { n -> machines.any { it.name == n } }
        // any object, even one without its time, means it waits: the control node publishes nothing until then
        val restored = (json["restored"] as? JsonObject)?.let { Restored((it["at"] as? JsonPrimitive)?.doubleOrNull?.toLong()?.takeIf { at -> at > 0 }, it.texts("controllers")) }
        return Network(json.text("domain").orEmpty(), machines, changed, masters, exits, newer, restored)
    }

    /** The last look at the machines (`GET /api/status`), or null when the control node has not looked yet. */
    fun look(api: ControlApi): Look? {
        val json = ask(api, "/api/status")
        if (json.isEmpty()) return null
        val health = json.objects("hosts").mapNotNull { h ->
            val name = h.text("host") ?: return@mapNotNull null
            val state = when (h.text("state")) {
                "ok" -> State.Ok
                "warn" -> State.Warn
                "bad" -> State.Bad
                "down" -> State.Down
                else -> State.Unknown
            }
            val facts = h["facts"] as? JsonObject ?: JsonObject(emptyMap())
            Health(
                name, state, h.objects("problems").mapNotNull { it.text("text") }, h.texts("notes"),
                containers = facts.objects("services").mapNotNull { s ->
                    val container = s.text("name")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                    Container(container, s.text("image").orEmpty(), s.text("state").orEmpty(), s.text("health").orEmpty(), s.flag("running"), s.flag("asleep"), s.flag("stack"))
                },
                units = facts.objects("kiwi_units").mapNotNull { u -> u.text("name")?.takeIf { it.isNotEmpty() }?.let { KiwiUnit(it, u.text("active").orEmpty(), u.text("sub").orEmpty()) } },
                troubles = h.objects("problems").mapNotNull { p ->
                    val text = p.text("text")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                    Trouble(
                        text, p.text("hint").orEmpty(),
                        p.objects("actions").mapNotNull { a ->
                            val label = a.text("label")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                            ProblemAction(label, a.text("run").orEmpty(), a.text("part").orEmpty(), a.text("app").orEmpty())
                        },
                    )
                },
                backupStore = (facts["backup_store"] as? JsonObject)?.let { b ->
                    BackupStore(
                        b.objects("repos").mapNotNull { r -> r.text("client")?.let { it to ((r["snapshots"] as? JsonPrimitive)?.content?.toIntOrNull() ?: 0) } },
                        (b["free_kib"] as? JsonPrimitive)?.doubleOrNull?.toLong(),
                    )
                },
            )
        }
        val at = (json["time"] as? JsonPrimitive)?.doubleOrNull?.toLong()
        val emergencies = json.objects("emergencies").mapNotNull { e ->
            val key = e.text("key")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            Emergency(key, e.text("text").orEmpty().ifEmpty { key }, (e["since"] as? JsonPrimitive)?.doubleOrNull?.toLong()?.takeIf { it > 0 }, e.text("by").orEmpty())
        }
        return Look(at, health.associateBy { it.machine }, json.text("error"), emergencies, Down.of(json).orEmpty())
    }

    /** The newest tasks and who did what (`GET /api/activity`). */
    fun activity(api: ControlApi): Activity {
        val json = ask(api, "/api/activity")
        return Activity(
            json.objects("jobs").map { j ->
                Job(j.text("id").orEmpty(), j.text("action").orEmpty(), j.texts("hosts"), j.text("user").orEmpty(), j.text("state").orEmpty(), j.text("module"), person = j.text("person").orEmpty())
            },
            json.objects("entries").map { e ->
                Entry(e.text("time").orEmpty(), e.text("user").orEmpty(), e.text("what").orEmpty(), e.texts("hosts") + listOfNotNull(e.text("host")))
            },
        )
    }

    /**
     * The logins of a machine's services, with their passwords (`GET /api/hosts/<name>/logins`).
     * The control node writes down that they were shown. One older than 2.194.0 does not hand
     * them to a controller and says "log in", as every one does to a token gone stale.
     */
    fun logins(api: ControlApi, machine: String): List<Login> {
        if (!isControllerName(machine)) throw KiwiException(Problem.BadAnswer)
        val json = try {
            ask(api, "/api/hosts/$machine/logins", staleMeans = Problem.OldControlNode)
        } catch (e: KiwiException) {
            // "log in": an older control node, unless it says the same to what every one hands a controller
            if (e.problem == Problem.OldControlNode && api.call("GET", "/api/fleet/revision").status in setOf(401, 403)) {
                throw KiwiException(Problem.LoggedOut)
            }
            throw e
        }
        return json.objects("logins").map { l ->
            Login(
                label = l.text("label") ?: l.text("module").orEmpty(),
                address = l.text("address").orEmpty(),
                user = l.text("user").orEmpty(),
                password = l.text("password")?.takeIf { it.isNotEmpty() },
                note = l.text("note").orEmpty(),
            )
        }
    }

    private fun ask(api: ControlApi, path: String, staleMeans: Problem = Problem.LoggedOut): JsonObject {
        val answer = api.call("GET", path)
        return when (answer.status) {
            200 -> answer.json
            401, 403 -> throw KiwiException(staleMeans)
            404, 405 -> throw KiwiException(Problem.OldControlNode)
            else -> throw KiwiException(Problem.BadAnswer)
        }
    }

}

internal fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

internal fun JsonObject.list(key: String): List<JsonElement> = (this[key] as? JsonArray).orEmpty()

internal fun JsonObject.texts(key: String): List<String> =
    list(key).mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }

internal fun JsonObject.objects(key: String): List<JsonObject> = list(key).filterIsInstance<JsonObject>()

internal fun JsonObject.flag(key: String): Boolean = (this[key] as? JsonPrimitive)?.content == "true"
