package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * A button of a setup step: a job as `POST /api/jobs` takes it ([action] on [hosts], [only]: set
 * up, never install), asked first where [confirm] says so, with an address asked for where [askAt]
 * names it; or a page of the control node ([href]).
 */
data class StepAction(
    val label: String,
    val action: String,
    val hosts: List<String>,
    val only: Boolean,
    val confirm: String,
    val askAt: String?,
    val askAtHelp: String,
    val href: String,
    /** A file to fetch into Downloads (a board's image, kiwi-server 1255), resumed and checked; [href] its page beside. */
    val fetch: Act.Fetch? = null,
    /** A form of the page sent as the page sends it (Remove image, kiwi-server 1255), asked first where [confirm] says. */
    val send: Act.Send? = null,
    /** A rented server installed before, installed again (kiwi-server 2.447): only where the control node's own step says it. */
    val again: Boolean = false,
    /**
     * What [confirm] was asked about (the server, its disks, its install media), as the control node's own mark: sent back
     * with the job as it came. It refuses one that no longer fits, so nothing is erased on an old question.
     */
    val confirmed: String = "",
)

/**
 * A machine still to set up, as Home's card on the control page (kiwi-server 567): its words
 * shown as given, its buttons. [movesTo]: the page moves there when this machine is set up.
 */
data class SetupCard(
    val machine: String,
    val role: String,
    val phase: String,
    val title: String,
    val text: List<String>,
    val here: Boolean,
    val actions: List<StepAction>,
    val movesTo: String?,
    val rebuild: Boolean,
    /** The page moves onto the VPN: whether a device that may open it there has connected; null: not said (before kiwi-server 2.366). */
    val reached: Boolean? = null,
    /** The words in [text] that lead to where a setting is set (kiwi-server 1254): (words, page path). */
    val links: List<Pair<String, String>> = emptyList(),
)

object Steps {
    /** `GET /api/steps`: the machines still to set up, the master first. An older control node: none. */
    fun read(api: ControlApi, machine: String? = null): List<SetupCard> {
        if (machine != null && !isDeviceName(machine)) throw KiwiException(Problem.BadName)
        // one machine's card; on one that is set up, its first install's steps again (lost or replaced)
        val answer = api.call("GET", "/api/steps" + (machine?.let { "?machine=$it" } ?: ""))
        val j = when (answer.status) {
            200 -> answer.json
            401, 403 -> throw KiwiException(Problem.LoggedOut)
            404, 405 -> if (answer.text("error") != null) throw KiwiException(Problem.Refused, said = answer.text("error")) else return emptyList()
            else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
        }
        return j.objects("steps").mapNotNull(::card)
    }

    /** One card, as /api/steps and Add a machine's `next` give it. */
    fun card(s: JsonObject): SetupCard? {
        run {
            val machine = s.text("machine")?.takeIf { it.isNotEmpty() } ?: return null
            val text = when (val t = s["text"]) {
                is JsonArray -> t.mapNotNull { (it as? JsonPrimitive)?.content }
                is JsonPrimitive -> t.content.split('\n')
                else -> emptyList()
            }.filter { it.isNotBlank() }
            return SetupCard(
                machine = machine,
                role = s.text("role").orEmpty(),
                phase = s.text("phase").orEmpty(),
                title = s.text("title").orEmpty(),
                text = text,
                here = s.flag("here"),
                actions = s.objects("actions").mapNotNull(::action),
                movesTo = s.text("moves_to")?.takeIf { it.startsWith("https://") },
                rebuild = s.flag("rebuild"),
                reached = (s["reach"] as? JsonObject)?.flag("ok"),
                links = s.objects("links").mapNotNull { l ->
                    val words = l.text("words")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val go = l.text("go")?.takeIf { it.startsWith("/") && !it.startsWith("//") } ?: return@mapNotNull null
                    words to go
                },
            )
        }
    }

    private fun action(a: JsonObject): StepAction? {
        val label = a.text("label")?.takeIf { it.isNotEmpty() } ?: return null
        val job = a["job"] as? JsonObject
        val href = a.text("href").orEmpty()
        val act = if (job == null) Places.actOf(a) else null
        val fetch = act as? Act.Fetch
        val send = act as? Act.Send
        // a page path only, on the control node itself
        if (job == null && fetch == null && send == null && !(href.startsWith("/") && !href.startsWith("//"))) return null
        val ask = ((a["ask"] as? JsonObject)?.get("at") as? JsonObject)
        val needsAt = a.texts("needs").contains("at")
        return StepAction(
            label = label,
            action = job?.text("action").orEmpty(),
            hosts = job?.texts("hosts").orEmpty(),
            only = job?.flag("only") == true,
            again = job?.flag("again") == true,
            confirmed = job?.text("confirmed").orEmpty(),
            confirm = a.text("confirm").orEmpty().ifEmpty { send?.confirm.orEmpty() },
            askAt = if (needsAt) ask?.text("label") ?: "" else null,
            askAtHelp = ask?.text("help").orEmpty(),
            href = if (job == null && (href.startsWith("/") && !href.startsWith("//"))) href else "",
            fetch = fetch,
            send = send,
        )
    }
}
