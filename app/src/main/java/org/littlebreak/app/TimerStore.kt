package org.littlebreak.app

import android.app.AlarmManager
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        TimerStore.get(context).refresh()
    }
}

// The activity and receiver both run on the main thread. One alarm covers the whole list.
internal class TimerStore private constructor(private val app: Application) {
    companion object {
        const val OPEN = "org.littlebreak.app.OPEN_TIMERS"
        private const val CHANNEL = "timers"
        private const val ALERT = 3
        private var instance: TimerStore? = null
        fun get(context: Context) = instance ?: TimerStore(context.applicationContext as Application).also { instance = it }
    }

    private val prefs = app.getSharedPreferences("timers", Context.MODE_PRIVATE)
    private val alarms = app.getSystemService(AlarmManager::class.java)
    private val notices = app.getSystemService(NotificationManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val tick = Runnable { refresh() }
    private val alarm = PendingIntent.getBroadcast(app, 0, Intent(app, TimerReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE)
    private val boot = Settings.Global.getInt(app.contentResolver, Settings.Global.BOOT_COUNT, -1)
    private var sameBoot = prefs.getInt("boot", -2) == boot
    private var checkedAt = if (sameBoot) prefs.getLong("elapsed", 0L) else
        SystemClock.elapsedRealtime() - (System.currentTimeMillis() - prefs.getLong("wall", 0L)).coerceAtLeast(0)
    private val entries = MutableStateFlow(load())
    val timers = entries.asStateFlow()

    init {
        notices.createNotificationChannel(NotificationChannel(CHANNEL, "番茄钟与倒计时",
            NotificationManager.IMPORTANCE_HIGH).apply { enableVibration(true) })
    }

    fun canNotify() = notices.areNotificationsEnabled() &&
        notices.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE

    fun precise() = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()

    private fun load(): List<Timer> {
        val raw = prefs.getString("list", null) ?: return TimerKind.values().map {
            Timer(it.name, TimerConfig(it))
        }
        val list = JSONArray(raw)
        return List(list.length()) { i ->
            val row = list.getJSONObject(i)
            val config = TimerConfig(TimerKind.valueOf(row.getString("kind")), row.getString("name"),
                row.getInt("seconds"), row.getInt("rest"), row.getInt("rounds"))
            Timer(row.getString("id"), config, row.getLong("ms"),
                if (row.getBoolean("running")) checkedAt else null)
        }
    }

    private fun save(now: Long) {
        val list = JSONArray()
        for (item in entries.value) {
            list.put(JSONObject().apply {
                put("id", item.id)
                put("name", item.config.name)
                put("kind", item.kind.name)
                put("seconds", item.config.seconds)
                put("rest", item.config.rest)
                put("rounds", item.config.rounds)
                put("ms", item.elapsed(now))
                put("running", item.running)
            })
        }
        prefs.edit().putString("list", list.toString()).putInt("boot", boot)
            .putLong("elapsed", now).putLong("wall", System.currentTimeMillis()).apply()
        checkedAt = now
        sameBoot = true
    }

    fun add(config: TimerConfig) {
        val item = Timer(UUID.randomUUID().toString(), config.distinctName(entries.value))
        update { list, _ -> listOf(item) + list }
    }

    fun change(id: String, action: (Timer, Long) -> Timer?) {
        update { list, now ->
            list.mapNotNull { if (it.id == id) action(it, now) else it }
        }
        notices.cancel(id, ALERT)
    }

    fun startHabit(habit: Habit): String {
        val id = "habit-" + habit.id
        update { list, now ->
            val existing = list.find { it.id == id }
            if (existing != null && (existing.running || (!existing.finished && existing.accumulated > 0))) {
                list // Keep a running or paused session intact.
            } else {
                val others = list.filterNot { it.id == id }
                val config = TimerConfig(TimerKind.COUNTDOWN, habit.title, habit.minutes * 60).distinctName(others)
                listOf(Timer(id, config).toggle(now)) + others
            }
        }
        notices.cancel(id, ALERT)
        return id
    }

    fun refresh() = update(null)

    private fun update(action: ((List<Timer>, Long) -> List<Timer>)?) {
        val now = SystemClock.elapsedRealtime()
        var transitioned = false
        val current = entries.value.map { item ->
            item.advance(checkedAt, now) { text ->
                transitioned = true
                notify(item, text)
            }
        }
        entries.value = action?.invoke(current, now) ?: current
        if (transitioned || action != null || (!sameBoot && current.any { it.running })) save(now)
        schedule(entries.value.mapNotNull { it.read(now).deadline }.minOrNull())
    }

    private fun schedule(next: Long?) {
        handler.removeCallbacks(tick)
        if (next == null) {
            alarms.cancel(alarm)
            return
        }
        // The handler keeps foreground transitions precise without special access.
        handler.postDelayed(tick, (next - SystemClock.elapsedRealtime()).coerceAtLeast(1))
        if (precise()) {
            try {
                alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, next, alarm)
                return
            } catch (_: SecurityException) { /* Access can be revoked between checks. */ }
        }
        alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, next, alarm)
    }

    private fun notify(item: Timer, text: String) {
        if (!canNotify()) return
        val open = PendingIntent.getActivity(app, ALERT, Intent(app, MainActivity::class.java)
            // Data distinguishes the PendingIntents of simultaneous alerts.
            .setAction(OPEN).setData(Uri.fromParts("littlebreak", item.id, null))
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE)
        notices.notify(item.id, ALERT, NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_break)
            .setContentTitle(item.config.name)
            .setContentText(text)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build())
    }
}
