package io.github.derlocke_ng.kiwi.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsRouteTest {
    @Test
    fun `a link of the page to a settings section opens Kiwi's settings at it`() {
        assertEquals("more/settings?section=base%3AMachine", kiwiRoute("/settings?section=base:Machine"))
        assertEquals("machines/sorbet/settings?section=role", kiwiRoute("/hosts/sorbet?tab=settings&section=role"))
        assertEquals("machines/yuzu/settings?section=base%3ADisk%20unlock", kiwiRoute("/hosts/yuzu/settings?section=base%3ADisk%20unlock"))
        assertEquals("machines/yuzu/settings", kiwiRoute("/hosts/yuzu/settings"))
        assertEquals("more/settings", kiwiRoute("/settings"))
        assertEquals("machines/sorbet", kiwiRoute("/hosts/sorbet"))
        // nothing odd goes into a route
        assertEquals("more/settings", kiwiRoute("/settings?section=" + "x".repeat(90)))
        assertEquals("more/settings?section=a%26b%3Fc", kiwiRoute("/settings?section=a%26b%3Fc"))
    }

    @Test
    fun `Compliance's Documents for audits opens that section`() {
        assertEquals("/settings?section=base%3ADocuments", settingsSpot("/settings#documents"))
        assertEquals("more/settings?section=base%3ADocuments", kiwiRoute(settingsSpot("/settings#documents")))
        // another spot, or one on another page: as it is
        assertEquals("/settings#other", settingsSpot("/settings#other"))
        assertEquals("/desktops/desk?tab=settings#install", settingsSpot("/desktops/desk?tab=settings#install"))
        assertEquals("/settings?section=role#documents", settingsSpot("/settings?section=role#documents"))
    }
}
