package org.littlebreak.app

internal enum class AlertKind(val label: String) {
    SCREEN("用屏提醒"), POMODORO("番茄钟"), COUNTDOWN("倒计时"), HABIT("习惯计划");

    fun defaults() = when (this) {
        SCREEN -> AlertProfile(sound = false)
        POMODORO -> AlertProfile(tone = "breeze", seconds = 5)
        COUNTDOWN -> AlertProfile(tone = "morning", seconds = -1)
        HABIT -> AlertProfile(overlay = false, snooze = 5)
    }
}

internal data class AlertProfile(
    val vibrate: Boolean = true, val sound: Boolean = true,
    val tone: String = "dew", val fileName: String = "",
    val seconds: Int = 0, val overlay: Boolean = true, val snooze: Int = 0
) : java.io.Serializable {
    // Single playback may be longer than the default screen card (e.g. a local song).
    val screenCardMs get() = if (sound && seconds == 0) Long.MAX_VALUE else cardMs
    val manual get() = sound && seconds == -1
    val cardMs get() = if (manual) Long.MAX_VALUE else
        maxOf(ReminderCycle.BANNER_MS, if (sound) seconds * 1000L else 0L)
}

internal val lengths = linkedMapOf(0 to "一次", 5 to "5 秒", 10 to "10 秒", 30 to "30 秒", -1 to "手动停止")
internal val delays = linkedMapOf(0 to "关闭", 5 to "5 分钟", 10 to "10 分钟", 15 to "15 分钟")
