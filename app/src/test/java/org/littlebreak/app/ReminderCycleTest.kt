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

    @Test fun screenOffDiscardsProgressUntilActuallyUnlocked() {
        cycle.update(0, 10, true)
        cycle.update(59_999, 10, false)
        assertNull(cycle.nextEvent)
        cycle.update(60_000, 10, false, true, screenOn = true)
        assertNull(cycle.nextEvent)
        cycle.update(65_000, 10, true, true)
        cycle.update(66_000, 10, true, true)
        cycle.update(67_000, 10, true)
        assertEquals(125_000L, cycle.nextEvent)
    }

    @Test fun missedOffDoesNotFireOverdueReminderOnWake() {
        cycle.update(0, 10, true)
        cycle.update(400_000, 10, true, true, screenOn = true)
        assertNull(cycle.bannerUntil)
        assertEquals(460_000L, cycle.nextEvent)
        cycle.mute(10)
        cycle.update(500_000, 10, true, true, screenOn = true)
        assertNull(cycle.nextEvent)
    }

    @Test fun timezoneMoveBackDoesNotEndMuteEarly() {
        cycle.mute(10)
        cycle.update(60_000, 9, true, true)
        assertNull(cycle.nextEvent)
    }

    @Test fun resumeAfterUnreportedSleepDropsOverdueDeadlineAndRepeats() {
        cycle.update(1_000, 10, true, totalSleepMs = 200)
        cycle.update(301_000, 10, true, totalSleepMs = 270_200)
        assertNull(cycle.bannerUntil)
        assertEquals(361_000L, cycle.dueAt)
        cycle.update(361_000, 10, true, totalSleepMs = 270_200)
        assertEquals(367_000L, cycle.bannerUntil)
        cycle.update(367_000, 10, true, totalSleepMs = 270_200)
        assertEquals(427_000L, cycle.dueAt)
        cycle.update(427_000, 10, true, totalSleepMs = 270_200)
        assertEquals(433_000L, cycle.bannerUntil)
    }

    @Test fun resumeBeforeDeadlineAfterDeepSleepAlsoStartsFresh() {
        cycle.update(1_000, 10, true, totalSleepMs = 500)
        cycle.update(40_000, 10, true, totalSleepMs = 25_500)
        assertEquals(100_000L, cycle.dueAt)
        cycle.update(41_000, 10, true, totalSleepMs = 25_501)
        assertEquals(100_000L, cycle.dueAt)
    }

    @Test fun foregroundCheckAndServiceDeadlineOnlyAdvanceOnce() {
        cycle.update(0, 10, true)
        cycle.update(59_900, 10, true)
        assertEquals(60_000L, cycle.dueAt)
        cycle.update(60_250, 10, true)
        cycle.update(60_251, 10, true)
        assertEquals(66_250L, cycle.bannerUntil)
        cycle.update(66_500, 10, true)
        cycle.update(66_501, 10, true)
        assertEquals(126_500L, cycle.dueAt)
    }

    @Test fun deepSleepNeverCancelsTodayOrStartsWhileLocked() {
        cycle.update(0, 10, true)
        cycle.mute(10)
        cycle.update(120_000, 10, true, totalSleepMs = 110_000)
        assertEquals(10L, cycle.mutedDay)
        cycle.update(240_000, 11, false, true, totalSleepMs = 220_000)
        assertNull(cycle.nextEvent)
        cycle.update(241_000, 11, true, true, totalSleepMs = 220_000)
        assertEquals(301_000L, cycle.dueAt)
    }

    @Test fun screenOffOnHomeAcrossSeveralIntervalsWaitsForUnlock() {
        cycle.update(0, 10, true)
        cycle.update(14_000, 10, false)
        cycle.update(200_000, 10, false, true, screenOn = true)
        cycle.update(201_000, 10, false, true)
        assertNull(cycle.nextEvent)
        cycle.update(205_000, 10, true, true)
        assertEquals(265_000L, cycle.dueAt)
        assertNull(cycle.bannerUntil)
    }
}
