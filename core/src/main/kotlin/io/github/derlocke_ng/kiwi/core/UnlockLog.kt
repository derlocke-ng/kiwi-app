package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * A machine this phone sent its password itself, while the control node was away and could write nothing down: [how] it
 * ended (opened, refused, other-key: nothing sent), [at] seconds since 1970, [way]: lan, or the master it went through.
 */
data class UnlockDone(val machine: String, val at: Long, val how: String, val way: String)

/**
 * What the phone unlocked itself, kept in [file] until the control node has it for its audit log (the owner, 20 Dec
 * 2026). No password and no key in it: a machine, a time, a way.
 */
class UnlockLog(private val file: File) {
    @Synchronized
    fun waiting(): List<UnlockDone> = runCatching { read(Json.parseToJsonElement(file.readText()).jsonObject) }.getOrDefault(emptyList())

    @Synchronized
    fun add(done: UnlockDone) = write((waiting() + done).takeLast(MOST))

    /**
     * Hands over what waits (`POST /api/unlock/done`): the control node takes an entry once, however often it comes.
     * What it did not take (an older one, 404) stays for the next login. Whether anything was handed over.
     */
    fun send(api: ControlApi): Boolean {
        val now = waiting()
        if (now.isEmpty()) return false
        val answer = api.call("POST", "/api/unlock/done", JsonObject(mapOf("unlocks" to JsonArray(now.map(::json)))))
        if (answer.status == 401) throw KiwiException(Problem.LoggedOut)
        if (answer.status != 200) return false
        // one added meanwhile stays
        synchronized(this) { write(waiting() - now.toSet()) }
        return true
    }

    @Synchronized
    fun forget() {
        file.delete()
    }

    private fun write(list: List<UnlockDone>) {
        if (list.isEmpty()) {
            file.delete()
            return
        }
        val next = File(file.parentFile, file.name + ".new")
        next.writeText(JsonObject(mapOf("unlocks" to JsonArray(list.map(::json)))).toString())
        Files.move(next.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    private fun json(d: UnlockDone) = JsonObject(
        mapOf("machine" to JsonPrimitive(d.machine), "at" to JsonPrimitive(d.at), "how" to JsonPrimitive(d.how), "way" to JsonPrimitive(d.way)),
    )

    private fun read(json: JsonObject): List<UnlockDone> = json.objects("unlocks").mapNotNull { o ->
        UnlockDone(
            o.text("machine")?.takeIf { isDeviceName(it) } ?: return@mapNotNull null,
            (o["at"] as? JsonPrimitive)?.longOrNull ?: return@mapNotNull null,
            o.text("how").orEmpty(), o.text("way").orEmpty(),
        )
    }

    private companion object {
        const val MOST = 50
    }
}
