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

    // elapsedRealtime includes deep sleep, Handler's uptime clock does not.
    // Compare the offset, not wall time or how long the app was in the background.
    private var previousSleep: Long? = null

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

    fun update(now: Long, day: Long, unlocked: Boolean, unlockEvent: Boolean = false,
               screenOn: Boolean = false, totalSleepMs: Long = 0L) {
        // SCREEN_ON also invalidates stale state when SCREEN_OFF was missed.
        val suspended = previousSleep?.let { totalSleepMs - it >= SLEEP_GAP_MS } == true
        previousSleep = totalSleepMs
        if (screenOn || suspended) reset()
        val muted = mutedDay
        if (muted != null) {
            if (!unlocked || (!unlockEvent && !suspended) || day <= muted) return
            unmute()
        }
        if (!unlocked) {
            acknowledge()
            timer.stop()
            return
        }
        val end = bannerUntil
        if (end != null) {
            if (now < end) return
            acknowledge()
        }
        timer.start(now)
        if (timer.takeReminder(now)) bannerUntil = now + BANNER_MS
    }

    companion object {
        const val BANNER_MS = 6_000L
        // Tolerance only for fallback clock sampling. Actual screen-off always resets.
        const val SLEEP_GAP_MS = 1_000L
    }
}
