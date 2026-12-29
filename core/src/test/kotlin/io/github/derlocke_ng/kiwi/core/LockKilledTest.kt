package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Kiwi killed in the middle of a change of its lock, once at every step there is: each Keystore key made or deleted, and each
 * file as it is about to take the place of the one before. Whatever is left opens, by the lock of before or by the new one.
 */
class LockKilledTest {
    @get:Rule
    val folder = TemporaryFolder()

    private var start = 1
    private val old = "428913"
    private val new = "battery staple"

    /** Kiwi started anew over what is on the phone: the file, the Keystore, the tries. */
    private inner class OnThePhone(val file: File, val vault: FakeVault) {
        var tries: String? = null
        private val clock = object : LockTries.Clock {
            override fun running() = 1_000_000L
            override fun boot() = start
        }
        private val kept = object : LockTries.Kept {
            override fun read() = tries
            override fun write(text: String) = true.also { tries = text }
        }

        fun kiwi() = Phone(file, vault, tries = LockTries(kept, clock), boot = { start })

        /** What opens it now: tried as its owner would, with all they may know. */
        fun opens(): Set<String> = buildSet {
            tries = null
            for ((name, open) in listOf<Pair<String, (Phone) -> AgeKey>>(
                "old" to { it.open(Lock.Password, old) }, "new" to { it.open(Lock.Password, new) }, "screen" to { it.open(Lock.ScreenLock) },
            )) if (runCatching { open(kiwi()) }.isSuccess) add(name)
        }
    }

    /**
     * [change] made on a phone as [before] left it, killed at the first step, then at the second, until it comes to its end.
     * [cut]: the file is not written either: killed as the new one is about to take its place.
     */
    private fun everywhere(what: String, may: Set<String>, before: (Phone, AgeKey) -> Unit, change: (Phone, AgeKey) -> Unit) {
        FakeControlNode().use { node ->
            for (cut in listOf(false, true)) {
                var steps = 0
                while (true) {
                    start = 1
                    val on = OnThePhone(File(folder.newFolder(), "controller.json"), FakeVault())
                    val key = on.kiwi().join(node.newInvite(), "p${node.controllers.size}").second
                    before(on.kiwi(), key)
                    val blocked = File(on.file.path + ".new")
                    if (cut) blocked.mkdirs()
                    on.vault.diesIn = steps
                    val ended = runCatching { change(on.kiwi(), key) }
                    val killed = ended.exceptionOrNull() is Killed
                    on.vault.diesIn = -1
                    blocked.delete()
                    val opens = on.opens()
                    assertTrue("$what, ${if (cut) "file cut, " else ""}killed at step $steps: opens by nothing", opens.isNotEmpty())
                    assertTrue("$what, step $steps: $opens", may.containsAll(opens))
                    // and the same change goes through afterwards, with no key left over that guards nothing
                    if (killed || cut) {
                        val by = if ("new" in opens) on.kiwi().open(Lock.Password, new) else if ("old" in opens) on.kiwi().open(Lock.Password, old) else on.kiwi().open(Lock.ScreenLock)
                        assertEquals(key.public, by.public)
                        on.kiwi().set(Lock.Password, by, new)
                        assertEquals(setOf("new"), on.opens())
                        assertTrue("$what, step $steps: ${on.vault.keys}", on.vault.keys.size <= 2)
                    }
                    if (!killed) break
                    steps++
                }
                assertTrue("$what: no step was found to be killed at", cut || steps > 0)
            }
        }
    }

    @Test
    fun `another password`() = everywhere("another password", setOf("old", "new"), { p, k -> p.set(Lock.Password, k, old) }) { p, k -> p.set(Lock.Password, k, new) }

    @Test
    fun `another password with a fingerprint beside it`() = everywhere(
        "another password, finger", setOf("old", "new"), { p, k -> p.set(Lock.Password, k, old); p.set(Lock.Biometric, k) },
    ) { p, k -> p.set(Lock.Password, k, new) }

    @Test
    fun `from the screen lock to a password`() = everywhere("to a password", setOf("screen", "new"), { _, _ -> }) { p, k -> p.set(Lock.Password, k, new) }

    @Test
    fun `from a password to the screen lock`() = everywhere(
        "to the screen lock", setOf("old", "screen"), { p, k -> p.set(Lock.Password, k, old); p.set(Lock.Biometric, k) },
    ) { p, k -> p.set(Lock.ScreenLock, k) }

    @Test
    fun `a fingerprint on`() = everywhere("a fingerprint on", setOf("old"), { p, k -> p.set(Lock.Password, k, old) }) { p, k -> p.set(Lock.Biometric, k) }

    @Test
    fun `a fingerprint off`() = everywhere("a fingerprint off", setOf("old"), { p, k -> p.set(Lock.Password, k, old); p.set(Lock.Biometric, k) }) { p, _ -> p.remove(Lock.Biometric) }

    @Test
    fun `the phone started, and the password given after it`() {
        everywhere("restarted", setOf("old"), { p, k -> p.set(Lock.Password, k, old); p.set(Lock.Biometric, k); start = 2 }) { p, _ -> p.restarted() }
        everywhere("the password after it", setOf("old"), { p, k -> p.set(Lock.Password, k, old); p.set(Lock.Biometric, k); start = 2; p.restarted() }) { p, _ -> p.open(Lock.Password, old) }
    }

    @Test
    fun `a rekey begun, and ended either way`() {
        val with = { p: Phone, k: AgeKey -> p.set(Lock.Password, k, old); p.set(Lock.Biometric, k) }
        everywhere("a rekey begun", setOf("old"), with) { p, _ -> p.rekeyBegin(Rekey.newId(), AgeKey.new(true), old); p.rekeyEnded(false) }
        for (done in listOf(true, false)) {
            FakeControlNode().use { node ->
                var steps = 0
                while (true) {
                    val on = OnThePhone(File(folder.newFolder(), "controller.json"), FakeVault())
                    val key = on.kiwi().join(node.newInvite(), "r$steps").second
                    with(on.kiwi(), key)
                    val next = AgeKey.new(true)
                    on.kiwi().rekeyBegin(Rekey.newId(), next, old)
                    on.vault.diesIn = steps
                    val killed = runCatching { on.kiwi().rekeyEnded(done) }.exceptionOrNull() is Killed
                    on.vault.diesIn = -1
                    // the file says which key holds, whatever the Keystore had time for
                    assertEquals(if (done) next.public else key.public, on.kiwi().open(Lock.Password, old).public)
                    if (!killed) break
                    steps++
                }
                assertTrue(steps > 0)
            }
        }
    }
}
