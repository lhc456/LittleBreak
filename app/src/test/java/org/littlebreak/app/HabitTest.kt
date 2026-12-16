package org.littlebreak.app

import java.time.LocalDate
import java.time.ZonedDateTime
import org.junit.Assert.*
import org.junit.Test

class HabitTest {
    private val wed = LocalDate.of(2026, 12, 16)
    private val now = ZonedDateTime.parse("2026-12-16T16:00:00+08:00[Asia/Shanghai]")
    private val daily = Habit("read", "阅读", HabitIcon.BOOK, minutes = 30, reminder = 16 * 60 + 30)
    private val weekly = Habit("run", "运动", perWeek = 2, minutes = 45, reminder = 19 * 60,
        weekdays = (1 shl 2) or (1 shl 5)) // Wednesday and Saturday

    @Test fun checkHidesUntilTomorrowAndNeverDuplicates() {
        val checked = daily.check(wed).check(wed)
        assertFalse(checked.pending(wed))
        assertTrue(checked.pending(wed.plusDays(1)))
        assertEquals(mapOf(wed to 30), checked.history)
        assertEquals(daily, checked.undo(wed))
    }

    @Test fun flexibleWeeklyLimitAndMondayRollover() {
        val once = weekly.check(wed)
        assertFalse(once.pending(wed))
        assertFalse(once.remindsOn(wed.plusDays(1)))
        assertTrue(once.pending(wed.plusDays(1)))
        val complete = once.check(wed.plusDays(1))
        assertFalse(complete.pending(wed.plusDays(4)))
        assertEquals(complete, complete.check(wed.plusDays(3)))
        assertTrue(complete.pending(wed.plusDays(5)))
        assertEquals(2, complete.weekCount(wed))
        assertEquals(0, complete.weekCount(wed.plusDays(5)))
    }

    @Test fun weeklyUndoReopensOnePlace() {
        val checked = weekly.check(wed.minusDays(1)).check(wed)
        assertFalse(checked.pending(wed.plusDays(1)))
        assertTrue(checked.undo(wed).pending(wed))
    }

    @Test fun newDurationDoesNotRewriteHistory() {
        val changed = daily.check(wed).copy(minutes = 60, title = "晚读").check(wed.plusDays(1))
        assertEquals(90, changed.history.values.sum())
        assertEquals(30, changed.history[wed])
    }

    @Test fun completedOrDisabledHabitsDoNotRemindToday() {
        assertEquals(now.plusMinutes(30), daily.nextReminder(now))
        assertEquals(now.plusDays(1).plusMinutes(30), daily.check(wed).nextReminder(now))
        assertNull(daily.copy(reminder = null).nextReminder(now))
        assertNull(daily.copy(archived = true).nextReminder(now))
        assertFalse(weekly.copy(archived = true).pending(wed))
    }

    @Test fun scheduleUsesSelectedDaysAndDoesNotRepeatAtDeadline() {
        assertEquals(now.plusHours(3), weekly.nextReminder(now))
        assertEquals(now.plusDays(3).plusHours(3), weekly.nextReminder(now.plusHours(3)))
        assertEquals(now.plusDays(3).plusHours(3), weekly.check(wed).nextReminder(now))
        assertEquals(now.plusDays(7).plusHours(3), weekly.check(wed.minusDays(1)).check(wed).nextReminder(now))
    }

    @Test fun weeklyGoalCanSkipToNextSunday() {
        val monday = now.minusDays(2)
        val h = weekly.copy(perWeek = 1, weekdays = 64).check(wed.monday())
        assertEquals(monday.plusDays(13).plusHours(3), h.nextReminder(monday))
    }

    @Test fun midnightAndYearBoundaryFollowLocalCalendar() {
        val end = LocalDate.of(2026, 12, 31)
        assertEquals(end.monday(), end.plusDays(1).monday())
        val h = weekly.check(end).check(end.plusDays(1))
        assertFalse(h.pending(end.plusDays(3)))
        assertTrue(h.pending(end.plusDays(4)))
        assertEquals(now.plusDays(1).withHour(0), daily.copy(reminder = 0).nextReminder(now))
    }

    @Test fun forwardClockChangeDoesNotSkipDay() {
        val before = ZonedDateTime.parse("2026-03-08T01:00:00-05:00[America/New_York]")
        val slot = daily.copy(reminder = 150).nextReminder(before)!!
        assertEquals(3, slot.hour)
        assertEquals(30, slot.minute)
        assertEquals(before.toLocalDate(), slot.toLocalDate())
    }

    @Test fun independentHabitsAndUntimedCheckIns() {
        val untimed = daily.copy(id = "two", minutes = 0)
        assertEquals(0, untimed.check(wed).history[wed])
        assertTrue(daily.pending(wed))
        assertTrue(weekly.pending(wed))
    }

    @Test(expected = IllegalArgumentException::class)
    fun unreachableWeeklyQuotaRejected() { weekly.copy(perWeek = 8) }

    @Test(expected = IllegalArgumentException::class)
    fun invalidReminderRejected() { daily.copy(reminder = 1440) }
}
