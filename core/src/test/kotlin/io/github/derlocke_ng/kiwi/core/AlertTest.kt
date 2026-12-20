package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** kiwi-server 2.412's own form of what a closed Kiwi is told. */
class AlertTest {
    private val crumble = Alert("machine:crumble", "crumble does not answer", 1766216672L, true)
    private val restart = Alert("restart:1766216672", "damson restarted, and nobody had asked for it", 1766216672L, false)

    @Test
    fun `emergencies and what is odd come with the look, and an older one says neither`() {
        FakeControlNode().use { node ->
            val invite = Invite.parse(node.newInvite())
            val key = AgeKey.new()
            val me = Controller.join(invite, Controller.fleetOf(invite), "phone", key)
            val watch = ControlApi(me.url, me.caPem, Watch.token(Controller.login(me, key))!!)
            assertNull(Watch.look(watch)!!.alerts)
            node.waiting = """{"waiting": [], "emergencies": [], "odd": []}"""
            assertEquals(emptyList<Alert>(), Watch.look(watch)!!.alerts)
            node.waiting = """{"waiting": [],
                "emergencies": [{"key": "machine:crumble", "text": "crumble does not answer", "since": 1766216672}],
                "odd": [{"key": "restart:1766216672", "text": "damson restarted, and nobody had asked for it", "at": 1766216672}, {"text": "no key"},
                        {"key": "x:1", "text": "two\nlines", "at": 5}]}"""
            assertEquals(listOf(crumble, restart, Alert("x:1", "two lines", 5, false)), Watch.look(watch)!!.alerts)
        }
    }

    @Test
    fun `each is told once, new words change it quietly, and one that comes again is told again`() {
        val first = AlertNews.of(listOf(crumble, restart), emptyMap())
        assertEquals(listOf(crumble, restart), first.tell)
        val same = AlertNews.of(listOf(crumble, restart), first.told)
        assertEquals(emptyList<Alert>(), same.tell + same.change)
        // a power cut: more machines come back, under the same key
        val more = restart.copy(text = "3 machines restarted at once, and nobody had asked for it: a power cut?")
        val changed = AlertNews.of(listOf(crumble, more), same.told)
        assertEquals(emptyList<Alert>(), changed.tell)
        assertEquals(listOf(more), changed.change)
        // taken by someone, then gone again later
        val over = AlertNews.of(listOf(more), changed.told)
        assertEquals(listOf(crumble.id), over.gone)
        assertEquals(listOf(crumble.copy(at = 1766300000L)), AlertNews.of(listOf(crumble.copy(at = 1766300000L), more), over.told).tell)
    }

    @Test
    fun `the first look ever tells the emergencies and not a day of odd things`() {
        val first = AlertNews.of(listOf(crumble, restart), null)
        assertEquals(listOf(crumble), first.tell)
        assertEquals(setOf(crumble.id, restart.id), first.told.keys)
    }
}
