package io.github.derlocke_ng.kiwi.core

/**
 * A computer that manages the network, as the control page's Controllers lists it: [words] the
 * page's note ("your recovery key, on paper"), [me] the one asking, [removable] whether Remove is offered.
 */
data class ControllerRow(val name: String, val words: String, val me: Boolean, val removable: Boolean)

/** An unlock ring's keys being replaced, as the page's lost-or-stolen card says it: [last] a date-time, or null. */
data class RingRotation(val name: String, val pending: List<String>, val underWay: Boolean, val last: String?)

/**
 * How far the keys are replaced (the page's `rot`): machines still on the old SSH keys, on the
 * old secrets, and each ring's; when each was last replaced. Names and times only.
 */
data class Rotation(
    val pending: List<String>,
    val last: String?,
    val seedPending: List<String>,
    val seedLast: String?,
    val rings: List<RingRotation>,
)

/** The page's Controllers: the computers, and how far a replacing of keys has come (null: an older control node). */
data class ControllersView(val rows: List<ControllerRow>, val rotation: Rotation?)

object Controllers {
    /** `GET /api/controllers` (kiwi-server pull requests 558 and 559 and newer). */
    fun read(api: ControlApi): ControllersView {
        val j = answered(api.call("GET", "/api/controllers"))
        val rot = j["rotation"] as? kotlinx.serialization.json.JsonObject
        return ControllersView(
            rows(j),
            rot?.let { r ->
                Rotation(
                    pending = r.texts("pending"),
                    last = r.text("last")?.takeIf { it.isNotEmpty() },
                    seedPending = r.texts("seed_pending"),
                    seedLast = r.text("seed_last")?.takeIf { it.isNotEmpty() },
                    rings = r.objects("rings").mapNotNull { g ->
                        val name = g.text("name")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                        RingRotation(name, g.texts("pending"), g.flag("under_way"), g.text("last")?.takeIf { it.isNotEmpty() })
                    },
                )
            },
        )
    }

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
        401, 403 -> throw KiwiException(Problem.LoggedOut)
        404, 405 -> if (answer.text("error") == null) throw KiwiException(Problem.OldControlNode) else throw KiwiException(Problem.Refused, said = answer.text("error"))
        else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
    }
}
