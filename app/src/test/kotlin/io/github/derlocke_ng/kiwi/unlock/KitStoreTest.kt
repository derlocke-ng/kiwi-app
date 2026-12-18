package io.github.derlocke_ng.kiwi.unlock

import io.github.derlocke_ng.kiwi.FakeSealer
import io.github.derlocke_ng.kiwi.core.KiwiException
import io.github.derlocke_ng.kiwi.core.Problem
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** The phone's SSH key is the one the boot systems let in: nothing but its absence may make another. */
class KitStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val file get() = File(folder.root, "unlock-ssh.bin")

    @Test
    fun `a key that cannot be read for a moment stays the key`() {
        val sealer = FakeSealer()
        val key = KitStore(folder.root, sealer).sshKey().public
        val rests = file.readBytes()
        sealer.busy = 1
        runCatching { KitStore(folder.root, sealer).sshKey() }
        assertArrayEquals("written over", rests, file.readBytes())
        assertEquals(key, KitStore(folder.root, sealer).sshKey().public)
    }

    @Test
    fun `unlocking asks for the key kept, and makes none`() {
        val sealer = FakeSealer()
        val kits = KitStore(folder.root, sealer)
        // never made: nothing is, here
        assertNull(kits.kept())
        assertFalse(file.exists())
        val key = kits.sshKey().public
        sealer.busy = 1
        assertEquals(Problem.KeptUnread, assertThrows(KiwiException::class.java) { kits.kept() }.problem)
        assertEquals(key, kits.kept()!!.public)
    }

    @Test
    fun `a key that can never be read again is made anew while the control node is there`() {
        val sealer = FakeSealer()
        val key = KitStore(folder.root, sealer).sshKey().public
        sealer.gone = true
        assertNull(KitStore(folder.root, sealer).kept())
        val other = KitStore(folder.root, sealer).sshKey().public
        assertNotEquals(key, other)
        sealer.gone = false
        assertEquals(other, KitStore(folder.root, sealer).kept()!!.public)
    }
}
