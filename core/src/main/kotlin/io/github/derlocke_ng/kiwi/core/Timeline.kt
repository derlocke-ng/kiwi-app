package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

/**
 * One line of the Audit log or a machine's Audit log, as the page draws it: its words, how it ended
 * ([badge], the page's word, or ""), the time of day ([clock]), who, and its job when it is one.
 */
data class TimelineItem(
    val what: String,
    val detail: String,
    val job: String,
    val state: String,
    val badge: String,
    val clock: String,
    val who: String,
    val machines: List<String>,
)

data class TimelineDay(val day: String, val items: List<TimelineItem>)

/**
 * The Audit log by day (`GET /api/timeline`) or a machine's (`GET /api/machines/{name}/history`,
 * kiwi-server 585): merged, kept and sorted there, with the page's filters ([filters]: key and
 * label). [ownAnswered] false: the machine did not answer, what it remembers itself is not in it.
 */
data class Timeline(val show: String, val filters: List<Pair<String, String>>, val days: List<TimelineDay>, val ownAnswered: Boolean = true)

object Timelines {
    fun read(api: ControlApi, show: String = "all", machine: String? = null): Timeline {
        if (machine != null && !isDeviceName(machine)) throw KiwiException(Problem.BadName)
        if (!Regex("[a-z-]{1,20}").matches(show)) throw KiwiException(Problem.BadName)
        val answer = api.call("GET", (if (machine != null) "/api/machines/$machine/history" else "/api/timeline") + "?show=$show")
        val j = when (answer.status) {
            200 -> answer.json
            401, 403 -> throw KiwiException(Problem.LoggedOut)
            404, 405 -> if (machine != null && answer.text("error") == "no such machine") throw KiwiException(Problem.Refused, said = answer.text("error")) else throw KiwiException(Problem.OldControlNode)
            else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
        }
        return Timeline(
            show = j.text("show").orEmpty().ifEmpty { show },
            filters = (j["filters"] as? JsonArray).orEmpty().mapNotNull { f ->
                val pair = (f as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content } ?: return@mapNotNull null
                if (pair.size == 2) pair[0] to pair[1] else null
            },
            days = j.objects("days").map { d ->
                TimelineDay(
                    d.text("day").orEmpty(),
                    d.objects("items").map { i ->
                        TimelineItem(
                            what = i.text("what").orEmpty(),
                            detail = i.text("detail").orEmpty(),
                            job = i.text("job").orEmpty().takeIf { Regex("[A-Za-z0-9_-]{1,80}").matches(it) }.orEmpty(),
                            state = i.text("state").orEmpty(),
                            badge = i.text("badge").orEmpty(),
                            clock = i.text("clock").orEmpty(),
                            who = i.text("who").orEmpty(),
                            machines = i.texts("hosts"),
                        )
                    },
                )
            },
            ownAnswered = (j["own_answered"] as? JsonPrimitive)?.content != "false",
        )
    }
}
