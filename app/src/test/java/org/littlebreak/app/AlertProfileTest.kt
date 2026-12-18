package org.littlebreak.app

import org.junit.Assert.*
import org.junit.Test

class AlertProfileTest {
    @Test fun defaultsDistinguishAllFourKinds() {
        assertTrue(AlertKind.values().all { it.defaults().vibrate })
        assertEquals(AlertProfile(sound = false), AlertKind.SCREEN.defaults())
        assertEquals(AlertProfile(seconds = 5, tone = "breeze"), AlertKind.POMODORO.defaults())
        assertTrue(AlertKind.COUNTDOWN.defaults().manual)
        assertEquals(AlertProfile(snooze = 5, overlay = false), AlertKind.HABIT.defaults())
    }

    @Test fun disabledSoundNeverLeavesAnIndefiniteCard() {
        val silent = AlertKind.COUNTDOWN.defaults().copy(sound = false)
        assertFalse(silent.manual)
        assertEquals(6000L, silent.cardMs)
    }

    @Test fun longerSoundKeepsStopActionAvailable() {
        assertEquals(30000L, AlertProfile(seconds = 30).cardMs)
        assertEquals(6000L, AlertProfile(seconds = 5).cardMs)
        assertEquals(Long.MAX_VALUE, AlertKind.COUNTDOWN.defaults().cardMs)
    }

    @Test fun singleSoundWaitsForCompletionButSilentScreenStillExpires() {
        assertEquals(Long.MAX_VALUE, AlertProfile(seconds = 0).screenCardMs)
        assertEquals(6000L, AlertKind.SCREEN.defaults().screenCardMs)
        assertEquals(10000L, AlertProfile(seconds = 10).screenCardMs)
    }

    private fun ringing(): ReminderCycle = ReminderCycle(60000).also {
        it.update(0, 1, true)
        it.update(60000, 1, true, cardMs = Long.MAX_VALUE)
        it.update(300000, 1, true)
        assertNull(it.nextEvent)
        assertNotNull(it.bannerUntil)
    }

    @Test fun manualDismissRestartsNormalInterval() {
        val cycle = ringing()
        cycle.acknowledge()
        cycle.update(301000, 1, true)
        assertEquals(361000L, cycle.dueAt)
    }

    @Test fun snoozeOnlyChangesOneInterval() {
        val cycle = ringing()
        cycle.snooze(5)
        cycle.update(301000, 1, true)
        cycle.changeInterval(60000)
        assertEquals(601000L, cycle.dueAt)
        cycle.update(601000, 1, true)
        cycle.update(607000, 1, true)
        assertEquals(667000L, cycle.dueAt)
    }

    @Test fun lockClearsBothManualAndSnoozedScreenReminders() {
        for (delay in listOf(0, 5, 10, 15)) {
            val cycle = ringing()
            cycle.snooze(delay)
            cycle.update(301000, 1, true)
            cycle.update(302000, 1, false)
            cycle.update(303000, 1, true)
            assertNull(cycle.bannerUntil)
            assertEquals(363000L, cycle.dueAt)
        }
    }
}
