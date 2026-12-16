package org.littlebreak.app

import java.util.Locale

internal enum class TimerKind(val label: String) {
    POMODORO("番茄钟"), STOPWATCH("正计时"), COUNTDOWN("倒计时")
}

internal data class TimerConfig(
    val kind: TimerKind,
    val name: String = kind.label,
    val seconds: Int = if (kind == TimerKind.POMODORO) 1500 else 300,
    val rest: Int = 300,
    val rounds: Int = 4
) {
    init {
        require(name.isNotBlank())
        require(seconds in 1..359999 && rest in 1..10800 && rounds in 1..12)
    }
}

// Time is measured against elapsedRealtime, including sleep. Only transitions are saved.
internal data class Timer(
    val id: String,
    val config: TimerConfig,
    val accumulated: Long = 0,
    val started: Long? = null
) {
    val kind get() = config.kind
    private val focusMs get() = config.seconds * 1000L
    private val cycleMs get() = focusMs + config.rest * 1000L
    private val total get() = when (kind) {
        TimerKind.POMODORO -> (config.rounds - 1) * cycleMs + focusMs
        TimerKind.COUNTDOWN -> focusMs
        TimerKind.STOPWATCH -> Long.MAX_VALUE
    }
    val running get() = started != null
    val finished get() = accumulated >= total

    fun elapsed(now: Long) = (accumulated + (started?.let { (now - it).coerceAtLeast(0) } ?: 0))
        .coerceAtMost(total)

    fun toggle(now: Long) = when {
        running -> copy(accumulated = elapsed(now), started = null)
        finished -> reset().copy(started = now)
        else -> copy(started = now)
    }

    fun reset() = Timer(id, config)
    fun edit(next: TimerConfig) =
        if (config.copy(name = next.name) == next) copy(config = next) else Timer(id, next)

    // A late wakeup produces only the current phase, never a burst of stale alerts.
    fun advance(checkedAt: Long, now: Long, alert: (String) -> Unit): Timer {
        val due = read(checkedAt).deadline ?: return this
        if (due > now) return this
        val current = read(now)
        current.notice?.let(alert)
        return if (current.deadline == null) toggle(now) else this
    }

    // Recalculate from the original start so late callbacks never stretch a phase.
    fun read(now: Long): Reading {
        val ms = elapsed(now)
        if (ms >= total) return Reading(0, "已完成", 1f, null,
            if (kind == TimerKind.POMODORO) "已完成全部 ${config.rounds} 轮专注" else "倒计时结束")
        if (kind == TimerKind.STOPWATCH) {
            val state = when {
                running -> "计时中"
                ms > 0 -> "已暂停"
                else -> "未开始"
            }
            return Reading(ms / 1000, state, null, null, null)
        }
        val tomato = kind == TimerKind.POMODORO
        val round = if (tomato) (ms / cycleMs).toInt() else 0
        val position = ms - round * cycleMs
        val resting = tomato && position >= focusMs
        val length = if (resting) cycleMs - focusMs else focusMs
        val remaining = (if (resting) cycleMs else focusMs) - position
        val state = when {
            !running && ms > 0 -> "已暂停"
            tomato -> if (resting) "休息" else "专注"
            running -> "倒计时中"
            else -> "未开始"
        }
        val label = if (tomato) {
            val phase = if (!running && ms > 0) (if (resting) "休息" else "专注") else ""
            "$phase$state · 第 ${round + 1}/${config.rounds} 轮"
        } else state
        return Reading((remaining + 999) / 1000, label, 1f - remaining.toFloat() / length,
            if (running) now + remaining else null,
            if (tomato && ms >= focusMs) {
                if (resting) "第 ${round + 1} 轮专注结束，休息 ${config.rest / 60} 分钟"
                else "休息结束，开始第 ${round + 1} 轮专注"
            } else null)
    }
}

internal data class Reading(
    val seconds: Long, val status: String, val progress: Float?, val deadline: Long?, val notice: String?
) {
    fun formatted(alwaysHours: Boolean): String {
        val minutes = String.format(Locale.ROOT, "%02d:%02d", seconds / 60 % 60, seconds % 60)
        return if (alwaysHours || seconds >= 3600) {
            String.format(Locale.ROOT, "%02d:", seconds / 3600) + minutes
        } else minutes
    }
}


internal fun TimerConfig.distinctName(others: List<Timer>, exceptId: String? = null): TimerConfig {
    val taken = others.filterNot { it.id == exceptId }.map { it.config.name }.toHashSet()
    if (name !in taken) return this
    var index = 2
    while (true) {
        val suffix = " $index"
        val candidate = name.take(24 - suffix.length).trimEnd() + suffix
        if (candidate !in taken) return copy(name = candidate)
        index++
    }
}
