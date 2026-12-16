package org.littlebreak.app

import org.junit.Assert.*
import org.junit.Test

class BreakTimerTest {
    private val timer = BreakTimer(60_000)

    @Test fun waitsForExplicitStart() {
        assertNull(timer.dueAt)
        assertFalse(timer.takeReminder(90_000))
    }

    @Test fun repeatsAndNeverFiresEarly() {
        timer.resume(500)
        assertFalse(timer.takeReminder(60_499))
        assertTrue(timer.takeReminder(60_500))
        assertFalse(timer.takeReminder(60_500))
        assertTrue(timer.takeReminder(120_500))
    }

    @Test fun noAlertsWhileLocked() {
        timer.resume(0)
        timer.pause(4_000)
        assertNull(timer.dueAt)
        assertFalse(timer.takeReminder(200_000))
    }

    @Test fun shortLockPreservesRemainingTime() {
        timer.resume(10_000)
        timer.pause(30_000)
        timer.resume(149_999)
        assertEquals(189_999L, timer.dueAt)
    }

    @Test fun twoMinutesIsTheResetBoundary() {
        timer.resume(0)
        timer.pause(20_000)
        timer.resume(140_000)
        assertEquals(200_000L, timer.dueAt)
    }

    @Test fun duplicateSignalsDoNotShiftBoundaries() {
        timer.resume(0)
        timer.resume(2_000)
        assertEquals(60_000L, timer.dueAt)
        timer.pause(3_000)
        timer.pause(4_000)
        timer.resume(4_000)
        assertEquals(61_000L, timer.dueAt)
    }

    @Test fun lockAtDeadlineSuppressesAlertUntilUnlock() {
        timer.resume(0)
        timer.pause(60_000)
        assertFalse(timer.takeReminder(65_000))
        timer.resume(66_000)
        assertTrue(timer.takeReminder(66_000))
        assertFalse(timer.takeReminder(66_000))
    }

    @Test fun lateDeliveryNeverReplaysMissedIntervals() {
        timer.resume(1_000)
        assertTrue(timer.takeReminder(370_000))
        assertEquals(430_000L, timer.dueAt)
        assertFalse(timer.takeReminder(370_001))
    }

    @Test(expected = IllegalArgumentException::class)
    fun disallowsZeroInterval() { BreakTimer(0) }
}
