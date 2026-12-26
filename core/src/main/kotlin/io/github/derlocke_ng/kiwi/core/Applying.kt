package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

/**
 * The bar of a running job as the page draws it under its header bar (kiwi-server 1248, `ui.applying`): what runs, how far,
 * what failed, and the way to it. [level] is "run" while it runs, "bad" once it failed (it stays until that job is opened).
 */
data class ApplyingBar(
    val level: String,
    val title: String,
    val count: String,
    val failed: String,
    val fraction: Float?,
    val go: String,
    val button: String,
    val job: String,
)

/** `GET /api/applying`: the bar now (null: nothing runs), and the page's word once the job it showed ended well. */
data class Applying(val bar: ApplyingBar?, val toast: String)

object Applyings {
    /** The bar now; [job] the one shown, whose good end comes back as [Applying.toast]. Null from a control node without it. */
    fun ask(api: ControlApi, job: String = ""): Applying? {
        val answer = api.call("GET", "/api/applying" + if (job.isNotEmpty()) "?job=" + java.net.URLEncoder.encode(job, Charsets.UTF_8) else "")
        return when (answer.status) {
            200 -> of(answer.json)
            401, 403 -> throw KiwiException(Problem.LoggedOut)
            else -> null
        }
    }

    fun of(json: JsonObject): Applying {
        fun JsonObject.s(key: String) = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()
        val bar = (json["bar"] as? JsonObject)?.let { b ->
            val title = b.s("title").ifEmpty { return@let null }
            val level = b.s("level").takeIf { it in setOf("run", "bad") } ?: return@let null
            // where it leads: a job of the page's, or a page of its own
            val go = b.s("go").takeIf { it.startsWith("/") && !it.startsWith("//") }.orEmpty()
            ApplyingBar(
                level, title, b.s("count"), b.s("failed"),
                (b["fraction"] as? JsonPrimitive)?.doubleOrNull?.toFloat()?.coerceIn(0f, 1f),
                go, b.s("button"), b.s("job").takeIf { Regex("[A-Za-z0-9._-]{1,64}").matches(it) }.orEmpty(),
            )
        }
        return Applying(bar, json.s("toast"))
    }
}
