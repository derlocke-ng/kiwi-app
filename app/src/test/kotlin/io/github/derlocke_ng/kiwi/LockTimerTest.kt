package io.github.derlocke_ng.kiwi

import org.junit.Assert.assertTrue
import org.junit.Test

class LockTimerTest {
    /** However late Android lets each alarm come, Kiwi is asked by its time, and not over and over before it. */
    @Test
    fun theLastAlarmComesInTime() {
        for (late in listOf(0.0, 0.3, 0.75)) {
            var at = 0L
            var alarms = 0
            while (at < LockTimer.AFTER_MS) {
                at += (LockTimer.early(LockTimer.AFTER_MS - at) * (1 + late)).toLong()
                alarms++
            }
            assertTrue("late $late: $at", at <= LockTimer.AFTER_MS + 10_000)
            assertTrue("late $late: $alarms alarms", alarms <= 8)
        }
    }
}
