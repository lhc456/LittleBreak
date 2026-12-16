package org.littlebreak.app

/**
 * Local calendar days control the day off. All durations use elapsedRealtime.
 * No midnight alarm: only a new unlocked session can end a day off.
 */
internal class ReminderCycle(
    interval: Long,
    mutedOn: Long? = null
) {
    private var timer = BreakTimer(interval)
    var mutedDay = mutedOn
        private set
    var bannerUntil: Long? = null
        private set

    val dueAt get() = if (bannerUntil == null && mutedDay == null) timer.dueAt else null
    val nextEvent get() = bannerUntil ?: dueAt

    fun changeInterval(interval: Long) {
        if (timer.interval != interval) reset(interval)
    }

    fun mute(day: Long) {
        mutedDay = day
        reset()
    }

    fun unmute() {
        if (mutedDay == null) return
        mutedDay = null
        reset()
    }

    fun acknowledge() {
        if (bannerUntil != null) reset()
    }

    private fun reset(interval: Long = timer.interval) {
        bannerUntil = null
        timer = BreakTimer(interval)
    }

    fun update(now: Long, day: Long, unlocked: Boolean, unlockEvent: Boolean = false) {
        val muted = mutedDay
        if (muted != null) {
            if (!unlocked || !unlockEvent || day <= muted) return
            unmute()
        }
        if (!unlocked) {
            acknowledge()
            timer.pause(now)
            return
        }
        val end = bannerUntil
        if (end != null) {
            if (now < end) return
            acknowledge()
        }
        timer.resume(now)
        if (timer.takeReminder(now)) bannerUntil = now + BANNER_MS
    }

    companion object { const val BANNER_MS = 6_000L }
}
