package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonPrimitive

/**
 * How one machine's disk opens (`GET /api/unlock`, kiwi-server's unlock.picture): in the page's
 * sentence ([line]), whether it would wait for a person after a power cut ([attention]), which
 * machines it needs to open, and its own ring where it has one ([ring], [ringOn]): switched
 * off, it waits at boot; [window] minutes is how long "for a while" lasts.
 */
data class DiskOpens(
    val name: String,
    val way: String,
    val line: String,
    val attention: Boolean,
    val needs: List<String>,
    val openers: List<String>,
    val ring: String,
    val ringOn: Boolean,
    val window: Int,
    val canWindow: Boolean,
)

object Unlock {
    fun picture(api: ControlApi): List<DiskOpens> {
        val answer = api.call("GET", "/api/unlock")
        val j = when (answer.status) {
            200 -> answer.json
            401, 403 -> throw KiwiException(Problem.LoggedOut)
            404, 405 -> throw KiwiException(Problem.OldControlNode)
            else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
        }
        return j.objects("machines").mapNotNull { m ->
            val name = m.text("name")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            DiskOpens(
                name = name,
                way = m.text("way").orEmpty(),
                line = m.text("line").orEmpty().ifEmpty { m.text("way").orEmpty() },
                attention = m.flag("attention"),
                needs = m.texts("needs"),
                openers = m.texts("openers"),
                ring = m.text("switch").orEmpty(),
                ringOn = m.flag("switch_on"),
                window = (m["window"] as? JsonPrimitive)?.content?.toIntOrNull() ?: 5,
                canWindow = m.flag("can_window"),
            )
        }
    }
}
