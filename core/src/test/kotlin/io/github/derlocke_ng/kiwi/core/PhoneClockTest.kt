package io.github.derlocke_ng.kiwi.core

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class PhoneClockTest {
    @Before
    @After
    fun fresh() = PhoneClock.forget()

    private fun ahead(minutes: Long) {
        PhoneClock.wall = { System.currentTimeMillis() + minutes * 60_000 + 10_000 }
    }

    @Test
    fun `a clock's difference is said as the control page says it`() {
        assertNull(ClockOff.of(0))
        assertEquals(ClockOff(true, 23, ClockOff.Span.Minutes), ClockOff.of(23 * 60 + 20))
        assertEquals(ClockOff(false, 6, ClockOff.Span.Minutes), ClockOff.of(-400))
        assertEquals(ClockOff(true, 119, ClockOff.Span.Minutes), ClockOff.of(7199))
        assertEquals(ClockOff(true, 3, ClockOff.Span.Hours), ClockOff.of(3 * 3600))
        assertEquals(ClockOff(true, 10, ClockOff.Span.Days), ClockOff.of(10 * 86400))
    }

    @Test
    fun `a network time from 1970 is none`() {
        PhoneClock.network = { 100L }
        assertNull(PhoneClock.off())
        PhoneClock.network = { System.currentTimeMillis() - 30 * 60_000L - 5_000 }
        assertEquals(ClockOff(true, 30, ClockOff.Span.Minutes), PhoneClock.off())
    }

    @Test
    fun `the phone's clock is measured by a checked answer`() {
        ahead(23)
        assertNull(PhoneClock.off())
        FakeControlNode().use { node ->
            val invite = Invite.parse(node.newInvite())
            val key = AgeKey.new()
            // asking for the network's CA checks nothing: its time is not taken
            val fleet = Controller.fleetOf(invite)
            assertNull(PhoneClock.off())
            Controller.login(Controller.join(invite, fleet, "phone", key), key)
            assertEquals(ClockOff(true, 23, ClockOff.Span.Minutes), PhoneClock.off())
            // set right since: nothing to say, without another answer
            ahead(0)
            assertNull(PhoneClock.off())
            ahead(-30)
            assertEquals(false, PhoneClock.off()!!.ahead)
        }
    }

    @Test
    fun `the web server's refusal at home has the time too`() {
        FakeControlNode().use { node ->
            val invite = Invite.parse(node.newInvite())
            val key = AgeKey.new()
            val me = Controller.join(invite, Controller.fleetOf(invite), "phone", key)
            PhoneClock.forget()
            ahead(23)
            node.vpnOnly = true
            runCatching { Controller.login(me, key) }
            assertNotNull(PhoneClock.off())
        }
    }

    @Test
    fun `the phone's own network time comes first, and time passes while it sleeps`() {
        ahead(0)
        var steady = 1_000L
        val before = PhoneClock.steady
        PhoneClock.steady = { steady }
        try {
            PhoneClock.heard(System.currentTimeMillis())
            assertNull(PhoneClock.off())
            // an hour later by both clocks: still right
            steady += 3_600_000
            ahead(60)
            assertNull(PhoneClock.off())
            PhoneClock.network = { System.currentTimeMillis() }
            assertEquals(ClockOff(true, 60, ClockOff.Span.Minutes), PhoneClock.off())
            // the control node's clock is the wrong one: the phone's is not blamed
            ahead(0)
            PhoneClock.heard(System.currentTimeMillis() - 7_200_000)
            assertNull(PhoneClock.off())
        } finally {
            PhoneClock.steady = before
        }
    }
}
