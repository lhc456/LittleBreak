package org.littlebreak.app

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.Locale

internal enum class HabitIcon(val label: String) {
    SPORT("运动"), BOOK("阅读"), WATER("喝水"), LEAF("成长"), MOON("睡眠"), HEART("关爱")
}

internal fun LocalDate.monday() = minusDays(dayOfWeek.value - 1L)
internal fun Int.clockText() = String.format(Locale.ROOT, "%02d:%02d", this / 60, this % 60)

internal data class Habit(
    val id: String,
    val title: String,
    val icon: HabitIcon = HabitIcon.SPORT,
    val color: Int = 0,
    val perWeek: Int = 0, // 0 means once every day, 1..7 means a flexible weekly quota.
    val minutes: Int = 0,
    val reminder: Int? = null,
    val weekdays: Int = 127,
    val archived: Boolean = false,
    // Local calendar days, with the agreed number of minutes at the time of check-in.
    val history: Map<LocalDate, Int> = emptyMap()
) {
    init {
        require(title.isNotBlank() && minutes in 0..1440 && perWeek in 0..7)
        require(weekdays in 1..127 && (reminder == null || reminder in 0..1439))
    }

    val frequency get() = if (perWeek == 0) "每天" else "每周 ${perWeek} 次"
    val plan get() = frequency + if (minutes == 0) "" else " · 每次 $minutes 分钟"

    fun weekCount(day: LocalDate): Int {
        val monday = day.monday()
        return (0L..6L).count { monday.plusDays(it) in history }
    }

    fun pending(day: LocalDate) = !archived && day !in history &&
        (perWeek == 0 || weekCount(day) < perWeek)

    fun check(day: LocalDate) = if (pending(day)) copy(history = history + (day to minutes)) else this
    fun undo(day: LocalDate) = copy(history = history - day)

    fun remindsOn(day: LocalDate) = reminder != null && pending(day) &&
        (perWeek == 0 || weekdays and (1 shl (day.dayOfWeek.value - 1)) != 0)

    fun nextReminder(now: ZonedDateTime): ZonedDateTime? {
        if (archived || reminder == null) return null
        val time = LocalTime.of(reminder / 60, reminder % 60)
        // A full quota this week may defer the next selected weekday into next weekend.
        for (offset in 0L..14L) {
            val day = now.toLocalDate().plusDays(offset)
            if (!remindsOn(day)) continue
            val slot = day.atTime(time).atZone(now.zone)
            if (slot.isAfter(now)) return slot
        }
        return null
    }
}
