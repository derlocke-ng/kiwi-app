package io.github.derlocke_ng.kiwi.unlock

import io.github.derlocke_ng.kiwi.FakeSealer
import io.github.derlocke_ng.kiwi.core.KitMachine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class BootPlacesTest {
    @get:Rule
    val dir = TemporaryFolder()

    @Test
    fun keptSealedReadBackAndGoneWhenLeaving() {
        val sealer = FakeSealer()
        val places = BootPlaces(dir.root, sealer)
        assertEquals(emptyList<KitMachine>(), places.read())
        val damson = KitMachine("damson", listOf("192.168.2.5"), 2222, "ssh-ed25519 AAAA", true, true)
        places.write(listOf(damson))
        assertFalse(File(dir.root, "boot-places.bin").readBytes().decodeToString().contains("damson"))
        assertEquals(listOf(damson), places.read())
        // a Keystore that says no for a moment: nothing known now, nothing lost
        sealer.busy = 1
        assertEquals(emptyList<KitMachine>(), places.read())
        assertEquals(listOf(damson), places.read())
        // another kit is taken: nothing of the one before, until its places are written
        places.drop()
        assertEquals(emptyList<KitMachine>(), places.read())
        places.write(listOf(damson.copy(addresses = listOf("192.168.2.6"))))
        assertEquals(listOf("192.168.2.6"), places.read().single().addresses)
        places.forget()
        assertTrue(dir.root.list()!!.isEmpty())
    }
}
