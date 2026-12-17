package org.littlebreak.app

/** Pure state transitions. All timestamps are monotonic elapsed milliseconds. */
internal class BreakTimer(val interval: Long) {
    init { require(interval > 0) }

    var dueAt: Long? = null
        private set

    fun start(now: Long) {
        if (dueAt == null) dueAt = now + interval
    }

    fun stop() {
        dueAt = null
    }

    /** Delayed callbacks must not generate a backlog of alerts. */
    fun takeReminder(now: Long): Boolean {
        val deadline = dueAt ?: return false
        if (now < deadline) return false
        dueAt = now + interval
        return true
    }
}
