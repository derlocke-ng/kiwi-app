package io.github.derlocke_ng.kiwi.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class InstallMediaPlaceTest {
    @Test
    fun `a setup step's install media lead to their place, everything else stays`() {
        assertEquals("/hosts/mango/install-media", installMediaPlace("/hosts/mango/media"))
        for (same in listOf("/hosts/mango", "/hosts/mango/install-media", "/hosts/mango/media/drop", "/desktops/desk/media", "/devices", "/")) {
            assertEquals(same, installMediaPlace(same))
        }
    }
}
