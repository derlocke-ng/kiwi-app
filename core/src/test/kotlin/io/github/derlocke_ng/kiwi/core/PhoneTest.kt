package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PhoneTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun problem(block: () -> Unit): Problem = assertThrows(KiwiException::class.java) { block() }.problem

    private fun file() = File(folder.root, "controller.json")

    private fun revision(me: Membership, key: AgeKey) =
        Controller.login(me, key).call("GET", "/api/fleet/revision").text("revision")

    @Test
    fun joinsKeepsTheKeyWrappedAndOpensItAgain() {
        FakeControlNode().use { node ->
            val vault = FakeVault()
            assertNull(Phone(file(), vault).membership())
            val (me, key) = Phone(file(), vault).join(node.newInvite(), "phone")
            assertEquals("phone", me.name)
            assertFalse(file().readText().contains("AGE-SECRET-KEY"))
            assertFalse(file().readText().contains(key.secret.reversed()))

            // as after a restart: from the file alone
            val again = Phone(file(), vault)
            assertEquals(me, again.membership())
            assertEquals(setOf(Lock.ScreenLock), again.locks())
            assertEquals("rev-for-phone", revision(me, again.open(Lock.ScreenLock)))
        }
    }

    @Test
    fun aStoreOfCombinedKeysIsJoinedWithOne() {
        FakeControlNode().use { node ->
            node.combined = true
            val vault = FakeVault()
            val (me, key) = Phone(file(), vault).join(node.newInvite(), "phone")
            assertTrue(key.combined)
            assertFalse(file().readText().contains("AGE-SECRET-KEY"))
            val again = Phone(file(), vault).open(Lock.ScreenLock)
            assertTrue(again.combined)
            assertEquals("rev-for-phone", revision(me, again))
            // and under a password, a combined key's longer secret too
            again.let { Phone(file(), vault).set(Lock.Password, it, "a long password") }
            assertEquals(key.public, Phone(file(), vault).open(Lock.Password, "a long password").public)
        }
    }

    @Test
    fun aPhonesOneCodeJoinsWithItsCode() {
        // what follows the code (its name, its group) is not part of the code
        FakeControlNode().use { node ->
            val (me, _) = Phone(file(), FakeVault()).join(node.newInvite() + "&as=pixel&group=family", "pixel")
            assertEquals("pixel", me.name)
        }
    }

    @Test
    fun staysLockedUntilTheOwnerWasAsked() {
        FakeControlNode().use { node ->
            val vault = FakeVault()
            val phone = Phone(file(), vault)
            val (_, key) = phone.join(node.newInvite(), "phone")
            vault.locked += Lock.ScreenLock
            assertEquals(Problem.Locked, problem { phone.open(Lock.ScreenLock) })
            vault.locked.clear()
            assertEquals(key.public, phone.open(Lock.ScreenLock).public)
        }
    }

    @Test
    fun withAPasswordTheKeyRestsUnderIt() {
        FakeControlNode().use { node ->
            // no screen lock on this phone: the password needs none
            val phone = Phone(file(), FakeVault(cannot = setOf(Lock.ScreenLock, Lock.Biometric)))
            val (me, key) = phone.join(node.newInvite(), "phone", "correct horse")
            assertEquals(setOf(Lock.Password), phone.locks())
            assertEquals(key.public, phone.open(Lock.Password, "correct horse").public)
            assertEquals("rev-for-phone", revision(me, phone.open(Lock.Password, "correct horse")))
            assertEquals(Problem.WrongPassword, problem { phone.open(Lock.Password, "correct horsf") })
            assertEquals(Problem.WrongPassword, problem { phone.open(Lock.Password) })
            assertEquals(Problem.KeyLost, problem { phone.open(Lock.ScreenLock) })
        }
    }

    /** The phone's storage does not take it: said so, and what was kept before still opens. */
    @Test
    fun whatCannotBeWrittenLeavesWhatWasKept() {
        FakeControlNode().use { node ->
            val file = file()
            val phone = Phone(file, FakeVault())
            val (_, key) = phone.join(node.newInvite(), "phone", "correct horse")
            val blocked = File(file.path + ".new").apply { mkdirs() }
            assertEquals(Problem.KeptUnwritten, problem { phone.set(Lock.ScreenLock, key) })
            assertEquals(setOf(Lock.Password), phone.locks())
            assertEquals(key.public, phone.open(Lock.Password, "correct horse").public)
            blocked.delete()
            phone.set(Lock.ScreenLock, key)
            assertEquals(setOf(Lock.ScreenLock), phone.locks())
        }
    }

    /** A phone whose start is counted, with its wrong tries. */
    private class Started(file: File, val vault: FakeVault = FakeVault()) {
        var start = 3
        var now = 1_000L
        private var count: String? = null
        private val tries = LockTries(
            object : LockTries.Kept {
                override fun read() = count
                override fun write(text: String) = true.also { count = text }
            },
            object : LockTries.Clock {
                override fun running() = now
                override fun boot() = start
            },
        )
        val phone = Phone(file, vault, tries = tries, boot = { start })
    }

    @Test
    fun `the password and the screen lock take each other's place, and the old key goes only then`() {
        FakeControlNode().use { node ->
            val vault = FakeVault()
            val phone = Phone(file(), vault)
            val (_, key) = phone.join(node.newInvite(), "phone")
            phone.set(Lock.Password, key, "correct horse")
            assertEquals(setOf(Lock.Password), phone.locks())
            assertEquals(Problem.KeyLost, problem { phone.open(Lock.ScreenLock) })
            assertEquals(listOf(Lock.Password), vault.keys.values.toList())
            // another password: the old one is of no use
            phone.set(Lock.Password, key, "battery staple")
            assertEquals(Problem.WrongPassword, problem { phone.open(Lock.Password, "correct horse") })
            assertEquals(key.public, phone.open(Lock.Password, "battery staple").public)
            // a PIN of six digits is one too
            phone.set(Lock.Password, key, "428913")
            assertEquals(key.public, phone.open(Lock.Password, "428913").public)
            phone.set(Lock.ScreenLock, key)
            assertEquals(setOf(Lock.ScreenLock), phone.locks())
            assertEquals(listOf(Lock.ScreenLock), vault.keys.values.toList())
            assertEquals(Problem.LastLock, problem { phone.remove(Lock.ScreenLock) })
        }
    }

    @Test
    fun `a fingerprint opens it beside the password, and after a restart only once that was given`() {
        FakeControlNode().use { node ->
            val p = Started(file())
            val (_, key) = p.phone.join(node.newInvite(), "phone")
            assertEquals(Problem.PasswordFirst, problem { p.phone.set(Lock.Biometric, key) })
            p.phone.set(Lock.Password, key, "428913")
            p.phone.set(Lock.Biometric, key)
            assertEquals(setOf(Lock.Password, Lock.Biometric), p.phone.locks())
            assertTrue(p.phone.fingerNow())
            assertEquals(key.public, p.phone.open(Lock.Biometric).public)

            p.start++
            assertFalse(p.phone.fingerNow())
            assertEquals(Phone.Finger.Restarted, p.phone.finger())
            assertEquals(Problem.PasswordFirst, problem { p.phone.open(Lock.Biometric) })
            // what it opened is gone from the phone, not only refused
            p.phone.restarted()
            assertEquals(listOf(Lock.Password), p.vault.keys.values.toList())
            assertEquals(setOf(Lock.Password, Lock.Biometric), p.phone.locks())
            p.phone.open(Lock.Password, "428913")
            assertTrue(p.phone.fingerNow())
            assertEquals(key.public, p.phone.open(Lock.Biometric).public)

            p.phone.remove(Lock.Biometric)
            assertEquals(setOf(Lock.Password), p.phone.locks())
            p.phone.open(Lock.Password, "428913")
            assertFalse(p.phone.fingerNow())
        }
    }

    @Test
    fun `a new finger on the phone ends the fingerprint's key alone`() {
        FakeControlNode().use { node ->
            val p = Started(file())
            val (_, key) = p.phone.join(node.newInvite(), "phone", "428913")
            p.phone.set(Lock.Biometric, key)
            p.vault.lost += Lock.Biometric
            assertEquals(Problem.FingersChanged, problem { p.phone.open(Lock.Biometric) })
            assertEquals(Phone.Finger.Changed, p.phone.finger())
            assertEquals(key.public, p.phone.open(Lock.Password, "428913").public)
            assertEquals(key.public, p.phone.open(Lock.Biometric).public)
        }
    }

    @Test
    fun `wrong passwords wait, a right one ends it, and a phone that did not answer counts none`() {
        FakeControlNode().use { node ->
            val p = Started(file())
            val (_, key) = p.phone.join(node.newInvite(), "phone", "428913")
            repeat(3) { assertEquals(Problem.WrongPassword, problem { p.phone.open(Lock.Password, "000000") }) }
            assertEquals(2, p.phone.triesLeft())
            p.vault.trouble = Problem.KeptUnread
            repeat(9) { assertEquals(Problem.KeptUnread, problem { p.phone.open(Lock.Password, "428913") }) }
            p.vault.trouble = null
            assertEquals(2, p.phone.triesLeft())
            repeat(2) { assertEquals(Problem.WrongPassword, problem { p.phone.open(Lock.Password, "000000") }) }
            assertEquals(Problem.TooManyTries, problem { p.phone.open(Lock.Password, "428913") })
            assertEquals(30_000, p.phone.waits())
            p.now += 30_000
            assertEquals(key.public, p.phone.open(Lock.Password, "428913").public)
            assertEquals(5, p.phone.triesLeft())
        }
    }

    @Test
    fun `what an older Kiwi kept opens, and becomes one lock`() {
        FakeControlNode().use { node ->
            for (locks in listOf(setOf("password", "screenlock", "biometric"), setOf("biometric"), setOf("screenlock"))) {
                val file = File(folder.root, "old-${locks.size}-${locks.first()}.json")
                val vault = FakeVault()
                val phone = Phone(file, vault)
                val (me, key) = phone.join(node.newInvite(), "phone${locks.size}${locks.first().take(1)}")
                // as it stood in the file before: every lock beside the others, no word of the fingerprint
                val boxes = locks.associateWith { name ->
                    val lock = Lock.entries.first { it.name.lowercase() == name }
                    val secret = key.secret.toByteArray()
                    java.util.Base64.getEncoder().encodeToString(vault.wrap(lock, if (lock == Lock.Password) PasswordBox.seal("correct horse", secret) else secret))
                }
                file.writeText(
                    JsonObject(jsonOf("url" to me.url, "name" to me.name, "store" to me.store, "ca" to me.caPem) + ("locks" to JsonObject(boxes.mapValues { JsonPrimitive(it.value) }))).toString(),
                )
                val by = if ("password" in locks) Lock.Password else Lock.entries.first { it.name.lowercase() == locks.first() }
                // opened by the screen lock, the password is not proven yet: both stay, and nothing is lost
                if ("password" in locks) {
                    phone.settle(phone.open(Lock.ScreenLock), Lock.ScreenLock)
                    assertTrue(Lock.ScreenLock in phone.locks() && Lock.Password in phone.locks())
                }
                phone.settle(phone.open(by, "correct horse"), by)
                val now = if ("password" in locks) setOf(Lock.Password, Lock.Biometric) else setOf(Lock.ScreenLock)
                assertEquals(now, phone.locks())
                assertEquals(key.public, phone.open(if ("password" in locks) Lock.Password else Lock.ScreenLock, "correct horse").public)
            }
        }
    }

    /** Its answer got lost and Kiwi was updated: the finger is all there is, and it opens both keys. */
    @Test
    fun `an older Kiwi's fingerprint alone opens while a rekey waits`() {
        FakeControlNode().use { node ->
            val file = file()
            val vault = FakeVault()
            val phone = Phone(file, vault)
            val (_, key) = phone.join(node.newInvite(), "phone")
            fun finger(secret: AgeKey) = java.util.Base64.getEncoder().encodeToString(vault.wrap(Lock.Biometric, secret.secret.toByteArray()))
            val kept = kotlinx.serialization.json.Json.parseToJsonElement(file.readText()) as JsonObject
            file.writeText(JsonObject(kept + ("locks" to JsonObject(mapOf("biometric" to JsonPrimitive(finger(key)))))).toString())
            assertEquals(Phone.Finger.Now, phone.finger())
            assertEquals(key.public, phone.open(Lock.Biometric).public)
            val next = AgeKey.new(true)
            phone.rekeyBegin(Rekey.newId(), next, null)
            phone.ready(Lock.Biometric)
            assertEquals(key.public, phone.open(Lock.Biometric).public)
            assertEquals(next.public, phone.openRekeyed(Lock.Biometric).public)
        }
    }

    /** Its signs were counted another way when it was set: it opens, and a rekey keeps it; only a new one has to be longer. */
    @Test
    fun `an older Kiwi's password that is too short today goes through a rekey`() {
        val short = "\u2764\uFE0F\u2600\uFE0F\u2B50\uFE0F\u2602\uFE0F"
        FakeControlNode().use { node ->
            val file = file()
            val vault = FakeVault()
            val phone = Phone(file, vault)
            val (_, key) = phone.join(node.newInvite(), "phone", "correct horse")
            val box = java.util.Base64.getEncoder().encodeToString(vault.wrap(Lock.Password, PasswordBox.seal(short, key.secret.toByteArray())))
            val kept = kotlinx.serialization.json.Json.parseToJsonElement(file.readText()) as JsonObject
            file.writeText(JsonObject(kept + ("locks" to JsonObject(mapOf("password" to JsonPrimitive(box))))).toString())
            assertEquals(key.public, phone.open(Lock.Password, short).public)
            val next = AgeKey.new(true)
            phone.rekeyBegin(Rekey.newId(), next, short)
            assertEquals(next.public, phone.openRekeyed(Lock.Password, short).public)
            phone.rekeyEnded(true)
            assertEquals(next.public, phone.open(Lock.Password, short).public)
            assertEquals(Problem.WeakPassword, problem { phone.set(Lock.Password, next, short) })
            assertEquals(next.public, phone.open(Lock.Password, short).public)
        }
    }

    @Test
    fun `a phone that does not count its starts always asks for the password`() {
        FakeControlNode().use { node ->
            val phone = Phone(file(), FakeVault(), boot = { 0 })
            val (_, key) = phone.join(node.newInvite(), "phone", "428913")
            phone.set(Lock.Biometric, key)
            assertEquals(Phone.Finger.Restarted, phone.finger())
            assertEquals(Problem.PasswordFirst, problem { phone.open(Lock.Biometric) })
            phone.open(Lock.Password, "428913")
            assertEquals(Problem.PasswordFirst, problem { phone.open(Lock.Biometric) })
        }
    }

    @Test
    fun refusesALockThePhoneCannotGuard() {
        FakeControlNode().use { node ->
            val phone = Phone(file(), FakeVault(cannot = setOf(Lock.Biometric)))
            val (_, key) = phone.join(node.newInvite(), "phone")
            assertEquals(Problem.WeakPassword, problem { phone.set(Lock.Password, key, "short") })
            phone.set(Lock.Password, key, "correct horse")
            assertEquals(Problem.NoBiometric, problem { phone.set(Lock.Biometric, key) })
            phone.set(Lock.ScreenLock, key)
            assertEquals(setOf(Lock.ScreenLock), phone.locks())
        }
    }

    @Test
    fun withoutAScreenLockOrAPasswordNothingIsSent() {
        FakeControlNode().use { node ->
            val phone = Phone(file(), FakeVault(cannot = setOf(Lock.ScreenLock)))
            assertEquals(Problem.NoScreenLock, problem { phone.join(node.newInvite(), "phone") })
            assertEquals(Problem.WeakPassword, problem { phone.join(node.newInvite(), "phone", "short") })
            assertEquals(Problem.WeakPassword, problem { phone.join(node.newInvite(), "phone", "\u2764\uFE0F\u2600\uFE0F\u2B50\uFE0F") })
            assertTrue(node.requests.isEmpty())
            assertFalse(file().exists())
        }
    }

    @Test
    fun aRefusedInviteKeepsNothing() {
        FakeControlNode().use { node ->
            val link = node.newInvite()
            Phone(File(folder.root, "other.json"), FakeVault()).join(link, "tablet")
            val phone = Phone(file(), FakeVault())
            assertEquals(Problem.InviteRefused, problem { phone.join(link, "phone") })
            assertNull(phone.membership())
        }
    }

    @Test
    fun checksTheLinkAndTheNameFirst() {
        val vault = FakeVault()
        val phone = Phone(file(), vault)
        assertEquals(Problem.NotAnInvite, problem { phone.join("hello", "phone") })
        assertEquals(Problem.BadName, problem { phone.join("https://localhost:1/#join=abc.def", "My Phone") })
        assertEquals(0, vault.wraps)
    }

    @Test
    fun forgets() {
        FakeControlNode().use { node ->
            val vault = FakeVault()
            val phone = Phone(file(), vault)
            phone.join(node.newInvite(), "phone")
            phone.forget()
            assertNull(phone.membership())
            assertTrue(phone.locks().isEmpty())
            assertTrue(vault.keys.isEmpty())
            assertEquals(Problem.KeyLost, problem { phone.open(Lock.ScreenLock) })
        }
    }

    @Test
    fun aBrokenFileIsNoMembership() {
        for (text in listOf("{\"url\":\"https://x.example\"}", "not json",
            "{\"url\":\"u\",\"name\":\"n\",\"store\":\"s\",\"ca\":\"c\",\"locks\":{}}",
            "{\"url\":\"u\",\"name\":\"n\",\"store\":\"s\",\"ca\":\"c\",\"locks\":{\"door\":\"AAAA\"}}")) {
            file().writeText(text)
            assertNull(text, Phone(file(), FakeVault()).membership())
        }
    }

    @Test
    fun aRotatedCaTakenInTheBackgroundChangesOnlyTheCa() {
        val vault = FakeVault()
        val me = Membership("https://control.example.org", "phone", "store", "OLD CA")
        val session = Phone(file(), vault)
        session.keep(me, AgeKey.new())
        val locks = session.locks()
        // the background look has a Phone of its own
        Phone(file(), vault).caMoved(me.url, "NEW CA")
        assertEquals(me.copy(caPem = "NEW CA"), session.membership())
        assertEquals(locks, session.locks())
        // another network's CA is not taken
        Phone(file(), vault).caMoved("https://elsewhere.example.org", "OTHER CA")
        assertEquals("NEW CA", session.membership()!!.caPem)
    }
}

class PasswordBoxTest {
    @Test
    fun `the same digits and signs from another keyboard open it`() {
        val secret = byteArrayOf(1, 2, 3)
        for ((set, typed) in listOf("\u06F4\u06F2\u06F8\u06F9\u06F1\u06F3" to "428913", "428913" to "\uFF14\uFF12\uFF18\uFF19\uFF11\uFF13", "abcde\u2764\uFE0F" to "abcde\u2764")) {
            assertArrayEquals(secret, PasswordBox.open(typed, PasswordBox.seal(set, secret)))
        }
    }

    @Test
    fun `a password is as long as its signs`() {
        assertEquals(6, passwordLength("428913"))
        assertEquals(3, passwordLength("\u2764\uFE0F\u2600\uFE0F\u2B50\uFE0F"))
        assertEquals(0, passwordLength("\uFE0F".repeat(6)))
    }

    @Test
    fun `a box of an older Kiwi opens as it was typed`() {
        // (for letters and digits of ours both versions make the same key)
        val old = PasswordBox.seal("correct horse", byteArrayOf(1, 2, 3)).also { it[0] = 1 }
        assertArrayEquals(byteArrayOf(1, 2, 3), PasswordBox.open("correct horse", old))
        val digits = PasswordBox.seal("428913", byteArrayOf(1, 2, 3)).also { it[0] = 1 }
        assertEquals(Problem.WrongPassword, problem { PasswordBox.open("\uFF14\uFF12\uFF18\uFF19\uFF11\uFF13", digits) })
    }

    private fun problem(block: () -> Unit): Problem = assertThrows(KiwiException::class.java) { block() }.problem

    @Test
    fun opensWithThePasswordOnly() {
        val secret = "AGE-SECRET-KEY-1".toByteArray() + ByteArray(58) { 'Q'.code.toByte() }
        val box = PasswordBox.seal("correct horse", secret)
        assertArrayEquals(secret, PasswordBox.open("correct horse", box))
        assertEquals(Problem.WrongPassword, problem { PasswordBox.open("Correct horse", box) })
        // what the Keystore's RSA key can wrap in one piece
        assertTrue(box.size <= 190)
    }

    @Test
    fun noTwoBoxesAreAlike() {
        val a = PasswordBox.seal("correct horse", byteArrayOf(1, 2, 3))
        val b = PasswordBox.seal("correct horse", byteArrayOf(1, 2, 3))
        assertFalse(a.contentEquals(b))
    }

    @Test
    fun aChangedBoxDoesNotOpen() {
        val box = PasswordBox.seal("correct horse", byteArrayOf(1, 2, 3))
        box[box.size - 1] = (box[box.size - 1] + 1).toByte()
        assertEquals(Problem.WrongPassword, problem { PasswordBox.open("correct horse", box) })
        assertEquals(Problem.KeyLost, problem { PasswordBox.open("correct horse", byteArrayOf(9, 9)) })
    }

    @Test
    fun takesTheSamePasswordHoweverItIsTyped() {
        // é as one character, and as e with an accent after it
        val box = PasswordBox.seal("café au lait", byteArrayOf(1))
        assertArrayEquals(byteArrayOf(1), PasswordBox.open("café au lait", box))
    }

    @Test
    fun `a join whose answer was lost is joined all the same, by the key the control node took`() {
        FakeControlNode().use { node ->
            node.joinAnswerLost = true
            val phone = Phone(File(kotlin.io.path.createTempDirectory().toFile(), "lost.json"), FakeVault())
            val (me, key) = phone.join(node.newInvite(), "pixel", "a long password")
            assertEquals("pixel", me.name)
            assertEquals(me, phone.membership())
            phone.login(me, key)
        }
    }

    @Test
    fun `a lost answer is found once the control node answers again, minutes later`() {
        FakeControlNode().use { node ->
            node.joinAnswerLost = true
            node.hellosDeaf = 3
            val phone = Phone(File(kotlin.io.path.createTempDirectory().toFile(), "deaf.json"), FakeVault()).apply { pickUpEveryMs = 10 }
            val (me, key) = phone.join(node.newInvite(), "pixel", "a long password")
            assertEquals("pixel", me.name)
            assertEquals(0, node.hellosDeaf)
            phone.login(me, key)
        }
    }

    @Test
    fun `a join that stands in line behind a job is sent again, and is one controller`() {
        for (takenLate in listOf(false, true)) FakeControlNode().use { node ->
            node.joinsUnanswered = if (takenLate) 1 else 3
            node.joinTakenLate = takenLate
            val before = node.controllers.size
            val phone = Phone(File(kotlin.io.path.createTempDirectory().toFile(), "line.json"), FakeVault()).apply { pickUpEveryMs = 10 }
            val (me, key) = phone.join(node.newInvite(), "pixel", "a long password")
            assertEquals("pixel", me.name)
            assertEquals(before + 1, node.controllers.size)
            phone.login(me, key)
        }
    }

    @Test
    fun `a join nobody ever answers is given up, and says so`() {
        FakeControlNode().use { node ->
            node.joinsUnanswered = 1000
            val phone = Phone(File(kotlin.io.path.createTempDirectory().toFile(), "never.json"), FakeVault()).apply { pickUpEveryMs = 10; pickUpForMs = 200 }
            assertEquals(Problem.NoAnswer, problem { phone.join(node.newInvite(), "pixel", "a long password") })
            assertNull(phone.membership())
        }
    }

    @Test
    fun `a control node that stays silent is given up after a while`() {
        FakeControlNode().use { node ->
            node.joinAnswerLost = true
            node.hellosDeaf = 1000
            val phone = Phone(File(kotlin.io.path.createTempDirectory().toFile(), "silent.json"), FakeVault()).apply { pickUpEveryMs = 10; pickUpForMs = 200 }
            assertEquals(Problem.InviteRefused, problem { phone.join(node.newInvite(), "pixel", "a long password") })
            assertNull(phone.membership())
        }
    }

    @Test
    fun `a lost answer under a name that was taken finds the name the control node gave`() {
        FakeControlNode().use { node ->
            node.controllers["pixel"] = AgeKey.new().public
            node.joinAnswerLost = true
            val phone = Phone(File(kotlin.io.path.createTempDirectory().toFile(), "taken.json"), FakeVault())
            val (me, _) = phone.join(node.newInvite(), "pixel", "a long password")
            assertEquals("pixel-2", me.name)
        }
    }

    @Test
    fun `a join refused for real keeps nothing`() {
        FakeControlNode().use { node ->
            val link = node.newInvite()
            // used by another phone first
            Phone(File(kotlin.io.path.createTempDirectory().toFile(), "first.json"), FakeVault()).join(link, "laptop", "a long password")
            val phone = Phone(File(kotlin.io.path.createTempDirectory().toFile(), "refused.json"), FakeVault())
            assertEquals(Problem.InviteRefused, problem { phone.join(link, "pixel", "a long password") })
            assertNull(phone.membership())
        }
    }

    @Test
    fun `what is kept and cannot be read is no phone that never joined`() {
        val file = java.io.File.createTempFile("controller", ".json").apply { delete() }
        val phone = Phone(file, FakeVault())
        assertNull(phone.membership())
        assertFalse(phone.unread())
        file.writeText("{\"url\": ")
        assertNull(phone.membership())
        assertTrue(phone.unread())
        file.delete()
    }
}
