package org.littlebreak.app

/** Pure state transitions. All timestamps are monotonic elapsed milliseconds. */
internal class BreakTimer(val interval: Long) {
    init { require(interval > 0) }

    private var left = interval
    private var lockedAt: Long? = null
    var dueAt: Long? = null
        private set

    fun resume(now: Long) {
        if (dueAt != null) return
        val paused = lockedAt
        if (paused != null && now - paused >= RESET_MS) left = interval
        dueAt = now + left
        lockedAt = null
    }

    fun pause(now: Long) {
        val due = dueAt ?: return
        left = (due - now).coerceAtLeast(0)
        lockedAt = now
        dueAt = null
    }

    /** Delayed callbacks must not generate a backlog of alerts. */
    fun takeReminder(now: Long): Boolean {
        val deadline = dueAt ?: return false
        if (now < deadline) return false
        dueAt = now + interval
        return true
    }

    companion object { const val RESET_MS = 120_000L }
}
