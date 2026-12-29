package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/**
 * What this phone may do (`GET /api/me`, kiwi-server's roles): its person's [role], null while no admin has said whose
 * phone it is, and what that allows ([may]), as the control node lists it. Kiwi keeps no table of roles of its own.
 */
data class Me(
    val role: String?,
    val may: Set<String>,
    /** The person this phone's key belongs to; empty: nobody, or the control node does not say. */
    val name: String = "",
) {
    companion object {
        /** `login.name` of a kiwi-server that locks its page (657), else `person`; "*" and "-" are a shared one and nobody. */
        private fun whose(j: JsonObject): String =
            ((j["login"] as? JsonObject)?.text("name") ?: j.text("person")).orEmpty().takeUnless { it == "*" || it == "-" }.orEmpty()

        /** Null from a control node without roles (older): there every controller may do everything. */
        fun read(api: ControlApi): Me? {
            val answer = api.call("GET", "/api/me")
            return when (answer.status) {
                200 -> if ("role" !in answer.json) null else Me(answer.json["role"].takeIf { it !is JsonNull }?.let { answer.text("role") }, answer.json.texts("may").toSet(), whose(answer.json))
                401, 403 -> throw KiwiException(Problem.LoggedOut)
                else -> null
            }
        }
    }
}
