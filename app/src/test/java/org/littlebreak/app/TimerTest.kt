package org.littlebreak.app

import org.junit.Assert.*
import org.junit.Test

class TimerTest {
    private val pom = Timer("a", TimerConfig(TimerKind.POMODORO, seconds = 60, rest = 60, rounds = 3))
    private val up = Timer("b", TimerConfig(TimerKind.STOPWATCH))
    private val down = Timer("c", TimerConfig(TimerKind.COUNTDOWN, seconds = 10))

    @Test fun independentInstancesOfEveryKind() {
        val items = listOf(pom, up, down).flatMap { listOf(it.toggle(0), it.copy(id = it.id + "2").toggle(200)) }
        val changed = items.map { if (it.id == "a") it.toggle(500) else if (it.id == "b2") it.reset() else it }
        assertEquals(listOf(500L, 1800L, 2000L, 0L, 2000L, 1800L), changed.map { it.elapsed(2000) })
        assertEquals(10_000L, changed[4].read(2000).deadline)
        assertEquals(10_200L, changed[5].read(2000).deadline)
    }

    @Test fun duplicateNamesGetStableSuffixes() {
        val config = up.config
        assertEquals("正计时 2", config.distinctName(listOf(up)).name)
        assertEquals("正计时 3", config.distinctName(listOf(up, up.copy(config = config.copy(name = "正计时 2")))).name)
    }

    @Test fun editingSkipsOwnNameAndDisambiguatesOtherTimers() {
        val active = down.toggle(0)
        val all = listOf(up, active)
        assertEquals(active.config, active.config.distinctName(all, active.id))
        val config = active.config.copy(name = up.config.name).distinctName(all, active.id)
        assertEquals("正计时 2", config.name)
        assertEquals(6L, active.edit(config).read(4000).seconds)
    }

    @Test fun countdownRoundsUpAndStopwatchRoundsDown() {
        assertEquals(10L, down.toggle(0).read(999).seconds)
        assertEquals(0L, up.toggle(0).read(999).seconds)
        assertEquals(1L, down.toggle(0).read(9999).seconds)
        assertEquals(0L, down.toggle(0).read(10000).seconds)
        assertNull(up.toggle(0).read(9_999_999).deadline)
    }

    @Test fun accumulatedFractionsSurvivePauseAndResume() {
        val paused = down.toggle(1000).toggle(1750)
        assertNull(paused.read(2500).deadline)
        val resumed = paused.toggle(5000)
        assertEquals(14250L, resumed.read(5000).deadline)
        assertEquals(9L, resumed.read(5250).seconds)
    }

    @Test fun pomodoroTransitionsAndSkipsFinalBreak() {
        val t = pom.toggle(1000)
        assertEquals(61000L, t.read(1000).deadline)
        assertTrue(t.read(61000).status.startsWith("休息"))
        assertEquals(121000L, t.read(61000).deadline)
        assertEquals("专注 · 第 2/3 轮", t.read(121000).status)
        assertEquals("专注 · 第 3/3 轮", t.read(300999).status)
        assertNull(t.read(301000).deadline)
        assertEquals("已完成", t.read(301000).status)
    }

    @Test fun oneRoundEndsAfterFocus() {
        val t = pom.copy(config = pom.config.copy(rounds = 1)).toggle(0)
        assertTrue(t.advance(0, 60000) {}.finished)
    }

    @Test fun pausingDuringRestKeepsCurrentRound() {
        val t = pom.toggle(0).toggle(70_000)
        assertEquals(50L, t.read(9_999_999).seconds)
        assertTrue(t.read(9_999_999).status.contains("休息"))
        assertEquals(550_000L, t.toggle(500_000).read(500_000).deadline)
    }

    @Test fun lateWakeupSkipsStalePhasesWithoutDriftOrDuplicates() {
        val alerts = mutableListOf<String>()
        val current = pom.toggle(0).advance(0, 241_300) { alerts.add(it) }
        current.advance(241_300, 241_400) { alerts.add(it) }
        assertEquals(listOf("休息结束，开始第 3 轮专注"), alerts)
        assertEquals(300_000L, current.read(241_400).deadline)
    }

    @Test fun simultaneousAlertsAreIndependentAndFinishOnlyOnce() {
        val alerts = mutableListOf<String>()
        val results = listOf(down, down.copy(id = "d")).map { t ->
            t.toggle(0).advance(0, 10_000) { alerts.add(t.id) }
                .advance(10_000, 10_010) { fail() }
        }
        assertEquals(listOf("c", "d"), alerts)
        assertTrue(results.all { it.finished && !it.running })
        assertEquals(30_000L, results.first().toggle(20_000).read(20_000).deadline)
    }

    @Test fun renamePreservesProgressButDurationChangeResets() {
        val active = down.toggle(0)
        assertEquals(4500L, active.edit(active.config.copy(name = "茶")).elapsed(4500))
        assertEquals(0L, active.edit(active.config.copy(seconds = 30)).elapsed(4500))
    }

    @Test fun elapsedRealtimeRestoredFromCheckpoint() {
        val live = pom.toggle(1300)
        val restored = pom.copy(accumulated = live.elapsed(32_000), started = 32_000)
        assertEquals(live.read(145_000), restored.read(145_000))
    }

    @Test fun hoursDoNotWrapAtMidnight() {
        assertEquals("25:01:01", up.toggle(0).read(90_061_000).formatted(true))
        assertEquals("00:00:10", down.read(50).formatted(true))
    }

    @Test(expected = IllegalArgumentException::class)
    fun zeroCountdownRejected() {
        TimerConfig(TimerKind.COUNTDOWN, seconds = 0)
    }
}
