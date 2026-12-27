package io.github.derlocke_ng.kiwi.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class BareAddressTest {
    @Test
    fun onlyHttpsGoes() {
        assertEquals("cloud.papaya.home", bareAddress("https://cloud.papaya.home/"))
        assertEquals("github.com/example/kiwi-modules", bareAddress("https://github.com/example/kiwi-modules.git"))
        assertEquals("http://printer.home", bareAddress("http://printer.home"))
        assertEquals("cloud.papaya.home:8443/admin", bareAddress("https://cloud.papaya.home:8443/admin"))
        assertEquals("git@example.org:me/mods", bareAddress("git@example.org:me/mods.git"))
    }
}
