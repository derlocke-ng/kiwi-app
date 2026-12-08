package io.github.derlocke_ng.kiwi.core

/**
 * A computer that manages the network, as the control page's Controllers lists it: [words] the
 * page's note ("your recovery key, on paper"), [me] the one asking, [removable] whether Remove is offered.
 */
data class ControllerRow(val name: String, val words: String, val me: Boolean, val removable: Boolean)

object Controllers {
    /** `GET /api/controllers` (kiwi-server pull request 558 and newer). */
    fun list(api: ControlApi): List<ControllerRow> = rows(answered(api.call("GET", "/api/controllers")))

    /**
     * `DELETE /api/controllers/{name}`: it gets nothing new from then on, as the page's Remove.
     * Never this phone itself: the control node refuses that too. Returns the list after.
     */
    fun remove(api: ControlApi, name: String): List<ControllerRow> {
        if (!isControllerName(name)) throw KiwiException(Problem.BadName)
        return rows(answered(api.call("DELETE", "/api/controllers/$name")))
    }

    private fun rows(j: kotlinx.serialization.json.JsonObject) = j.objects("controllers").mapNotNull { c ->
        val name = c.text("name")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        ControllerRow(name, c.text("words").orEmpty(), c.flag("me"), c.flag("removable"))
    }

    private fun answered(answer: Answer) = when (answer.status) {
        200 -> answer.json
        401 -> throw KiwiException(Problem.LoggedOut)
        404, 405 -> if (answer.text("error") == null) throw KiwiException(Problem.OldControlNode) else throw KiwiException(Problem.Refused, said = answer.text("error"))
        else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
    }
}
