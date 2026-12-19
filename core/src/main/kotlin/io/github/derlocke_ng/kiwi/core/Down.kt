package io.github.derlocke_ng.kiwi.core

/**
 * A machine that goes down as planned, as the control node announces it before it goes: [why] is reboot, poweroff or
 * update, [by] who asked for it, [at] seconds since 1970. [control]: it is the control node itself. [unlock]: its disk
 * is expected to wait for a person after the restart; the boot system's own answer decides.
 */
data class Down(val name: String, val why: String, val by: String, val at: Long, val control: Boolean, val unlock: Boolean) {
    /** [at] by this phone's clock and time zone, as 15:09. */
    val time: String
        get() = java.time.format.DateTimeFormatter.ofPattern("HH:mm").format(java.time.Instant.ofEpochSecond(at).atZone(java.time.ZoneId.systemDefault()))
}
