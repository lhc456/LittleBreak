package org.littlebreak.app

import org.junit.Assert.*
import org.junit.Test

class ReminderCycleTest {
    private val cycle = ReminderCycle(60_000L)
    private fun reachFirstBanner() {
        cycle.update(0, 10, true)
        cycle.update(60_000, 10, true)
        assertEquals(66_000L, cycle.nextEvent)
        assertNull(cycle.dueAt)
    }

    @Test fun acknowledgementStartsFreshIntervalAtTap() {
        reachFirstBanner()
        cycle.acknowledge()
        cycle.update(61_100, 10, true)
        assertNull(cycle.bannerUntil)
        assertEquals(121_100L, cycle.dueAt)
        cycle.acknowledge()
        assertEquals(121_100L, cycle.dueAt)
    }

    @Test fun unattendedBannerExpiresAndTimerRepeats() {
        reachFirstBanner()
        cycle.update(65_999, 10, true)
        assertEquals(66_000L, cycle.bannerUntil)
        cycle.update(66_000, 10, true)
        assertNull(cycle.bannerUntil)
        assertEquals(126_000L, cycle.dueAt)
        cycle.update(126_000, 10, true)
        assertEquals(132_000L, cycle.bannerUntil)
    }

    @Test fun muteCancelsAlertAndWaitsForNextDayUnlock() {
        reachFirstBanner()
        cycle.mute(10)
        cycle.acknowledge()
        cycle.update(70_000, 10, true, true)
        assertNull(cycle.nextEvent)
        cycle.update(80_000, 11, true)
        assertNull(cycle.nextEvent)
        cycle.update(90_000, 11, false, true)
        assertNull(cycle.nextEvent)
        cycle.update(100_000, 11, true, true)
        assertNull(cycle.mutedDay)
        assertEquals(160_000L, cycle.dueAt)
    }

    @Test fun restoreAcrossDaysAndStartAtUnlock() {
        val restored = ReminderCycle(60_000, 10)
        restored.update(1, 10, true, true)
        assertNull(restored.nextEvent)
        restored.update(20, 13, true, true)
        assertEquals(60_020L, restored.dueAt)
    }

    @Test fun changingIntervalDuringDayOffCannotReenableReminder() {
        cycle.mute(10)
        cycle.changeInterval(90_000)
        cycle.update(1, 10, true)
        assertNull(cycle.nextEvent)
        cycle.unmute()
        cycle.update(20, 10, true)
        assertEquals(90_020L, cycle.dueAt)
    }

    @Test fun screenOffClosesBannerAndWaitsForUnlock() {
        reachFirstBanner()
        cycle.update(60_001, 10, false)
        assertNull(cycle.nextEvent)
        cycle.update(60_101, 10, true, true)
        assertEquals(120_101L, cycle.dueAt)
    }

    @Test fun timezoneMoveBackDoesNotEndMuteEarly() {
        cycle.mute(10)
        cycle.update(60_000, 9, true, true)
        assertNull(cycle.nextEvent)
    }
}
