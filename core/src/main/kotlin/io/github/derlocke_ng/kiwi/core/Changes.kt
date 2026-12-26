package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.Call

/**
 * What the control node says changed (`/api/v1/events`): a mark at once, and a new one whenever
 * something a page shows changed. The app then reads again what it shows; nothing comes with
 * the mark. Only what cannot be read again comes whole: the machines that go down as planned (the control
 * node itself is gone right after it) and those that wait for their unlock. One stream at a time; [close] ends it from another thread.
 */
class Changes(private val api: ControlApi) : AutoCloseable {
    @Volatile
    private var call: Call? = null

    @Volatile
    private var closed = false

    /**
     * Blocks until the stream ends; [onChange] with each mark. `gone` ends it too: the token it was opened with has run
     * out (ten minutes), which says nothing of the login. Opened again it gets a new token as every request does, and only
     * where the control node refuses that one is it [Problem.LoggedOut].
     */
    fun watch(
        onDown: (List<Down>) -> Unit = {},
        onWaiting: (List<Wait>) -> Unit = {},
        /** The applying bar changed (kiwi-server 2.439, `applying` {bar}): it is read again, its end with the page's word. */
        onApplying: () -> Unit = {},
        onChange: (mark: String) -> Unit,
    ) {
        var event = ""
        var data = ""
        var over = false
        api.stream("/api/v1/events", { call = it; if (closed) it.cancel() }) { line ->
            when {
                line.startsWith("event:") -> event = line.removePrefix("event:").trim()
                line.startsWith("data:") -> if (data.length < MOST_DATA) data += line.removePrefix("data:").trim()
                line.isEmpty() -> {
                    when (event) {
                        "change" -> onChange(markOf(data))
                        "down" -> jsonOfEvent(data)?.let { Down.of(it) }?.let(onDown)
                        "waiting" -> jsonOfEvent(data)?.let { onWaiting(Watch.waitingOf(it)) }
                        "applying" -> onApplying()
                        "gone" -> over = true
                    }
                    event = ""
                    data = ""
                }
            }
            !closed && !over
        }
    }

    override fun close() {
        closed = true
        call?.cancel()
    }

    /** What one event says at most: more is no event of the control node's, and read as none. */
    private val MOST_DATA = 1024 * 1024

    private fun jsonOfEvent(data: String): JsonObject? = runCatching { Json.parseToJsonElement(data).jsonObject }.getOrNull()

    private fun markOf(data: String): String = try {
        ((Json.parseToJsonElement(data).jsonObject["mark"]) as? JsonPrimitive)?.content.orEmpty()
    } catch (e: Exception) {
        data
    }
}

/** An emergency the control node told and nobody has taken yet ([by] empty), or someone has. [since] in seconds since 1970. */
data class Emergency(val key: String, val text: String, val since: Long?, val by: String)

/** "I have it": the emergency is told no more; Activity says who. */
fun haveIt(api: ControlApi, key: String) {
    val answer = api.call("POST", "/api/v1/ack", JsonObject(mapOf("key" to JsonPrimitive(key))))
    when (answer.status) {
        200 -> Unit
        401, 403 -> throw KiwiException(Problem.LoggedOut)
        404, 405 -> throw KiwiException(Problem.OldControlNode)
        else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
    }
}

/**
 * "Publish the restored network": a network restored from a network backup reaches the machines,
 * as after any change. [without]: controllers in that backup that were removed since; they go first.
 * False where nothing waited (someone published it already).
 */
fun publishRestored(api: ControlApi, without: Collection<String> = emptyList()): Boolean {
    val answer = api.call("POST", "/api/restored/publish", JsonObject(if (without.isEmpty()) emptyMap() else mapOf("remove" to JsonArray(without.map { JsonPrimitive(it) }))))
    return when (answer.status) {
        200 -> (answer.json["published"] as? JsonPrimitive)?.booleanOrNull ?: throw KiwiException(Problem.BadAnswer)
        401, 403 -> throw KiwiException(Problem.LoggedOut)
        404, 405 -> throw KiwiException(Problem.OldControlNode)
        else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
    }
}
