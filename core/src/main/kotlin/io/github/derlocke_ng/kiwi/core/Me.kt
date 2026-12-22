package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonNull

/**
 * What this phone may do (`GET /api/me`, kiwi-server's roles): its person's [role], null while no admin has said whose
 * phone it is, and what that allows ([may]), as the control node lists it. Kiwi keeps no table of roles of its own.
 */
data class Me(val role: String?, val may: Set<String>) {
    companion object {
        /** Null from a control node without roles (older): there every controller may do everything. */
        fun read(api: ControlApi): Me? {
            val answer = api.call("GET", "/api/me")
            return when (answer.status) {
                200 -> if ("role" !in answer.json) null else Me(answer.json["role"].takeIf { it !is JsonNull }?.let { answer.text("role") }, answer.json.texts("may").toSet())
                401, 403 -> throw KiwiException(Problem.LoggedOut)
                else -> null
            }
        }
    }
}
