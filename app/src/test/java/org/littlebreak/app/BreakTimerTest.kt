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
        timer.start(500)
        assertFalse(timer.takeReminder(60_499))
        assertTrue(timer.takeReminder(60_500))
        assertFalse(timer.takeReminder(60_500))
        assertTrue(timer.takeReminder(120_500))
    }

    @Test fun noAlertsWhileLocked() {
        timer.start(0)
        timer.stop()
        assertNull(timer.dueAt)
        assertFalse(timer.takeReminder(200_000))
    }

    @Test fun evenAnImmediateUnlockStartsFresh() {
        timer.start(10_000)
        timer.stop()
        timer.start(30_001)
        assertEquals(90_001L, timer.dueAt)
    }

    @Test fun longLockStartsFresh() {
        timer.start(0)
        timer.stop()
        timer.start(140_000)
        assertEquals(200_000L, timer.dueAt)
    }

    @Test fun duplicateSignalsDoNotShiftBoundaries() {
        timer.start(0)
        timer.start(2_000)
        assertEquals(60_000L, timer.dueAt)
        timer.stop()
        timer.stop()
        timer.start(4_000)
        assertEquals(64_000L, timer.dueAt)
    }

    @Test fun lockAtDeadlineDiscardsPendingAlert() {
        timer.start(0)
        timer.stop()
        assertFalse(timer.takeReminder(65_000))
        timer.start(66_000)
        assertFalse(timer.takeReminder(66_000))
        assertTrue(timer.takeReminder(126_000))
    }

    @Test fun lateDeliveryNeverReplaysMissedIntervals() {
        timer.start(1_000)
        assertTrue(timer.takeReminder(370_000))
        assertEquals(430_000L, timer.dueAt)
        assertFalse(timer.takeReminder(370_001))
    }

    @Test(expected = IllegalArgumentException::class)
    fun disallowsZeroInterval() { BreakTimer(0) }
}
