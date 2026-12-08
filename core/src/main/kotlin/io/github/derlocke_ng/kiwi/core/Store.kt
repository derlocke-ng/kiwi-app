package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonObject

/**
 * The secret store's keys, as the control page's Controllers says them: classic, or combined
 * (classic + post-quantum, kiwi-server 2.338.0). [old] are the files kept from before a move to
 * combined keys, on the control node, until they are deleted.
 */
data class StoreKeys(
    val combined: Boolean,
    val old: List<String>,
    /** Who joins again after a rekey to hybrid; null where the control node does not say. */
    val joinAgain: List<String>? = null,
    /** Why a rekey cannot be made now, or null. */
    val why: String? = null,
)

object Store {
    /** `GET /api/store`. */
    fun read(api: ControlApi): StoreKeys {
        val j = answered(api.call("GET", "/api/store"))
        return StoreKeys(
            combined = j.text("keys") == "combined",
            old = j.texts("old"),
            joinAgain = if (j["join_again"] is kotlinx.serialization.json.JsonArray) j.texts("join_again") else null,
            why = j.text("why")?.takeIf { it.isNotEmpty() && !j.flag("can") },
        )
    }

    /** `POST /api/store/delete-old`: the store as it was before the move, deleted there. Returns the files deleted. */
    fun deleteOld(api: ControlApi): List<String> = answered(api.call("POST", "/api/store/delete-old", JsonObject(emptyMap()))).texts("deleted")

    private fun answered(answer: Answer) = when (answer.status) {
        200 -> answer.json
        401, 403 -> throw KiwiException(Problem.LoggedOut)
        404, 405 -> throw KiwiException(Problem.OldControlNode)
        else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
    }
}
