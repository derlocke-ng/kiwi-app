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
    /** Whose this phone is by the control node's own list, also where that person has no role (yet); empty: nobody's. */
    val person: String = "",
    /** The control page is opened with an account, or the recovery key: no network password would do. */
    val byAccount: Boolean = false,
    /** [person] is set, and what the control node waits for to know the role (after a restore; kiwi-server after 2.455): "accounts", "store",
     *  or what a newer one says; empty: nothing. */
    val waits: String = "",
) {
    companion object {
        /** `login.name` of a kiwi-server that locks its page (657), else `person`; "*" and "-" are a shared one and nobody. */
        private fun whose(j: JsonObject): String =
            ((j["login"] as? JsonObject)?.text("name") ?: j.text("person")).orEmpty().takeUnless { it == "*" || it == "-" }.orEmpty()

        /** Null from a control node without roles (older): there every controller may do everything. */
        fun read(api: ControlApi): Me? {
            val answer = api.call("GET", "/api/me")
            return when (answer.status) {
                200 -> if ("role" !in answer.json) null else {
                    val j = answer.json
                    Me(
                        j["role"].takeIf { it !is JsonNull }?.let { answer.text("role") }, j.texts("may").toSet(), whose(j),
                        j.text("person").orEmpty().takeUnless { it == "*" || it == "-" }.orEmpty(),
                        j.flag("account_login") && (j["password"] as? JsonObject)?.flag("taken") == false,
                        j.text("waits").orEmpty(),
                    )
                }
                401, 403 -> throw KiwiException(Problem.LoggedOut)
                else -> null
            }
        }
    }
}
