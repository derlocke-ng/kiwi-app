package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The firmware updates fwupd offers on a machine, as its page shows them (kiwi-server's
 * firmware.offer): [list] in words, [only] the updates as shown (the job installs exactly
 * these, or nothing when the list changed), [ask] and [askNow] the page's own questions.
 */
data class FirmwareOffer(
    val list: String,
    val count: Int,
    val only: String,
    val restart: String,
    val needsRestart: Boolean,
    val now: String,
    val ask: String,
    val askNow: String,
)

object Firmware {
    /** `GET /api/hosts/{name}/firmware` (kiwi-server pull request 558): null when nothing is offered, or the control node is older. */
    fun of(api: ControlApi, host: String): FirmwareOffer? {
        if (!isDeviceName(host)) throw KiwiException(Problem.BadName)
        val answer = api.call("GET", "/api/hosts/$host/firmware")
        val j = when (answer.status) {
            200 -> answer.json
            401, 403 -> throw KiwiException(Problem.LoggedOut)
            // an older control node knows no such route ({"detail": "Not Found"}); a machine it does not know says so
            404 -> if (answer.text("error") == null) return null else throw KiwiException(Problem.Refused, said = answer.text("error"))
            405 -> return null
            else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
        }
        val f = j["firmware"] as? JsonObject ?: return null
        val only = f.text("only").orEmpty()
        if (only.isEmpty()) return null
        return FirmwareOffer(
            list = f.text("list").orEmpty(),
            count = (f["count"] as? JsonPrimitive)?.content?.toIntOrNull() ?: 0,
            only = only,
            restart = f.text("restart").orEmpty(),
            needsRestart = f.flag("needs_restart"),
            now = f.text("now").orEmpty(),
            ask = f.text("ask").orEmpty(),
            askNow = f.text("ask_now").orEmpty(),
        )
    }
}
