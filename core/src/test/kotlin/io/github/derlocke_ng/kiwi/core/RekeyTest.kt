package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RekeyTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `the copy key is as kiwi-server makes it, and the last 8 characters are checked as typed`() {
        // kiwi-server: sha256(b"kiwi-server copy key 1\0" + identity.strip().upper())
        val id = "AGE-SECRET-KEY-PQ-1ABCDEFGH"
        val want = java.security.MessageDigest.getInstance("SHA-256")
            .digest("kiwi-server copy key 1\u0000AGE-SECRET-KEY-PQ-1ABCDEFGH".toByteArray()).joinToString("") { "%02x".format(it) }
        assertEquals(want, Rekey.copyKey(" ${id.lowercase()} \n"))
        assertTrue(Rekey.typedRight(id, "abcd efgh"))
        assertFalse(Rekey.typedRight(id, "ABCDEFG"))
        assertTrue(Regex("[0-9a-f]{32}").matches(Rekey.newId()))
    }

    private fun joined(node: FakeControlNode, phone: Phone): Pair<Membership, AgeKey> = phone.join(node.newInvite(), "phone", "a long password")

    @Test
    fun `a rekey, the new key holds, the others join again, the store is hybrid`() {
        FakeControlNode().use { node ->
            node.controllers["laptop"] = AgeKey.new().public
            val vault = FakeVault()
            val phone = Phone(File(folder.root, "phone.json"), vault)
            val (me, old) = joined(node, phone)
            val api = phone.login(me, old)
            val key = AgeKey.new(combined = true)
            val recovery = AgeKey.new(combined = true)
            val id = Rekey.newId()
            assertEquals(setOf(Lock.Password), phone.rekeyBegin(id, key, "a long password"))
            assertEquals(PendingRekey(id, key.public), phone.pendingRekey())

            val end = Rekey.ask(api, id, "the control password", key, recovery)
            assertEquals(RekeyEnd.Done(listOf("laptop")), end)
            val asked = node.rekeyAsked!!
            assertEquals(recovery.public, (asked["recovery"] as kotlinx.serialization.json.JsonPrimitive).content)
            assertEquals(Rekey.copyKey(recovery.secret), (asked["copy_key"] as kotlinx.serialization.json.JsonPrimitive).content)
            // the recovery key itself never leaves the phone
            assertFalse(asked.toString().contains(recovery.secret))

            assertEquals(key.public, phone.openRekeyed(Lock.Password, "a long password").public)
            phone.rekeyEnded(true)
            assertNull(phone.pendingRekey())
            assertEquals(key.public, phone.open(Lock.Password, "a long password").public)
            phone.login(me, key)
            assertTrue(node.combined)
        }
    }

    @Test
    fun `a wrong password changes nothing, and the old key stays`() {
        FakeControlNode().use { node ->
            val phone = Phone(File(folder.root, "phone.json"), FakeVault())
            val (me, old) = joined(node, phone)
            val api = phone.login(me, old)
            val key = AgeKey.new(combined = true)
            val id = Rekey.newId()
            phone.rekeyBegin(id, key, "a long password")
            val end = Rekey.ask(api, id, "not it", key, AgeKey.new(combined = true))
            assertTrue(end is RekeyEnd.NotDone && end.said.contains("password"))
            phone.rekeyEnded(false)
            assertNull(phone.pendingRekey())
            assertEquals(old.public, phone.open(Lock.Password, "a long password").public)
            assertFalse(node.combined)
        }
    }

    @Test
    fun `an answer lost on the way is asked for by its id, with the new key once the old login is over`() {
        FakeControlNode().use { node ->
            node.rekeyAnswerLost = true
            val phone = Phone(File(folder.root, "phone.json"), FakeVault())
            val (me, old) = joined(node, phone)
            val api = phone.login(me, old)
            val key = AgeKey.new(combined = true)
            val id = Rekey.newId()
            phone.rekeyBegin(id, key, "a long password")
            assertEquals(RekeyEnd.NotKnown, Rekey.ask(api, id, "the control password", key, AgeKey.new(combined = true)))
            val pending = phone.pendingRekey()!!
            // the old token is over: logged in with the new key
            val again = phone.login(me, phone.openRekeyed(Lock.Password, "a long password"))
            assertEquals(RekeyEnd.Done(emptyList()), Rekey.state(again, pending.id, pending.public))
            // an id the control node never saw is given up for good there
            assertEquals(RekeyEnd.NotDone(""), Rekey.state(again, Rekey.newId(), pending.public))
        }
    }

    @Test
    fun `the screen lock's new key is wrapped beside the old one, and a lock without its password goes`() {
        FakeControlNode().use { node ->
            val phone = Phone(File(folder.root, "phone.json"), FakeVault())
            val (me, old) = joined(node, phone)
            phone.set(Lock.ScreenLock, old)
            val key = AgeKey.new(combined = true)
            // opened by the screen lock: the password is not at hand
            assertEquals(setOf(Lock.ScreenLock), phone.rekeyBegin(Rekey.newId(), key, null))
            assertEquals(old.public, phone.open(Lock.ScreenLock).public)
            assertEquals(key.public, phone.openRekeyed(Lock.ScreenLock).public)
            phone.rekeyEnded(true)
            assertEquals(setOf(Lock.ScreenLock), phone.locks())
            assertEquals(key.public, phone.open(Lock.ScreenLock).public)
            assertEquals(me, phone.membership())
        }
    }

    @Test
    fun `the plan is read where the control node gives it`() {
        FakeControlNode().use { node ->
            val phone = Phone(File(folder.root, "phone.json"), FakeVault())
            val (me, old) = joined(node, phone)
            val api = phone.login(me, old)
            assertNull(Store.read(api).joinAgain)
            node.joinAgain = listOf("laptop")
            node.rekeyWhy = "a job is running"
            val plan = Store.read(api)
            assertEquals(listOf("laptop"), plan.joinAgain)
            assertEquals("a job is running", plan.why)
        }
    }
}
