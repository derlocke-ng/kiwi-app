package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** How many of the shown machines are in one state, with the page's words for it and its level (bad, warn, plain, ok). */
data class StateCount(val key: String, val words: String, val level: String, val n: Int)

/** A machine as the Machines table shows it: its state key (`st`), what it is in the page's words, where it stands, and whether it was carried there. */
/** [tags]: the page's second line (gateway node, backup server, moved here); [backup]: its last backup in the page's words ("7 h ago", "–") and [backupLevel] the colour the page gives it. */
data class TableMachine(
    val name: String,
    val st: String,
    val role: String,
    val kind: String,
    val standbyOf: String,
    val site: String,
    val moved: Boolean,
    val tags: List<String> = emptyList(),
    val backup: String = "",
    val backupLevel: String = "",
)

/** A person's computer under the site it reports from: on, away or never; [kind] and [words] as the page says them ("Desktop", "Reporting"), where it does. */
data class TableDesktop(val name: String, val state: String, val site: String, val kind: String = "", val words: String = "", val level: String = "")

/** One group of the table: the masters, a site, or "elsewhere" (desktops where no machine stands). */
data class TableGroup(
    val site: String,
    val masters: Boolean,
    val level: String,
    val fine: Boolean,
    val counts: List<StateCount>,
    val machines: List<TableMachine>,
    val desktops: List<TableDesktop>,
)

/**
 * The control page's Machines table as data (`GET /api/machine-table?q=`): grouped, sorted and
 * filtered by kiwi-server itself, with the page's filter text ([q]: `state:down`, `site:office`,
 * `part:cloud`, `role:node`, a part of a name). The app shows it as it comes.
 */
data class MachineTable(
    val all: Int,
    val shown: Int,
    val filtered: Boolean,
    val q: String,
    val counts: List<StateCount>,
    val sites: List<String>,
    val groups: List<TableGroup>,
    /** The page shows Add machine. */
    val add: Boolean = false,
) {
    companion object {
        fun read(api: ControlApi, q: String = ""): MachineTable {
            val query = q.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(20).joinToString(" ")
            val answer = api.call("GET", "/api/machine-table" + if (query.isEmpty()) "" else "?q=" + java.net.URLEncoder.encode(query, Charsets.UTF_8))
            return of(
                when (answer.status) {
                    200 -> answer.json
                    401, 403 -> throw KiwiException(Problem.LoggedOut)
                    404, 405 -> throw KiwiException(Problem.OldControlNode)
                    else -> throw KiwiException(Problem.BadAnswer)
                },
            )
        }

        /** The table from its JSON as `/api/machine-table` gives it. */
        fun of(text: String): MachineTable = of(kotlinx.serialization.json.Json.parseToJsonElement(text) as? JsonObject ?: throw KiwiException(Problem.BadAnswer))

        private fun of(j: JsonObject): MachineTable {
            return MachineTable(
                all = j.int("all"),
                shown = j.int("shown"),
                filtered = j.flag("filtered"),
                q = j.text("q").orEmpty(),
                counts = counts(j),
                sites = j.texts("sites"),
                groups = j.objects("groups").map { g ->
                    TableGroup(
                        site = g.text("site").orEmpty(),
                        masters = g.flag("masters"),
                        level = g.text("level").orEmpty(),
                        fine = g.flag("fine"),
                        counts = counts(g),
                        machines = g.objects("machines").mapNotNull { m ->
                            val name = m.text("name")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                            TableMachine(
                                name, m.text("st").orEmpty(), m.text("role").orEmpty(), m.text("kind").orEmpty(), m.text("standby_of").orEmpty(), m.text("site").orEmpty(), m.flag("moved"),
                                tags = m.texts("tags"), backup = (m["backup"] as? JsonObject)?.text("text").orEmpty(), backupLevel = (m["backup"] as? JsonObject)?.text("level").orEmpty(),
                            )
                        },
                        desktops = g.objects("desktops").mapNotNull { d ->
                            d.text("name")?.takeIf { it.isNotEmpty() }?.let { TableDesktop(it, d.text("state").orEmpty(), d.text("site").orEmpty(), d.text("kind").orEmpty(), d.text("words").orEmpty(), d.text("level").orEmpty()) }
                        },
                    )
                },
                add = j.flag("add"),
            )
        }

        private fun counts(j: JsonObject) = j.objects("counts").mapNotNull { c ->
            c.text("key")?.let { StateCount(it, c.text("words").orEmpty(), c.text("level").orEmpty(), c.int("n")) }
        }

        private fun JsonObject.int(key: String): Int = (this[key] as? JsonPrimitive)?.content?.toIntOrNull() ?: 0

        /** The filter text with `key:value` set, or taken out if it is in already, as the page's counts do. */
        fun toggled(q: String, key: String, value: String): String {
            val words = q.split(Regex("\\s+")).filter { it.isNotEmpty() }
            val mine = "$key:$value"
            val rest = words.filterNot { it.lowercase().startsWith("$key:") }
            return (if (words.any { it.lowercase() == mine }) rest else rest + mine).joinToString(" ")
        }
    }
}
