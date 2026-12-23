package io.github.derlocke_ng.kiwi.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ShortHelpTest {
    @Test
    fun `a help of one line stands as it is`() = assertEquals("What gets installed" to "", shortHelp("What gets installed"))

    @Test
    fun `of a long one its first sentence, and all of it behind the mark`() {
        val wiped = "WIPED by the install media without asking — /dev/sda, /dev/nvme0n1, /dev/vda"
        assertEquals("WIPED by the install media without asking" to wiped, shortHelp(wiped))
        val dhcp = "On: the router gives the address. Off: the static IP address below, or the next free one"
        assertEquals("On: the router gives the address" to dhcp, shortHelp(dhcp))
    }

    @Test
    fun `an example ends no sentence, and a long sentence is not cut`() {
        val zone = "An IANA name, e.g. Europe/Berlin: the clock of logs, backups and the reboot time"
        assertEquals("" to zone, shortHelp(zone))
    }
}
