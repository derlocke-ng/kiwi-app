package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** A new controller waits for a yes from a device that is in (kiwi-server 953, "A device that is in says yes"). */
class JoinsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun problem(block: () -> Unit): Problem = assertThrows(KiwiException::class.java) { block() }.problem

    @Test
    fun `the fingerprint is the one kiwi-server's design gives`() {
        assertEquals("Z57F-NARR-GFIG-QW7R", Fingerprint.of("age1ql3z7hjy54pw3hyww5ayyfg7zqgvc7w3j2elw8zmrj2kg5sfn9aqmcac8p"))
        assertTrue(Fingerprint.looks("Z57F-NARR-GFIG-QW7R"))
        assertTrue(!Fingerprint.looks("z57f-narr-gfig-qw7r") && !Fingerprint.looks("Z57F-NARR-GFIG") && !Fingerprint.looks(null))
        // a hybrid key: as long as its recipient is, the same short form
        val hybrid = AgeKey.new(combined = true).public
        assertTrue(Fingerprint.looks(Fingerprint.of(hybrid)))
    }

    @Test
    fun `a join that waits reads nothing until a device that is in allows it`() {
        FakeControlNode().use { node ->
            // the phone that is in already
            val (first, firstKey) = Phone(File(folder.root, "first.json"), FakeVault()).join(node.newInvite(), "first")
            val admin = Controller.login(first, firstKey)
            assertEquals(emptyList<JoinWait>(), Joins.waiting(admin))

            node.holdJoins = true
            val phone = Phone(File(folder.root, "new.json"), FakeVault())
            val j = phone.prepareJoin(node.newInvite(), "pixel")
            val joined = phone.finishAsked(j)
            assertTrue(joined.waits)
            assertEquals(j.fingerprint, joined.fingerprint)
            // kept already: a Kiwi stopped meanwhile still has its key
            assertEquals("pixel", phone.membership()?.name)
            assertEquals(Hold.Waits, Controller.hold(joined.membership, j.fingerprint))
            // the same name with another key is not this phone's
            assertEquals(Hold.Other, Controller.hold(joined.membership, "AAAA-AAAA-AAAA-AAAA"))
            assertEquals(Problem.JoinWaits, problem { Controller.login(joined.membership, j.key) })
            assertEquals(j.fingerprint, assertThrows(KiwiException::class.java) { Controller.login(joined.membership, j.key) }.detail)

            val asks = Joins.waiting(admin)!!
            assertEquals(listOf("pixel"), asks.map { it.name })
            assertEquals(j.fingerprint, asks.single().fingerprint)
            assertEquals("inv1", asks.single().invite)
            // another key under that name is not the one that was compared
            assertEquals(Problem.Refused, problem { Joins.answer(admin, "pixel", allow = true, fingerprint = "AAAA-AAAA-AAAA-AAAA") })
            assertEquals(Hold.Waits, Controller.hold(joined.membership, j.fingerprint))
            Joins.answer(admin, "pixel", allow = true, fingerprint = j.fingerprint)
            assertEquals(Hold.Allowed, Controller.hold(joined.membership, j.fingerprint))
            Controller.login(joined.membership, j.key)
            assertEquals(emptyList<JoinWait>(), Joins.waiting(admin))
        }
    }

    @Test
    fun `refused, or nobody answered, the phone is told so`() {
        FakeControlNode().use { node ->
            val (first, firstKey) = Phone(File(folder.root, "first.json"), FakeVault()).join(node.newInvite(), "first")
            val admin = Controller.login(first, firstKey)
            node.holdJoins = true
            val phone = Phone(File(folder.root, "new.json"), FakeVault())
            val j = phone.prepareJoin(node.newInvite(), "pixel")
            val joined = phone.finishAsked(j)
            Joins.answer(admin, "pixel", allow = false, fingerprint = j.fingerprint)
            assertEquals(Hold.Refused, Controller.hold(joined.membership, j.fingerprint))
            // Kiwi closed meanwhile: its next login says the same, not only "refused"
            assertEquals(Problem.JoinRefused, problem { Controller.login(joined.membership, j.key) })
            // fifteen minutes over: the control node knows no such name
            assertEquals(Hold.Gone, Controller.hold(joined.membership.copy(name = "nobody"), j.fingerprint))
            // what is answered once is not there to answer again
            assertEquals(Problem.Refused, problem { Joins.answer(admin, "pixel", allow = true, fingerprint = j.fingerprint) })
            assertEquals(Problem.BadName, problem { Joins.answer(admin, "../store", allow = true, fingerprint = j.fingerprint) })
        }
    }

    @Test
    fun `a control node that names another key is not taken at its word`() {
        FakeControlNode().use { node ->
            node.holdJoins = true
            node.otherFingerprint = true
            val phone = Phone(File(folder.root, "new.json"), FakeVault())
            assertEquals(Problem.OtherKey, problem { phone.join(node.newInvite(), "pixel") })
            assertNull(phone.membership())
        }
    }

    @Test
    fun `a join whose answer got lost is found waiting by its own fingerprint`() {
        FakeControlNode().use { node ->
            node.holdJoins = true
            node.joinAnswerLost = true
            val phone = Phone(File(folder.root, "new.json"), FakeVault())
            val j = phone.prepareJoin(node.newInvite(), "pixel")
            val joined = phone.finishAsked(j)
            assertTrue(joined.waits)
            assertEquals("pixel", joined.membership.name)
        }
    }

    @Test
    fun `an older control node holds no join`() {
        FakeControlNode(old = true).use { node ->
            val (me, key) = Phone(File(folder.root, "first.json"), FakeVault()).join(node.newInvite(), "first")
            assertNull(Joins.waiting(Controller.login(me, key)))
        }
    }

    @Test
    fun `the watch's look names those that wait, and what does not look right is left out`() {
        val json = kotlinx.serialization.json.Json.parseToJsonElement(
            """{"joining": [{"name": "pixel", "fingerprint": "Z57F-NARR-GFIG-QW7R", "since": 1766400000},
                {"name": "Bad Name", "fingerprint": "Z57F-NARR-GFIG-QW7R"}, {"name": "x", "fingerprint": "nope"}]}""",
        ) as kotlinx.serialization.json.JsonObject
        assertEquals(listOf(JoinWait("pixel", "Z57F-NARR-GFIG-QW7R", "", 1766400000L, "", false)), Joins.of(json, "joining"))
    }
}
