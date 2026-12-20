package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

/**
 * A machine that goes down as planned, as the control node announces it before it goes (`down`): [why] is reboot,
 * poweroff or update, [by] who asked for it, [at] seconds since 1970. [control]: it is the control node itself.
 * [unlock]: its disk is expected to wait for a person after the restart; the boot system's own answer decides.
 */
data class Down(val name: String, val why: String, val by: String, val at: Long, val control: Boolean, val unlock: Boolean) {
    /** [at] by this phone's clock and time zone, as 15:09. */
    val time: String
        get() = java.time.format.DateTimeFormatter.ofPattern("HH:mm").format(java.time.Instant.ofEpochSecond(at).atZone(java.time.ZoneId.systemDefault()))

    /**
     * Whether it goes on at [now] (seconds since 1970): a restart that takes longer than the control node's own ten
     * minutes is a fault, and one switched off is off after a while (it stays in the list until it is back).
     */
    fun goesOn(now: Long): Boolean = now - at < if (why == "poweroff") 5 * 60 else 10 * 60

    companion object {
        /** An order takes this long to begin: the control node may still answer, and not say it yet. */
        private const val BEGINS_S = 20

        /**
         * The control node's own restart as it stands after it answered at [now] with [said]: what it says itself, or
         * [known] from before while that can not have begun yet. Else it is up, and the restart over.
         */
        fun ofControl(said: List<Down>, known: Down?, now: Long): Down? =
            said.firstOrNull { it.control } ?: known?.takeIf { now - it.at < BEGINS_S }

        /** The list `down` of [json]; null where the control node says none (older than it). */
        fun of(json: JsonObject): List<Down>? = (json["down"] as? JsonArray)?.mapNotNull { d ->
            val o = d as? JsonObject ?: return@mapNotNull null
            val name = o.text("name")?.takeIf { isDeviceName(it) } ?: return@mapNotNull null
            val at = (o["at"] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.toLong() ?: 0L
            Down(name, o.text("why").orEmpty(), o.text("by").orEmpty().take(60), at, o.flag("control"), o.flag("unlock"))
        }
    }
}
