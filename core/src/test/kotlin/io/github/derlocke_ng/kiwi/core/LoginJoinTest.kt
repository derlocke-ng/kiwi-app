package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** A phone that joins by its person's login: what is asked, and what each answer means. */
class LoginJoinTest {
    private fun fleet(node: FakeControlNode) = Fleet(node.url, node.ca.pem, "store")

    private fun problem(what: () -> Unit): KiwiException = assertThrows(KiwiException::class.java) { what() }

    @Test
    fun `the login alone brings the phone in`() {
        FakeControlNode().use { node ->
            node.loginJoins = true
            val key = AgeKey.new()
            val asked = LoginJoin.ask(fleet(node), "pixel", key)
            assertEquals("${node.url}/join/0123456789abcdef-pixel", asked.page)
            assertEquals(Fingerprint.of(key.public), asked.fingerprint)
            assertEquals(LoginJoin.Stands(LoginJoin.State.Login, until = 1798506327), LoginJoin.look(asked))
            node.loginJoinIn()
            assertEquals(LoginJoin.State.In, LoginJoin.look(asked)!!.state)
            Controller.login(asked.membership, key)
        }
    }

    @Test
    fun `who can say yes is told apart from another admin and the recovery key`() {
        FakeControlNode().use { node ->
            node.loginJoins = true
            val asked = LoginJoin.ask(fleet(node), "pixel", AgeKey.new())
            node.loginJoinStands = """{"state": "yes", "by": ["pixel-8", "thinkpad", "admin", "recovery"], "until": 5}"""
            assertEquals(LoginJoin.Stands(LoginJoin.State.Yes, listOf("pixel-8", "thinkpad"), admin = true, recovery = true, until = 5), LoginJoin.look(asked))
            node.loginJoinStands = """{"state": "yes", "by": ["admin"], "reason": "new-factor"}"""
            assertEquals(true, LoginJoin.look(asked)!!.let { it.newFactor && it.admin && it.reason == null })
            node.loginJoinStands = """{"state": "yes", "by": ["admin"]}"""
            assertEquals(false, LoginJoin.look(asked)!!.newFactor)
            assertEquals(LoginJoin.Stands(LoginJoin.State.Yes, admin = true), LoginJoin.look(asked))
        }
    }

    @Test
    fun `each end is known by its word`() {
        FakeControlNode().use { node ->
            node.loginJoins = true
            val asked = LoginJoin.ask(fleet(node), "pixel", AgeKey.new())
            for ((said, stands) in listOf(
                """{"state": "closed"}""" to LoginJoin.Stands(LoginJoin.State.Closed),
                """{"state": "refused", "reason": "no-role"}""" to LoginJoin.Stands(LoginJoin.State.Refused, reason = LoginJoin.Reason.NoRole),
                """{"state": "refused", "reason": "account-blocked"}""" to LoginJoin.Stands(LoginJoin.State.Refused, reason = LoginJoin.Reason.Blocked),
                """{"state": "over"}""" to LoginJoin.Stands(LoginJoin.State.Over),
                // a word of a newer one: it waits, and nothing is made up
                """{"state": "something-new"}""" to LoginJoin.Stands(LoginJoin.State.Login),
            )) {
                node.loginJoinStands = said
                assertEquals(said, stands, LoginJoin.look(asked))
            }
            node.hellosTurnedAway = 1
            assertEquals(null, LoginJoin.look(asked))
            node.held.clear()
            assertEquals(LoginJoin.State.Over, LoginJoin.look(asked)!!.state)
        }
    }

    @Test
    fun `the recovery key is a yes, and a wrong one is said in the control node's words`() {
        FakeControlNode().use { node ->
            node.loginJoins = true
            val key = AgeKey.new()
            val asked = LoginJoin.ask(fleet(node), "pixel", key)
            node.loginJoinStands = """{"state": "closed"}"""
            assertEquals("that is not this network's recovery key", problem { LoginJoin.recovery(asked, "AGE-SECRET-KEY-1NOPE") }.detail)
            LoginJoin.recovery(asked, " age-secret-key-1test key ")
            assertEquals(LoginJoin.State.Login, LoginJoin.look(asked)!!.state)
            assertFalse(LoginJoin.cancel(asked, key))
            assertTrue(node.held.isEmpty())
        }
    }

    @Test
    fun `one request too many is said in the control node's words, and one of before can be ended`() {
        FakeControlNode().use { node ->
            node.loginJoins = true
            node.loginJoinOne = true
            val before = LoginJoin.ask(fleet(node), "pixel", AgeKey.new())
            val refused = problem { LoginJoin.ask(fleet(node), "pixel", AgeKey.new()) }
            assertEquals(Problem.Refused to "Three requests from here wait already. Cancel one, or try again in 15 minutes.", refused.problem to refused.words)
            LoginJoin.giveUp(fleet(node), before.id)
            LoginJoin.ask(fleet(node), "pixel", AgeKey.new())
            LoginJoin.giveUp(fleet(node), "../../store/close?")
            assertFalse(node.requests.any { "close" in it })
        }
    }

    @Test
    fun `a cancel after the phone was let in does not undo it, and is known`() {
        FakeControlNode().use { node ->
            node.loginJoins = true
            val key = AgeKey.new()
            val asked = LoginJoin.ask(fleet(node), "pixel", key)
            node.loginJoinIn()
            assertTrue(LoginJoin.cancel(asked, key))
            // another device of that name is not this phone
            assertFalse(LoginJoin.cancel(asked, AgeKey.new()))
        }
    }

    @Test
    fun `logging in on another device is asked for, and ends as the others do`() {
        FakeControlNode().use { node ->
            node.loginJoins = true
            val asked = LoginJoin.ask(fleet(node), "pixel", AgeKey.new())
            LoginJoin.elsewhere(asked)
            assertEquals(LoginJoin.State.Elsewhere, LoginJoin.look(asked)!!.state)
            node.loginJoinIn()
            assertEquals(LoginJoin.State.In, LoginJoin.look(asked)!!.state)
            // ended meanwhile: said, not waited for in vain
            node.loginJoinId = ""
            assertThrows(KiwiException::class.java) { LoginJoin.elsewhere(asked) }
        }
    }

    @Test
    fun `a taken name gives another one, and says whose the taken one is`() {
        FakeControlNode().use { node ->
            node.loginJoins = true
            val asked = LoginJoin.ask(fleet(node), "pixel", AgeKey.new())
            node.loginJoinStands = """{"state": "yes", "by": ["admin"], "name": "pixel-2", "yours": {"name": "pixel", "last": 1798540000}}"""
            assertEquals(LoginJoin.Stands(LoginJoin.State.Yes, admin = true, name = "pixel-2", yours = LoginJoin.Yours("pixel", 1798540000)), LoginJoin.look(asked))
            node.loginJoinStands = """{"state": "yes", "by": ["admin"], "name": "pixel", "yours": null}"""
            assertEquals(LoginJoin.Stands(LoginJoin.State.Yes, admin = true, name = "pixel"), LoginJoin.look(asked))
            node.loginJoinInAs("pixel-2", "pixel")
            assertEquals(LoginJoin.Stands(LoginJoin.State.In, name = "pixel-2", yours = LoginJoin.Yours("pixel", 1798540000)), LoginJoin.look(asked))
        }
    }

    @Test
    fun `an older control node is no refusal, and another key is not taken`() {
        FakeControlNode().use { node ->
            assertEquals(Problem.OldControlNode, problem { LoginJoin.ask(fleet(node), "pixel", AgeKey.new()) }.problem)
            node.loginJoins = true
            val asked = LoginJoin.ask(fleet(node), "pixel", AgeKey.new())
            // somebody else's request under the same name by now
            node.held["pixel"] = AgeKey.new().public
            assertEquals(Problem.OtherKey, problem { LoginJoin.look(asked) }.problem)
            assertFalse(asked.id in asked.toString())
        }
    }
}
