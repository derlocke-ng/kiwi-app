package io.github.derlocke_ng.kiwi

import io.github.derlocke_ng.kiwi.ui.Destination
import org.junit.Assert.assertEquals
import org.junit.Test

class DestinationTest {
    @Test
    fun bottomBarHasTheFourDestinationsInOrder() {
        assertEquals(
            // kiwi-server's areas.py: the first three are the phone's bar
            listOf("home", "machines", "services", "more"),
            Destination.entries.map { it.route },
        )
    }

    @Test
    fun routesAreUnique() {
        val routes = Destination.entries.map { it.route }
        assertEquals(routes.size, routes.toSet().size)
    }
}
