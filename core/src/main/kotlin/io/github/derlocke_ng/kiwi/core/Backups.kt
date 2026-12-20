package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** A snapshot of a part: its time as the backup machines say it, and the backup machines that keep it. */
data class Snapshot(val time: String, val servers: List<String>)

/** What a machine's backups hold, by part, newest first; [missed]: the backup machines that did not answer. */
data class Snapshots(val host: String, val parts: Map<String, List<Snapshot>>, val missed: List<String>)

/** A machine's backups through `/api/hosts/<name>/snapshots`; a part is brought back by a `restore` job. */
object Backups {
    /** Asks the backup machines: it takes a moment. */
    fun snapshots(api: ControlApi, host: String): Snapshots {
        // a machine's name, as long as the control node's (63)
        if (!isDeviceName(host)) throw KiwiException(Problem.BadName)
        val answer = api.call("GET", "/api/hosts/$host/snapshots")
        val j = when (answer.status) {
            200 -> answer.json
            401, 403 -> throw KiwiException(Problem.LoggedOut)
            404, 405 -> throw if (answer.text("error") == null) KiwiException(Problem.OldControlNode) else KiwiException(Problem.Refused, said = answer.text("error"))
            else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
        }
        val parts = (j["parts"] as? JsonObject).orEmpty().mapValues { (_, times) ->
            (times as? JsonArray).orEmpty().mapNotNull { t ->
                val pair = t as? JsonArray ?: return@mapNotNull null
                val time = (pair.getOrNull(0) as? JsonPrimitive)?.content?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                Snapshot(time, (pair.getOrNull(1) as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.content })
            }
        }.filterValues { it.isNotEmpty() }
        return Snapshots(j.text("host").orEmpty().ifEmpty { host }, parts.toSortedMap(), j.texts("missed"))
    }

    /** Whether [start] (the first 512 bytes of a file) is the start of a tar archive, as a network backup is. */
    fun isTar(start: ByteArray): Boolean = start.size >= 262 && start.copyOfRange(257, 262).decodeToString() == "ustar"

    /** Bring [part] of [host] back to the snapshot at [time] (null: every part to its newest), as a job. What it has now is replaced. */
    fun restore(api: ControlApi, host: String, part: String? = null, time: String? = null): String =
        Jobs.start(api, "restore", listOf(host), at = time.orEmpty(), module = part.orEmpty())
}
