package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** A module source of the fleet: where its modules come from, at which version, and which they are. */
data class ModuleSource(val name: String, val url: String, val ref: String, val tag: String, val commit: String, val modules: List<String>)

/** What a source's repository says is newest, when asked: a version tag, or why it did not answer. */
data class News(val tag: String, val commit: String, val error: String?)

/** The fleet's module sources, and what is newer where it was asked for. */
data class SourcesView(val sources: List<ModuleSource>, val news: Map<String, News>)

/** The module sources through `/api/modules` (kiwi-server 2.213.0 and newer): read, added, updated, removed. */
object Sources {
    /** With [check], each repository is asked for its newest version: that takes a moment. */
    fun read(api: ControlApi, check: Boolean = false): SourcesView {
        val j = answered(api.call("GET", "/api/modules" + if (check) "?check=1" else ""))
        return SourcesView(
            sources = j.objects("sources").mapNotNull { s ->
                val name = s.text("name")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                ModuleSource(name, s.text("url").orEmpty(), s.text("ref").orEmpty(), s.text("tag").orEmpty(), s.text("commit").orEmpty(), s.texts("modules"))
            },
            news = (j["news"] as? JsonObject).orEmpty().mapNotNull { (name, n) ->
                (n as? JsonObject)?.let { name to News(it.text("tag").orEmpty(), it.text("commit").orEmpty(), it.text("error")) }
            }.toMap(),
        )
    }

    /** Add the module source at [url] (https, a git repository); [name] and [ref] where they are not the repository's own. Returns what it said. */
    fun add(api: ControlApi, url: String, name: String = "", ref: String = ""): String {
        if (!url.startsWith("https://")) throw KiwiException(Problem.Refused, said = "The link is the https address of a git repository.")
        return change(api, "add", url, name, ref)
    }

    /** Update a source, to [ref] or to the newest. Returns what it said. */
    fun update(api: ControlApi, name: String, ref: String = ""): String = change(api, "update", "", name, ref)

    fun remove(api: ControlApi, name: String): String = change(api, "remove", "", name, "")

    private fun change(api: ControlApi, op: String, url: String, name: String, ref: String): String {
        val body = JsonObject(mapOf("op" to JsonPrimitive(op), "url" to JsonPrimitive(url), "name" to JsonPrimitive(name), "ref" to JsonPrimitive(ref)))
        return answered(api.call("POST", "/api/modules", body)).text("said").orEmpty()
    }

    private fun answered(answer: Answer): JsonObject = when (answer.status) {
        200 -> answer.json
        401, 403 -> throw KiwiException(Problem.LoggedOut)
        404, 405 -> throw KiwiException(Problem.OldControlNode)
        else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
    }
}
