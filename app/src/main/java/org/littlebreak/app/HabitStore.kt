package org.littlebreak.app

import android.app.*
import android.content.*
import android.os.*
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.*

class HabitReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        HabitStore.get(context).refresh(intent.action == Intent.ACTION_TIMEZONE_CHANGED ||
            intent.action == Intent.ACTION_TIME_CHANGED)
    }
}

internal class HabitStore private constructor(private val app: Application) {
    companion object {
        const val OPEN = "org.littlebreak.app.OPEN_HABITS"
        private const val CHANNEL = "habits"
        private const val ALERT = 4
        private var instance: HabitStore? = null
        fun get(context: Context) = instance ?: HabitStore(context.applicationContext as Application).also { instance = it }
    }

    private val prefs = app.getSharedPreferences("habits", Context.MODE_PRIVATE)
    private val notices = app.getSystemService(NotificationManager::class.java)
    private val alarms = app.getSystemService(AlarmManager::class.java)
    private val alarm = PendingIntent.getBroadcast(app, 0, Intent(app, HabitReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE)
    private val handler = Handler(Looper.getMainLooper())
    private val tick = Runnable { refresh() }
    private val entries = MutableStateFlow(load())
    val habits = entries.asStateFlow()

    init {
        notices.createNotificationChannel(NotificationChannel(CHANNEL, "习惯提醒",
            NotificationManager.IMPORTANCE_HIGH).apply { enableVibration(true) })
    }

    fun canNotify() = notices.areNotificationsEnabled() &&
        notices.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE

    private fun load(): List<Habit> {
        val rows = JSONArray(prefs.getString("items", "[]"))
        return List(rows.length()) { i ->
            val r = rows.getJSONObject(i)
            val days = r.getJSONObject("days")
            Habit(r.getString("id"), r.getString("title"), HabitIcon.valueOf(r.getString("icon")),
                r.getInt("color"), r.getInt("perWeek"), r.getInt("minutes"),
                r.optInt("reminder", -1).takeIf { it >= 0 }, r.getInt("weekdays"), r.getBoolean("archived"),
                days.keys().asSequence().associate { LocalDate.parse(it) to days.getInt(it) })
        }
    }

    fun save(habit: Habit) {
        val list = entries.value
        val old = list.find { it.id == habit.id }
        val updated = if (old == null) listOf(habit) + list else list.map { if (it.id == habit.id) habit else it }
        val rows = JSONArray()
        for (h in updated) rows.put(JSONObject().apply {
            put("id", h.id)
            put("title", h.title)
            put("icon", h.icon.name)
            put("color", h.color)
            put("perWeek", h.perWeek)
            put("minutes", h.minutes)
            put("reminder", h.reminder ?: -1)
            put("weekdays", h.weekdays)
            put("archived", h.archived)
            put("days", JSONObject().apply { h.history.forEach { (d, m) -> put(d.toString(), m) } })
        })
        prefs.edit().putString("items", rows.toString()).remove("due:${habit.id}").apply()
        entries.value = updated
        notices.cancel(habit.id, ALERT)
        refresh()
    }

    // One wall-clock alarm for the nearest reminder. A delayed wakeup can only deliver today's slots.
    fun refresh(clockChanged: Boolean = false) {
        val now = ZonedDateTime.now()
        val today = now.toLocalDate()
        val nowMs = now.toInstant().toEpochMilli()
        val editor = prefs.edit()
        var next = Long.MAX_VALUE
        for (h in entries.value) {
            val key = "due:${h.id}"
            val due = prefs.getLong(key, Long.MAX_VALUE)
            val sent = "sent:${h.id}"
            if (!clockChanged && due <= nowMs && Instant.ofEpochMilli(due).atZone(now.zone).toLocalDate() == today &&
                h.remindsOn(today) && prefs.getString(sent, null) != today.toString()) {
                if (canNotify()) notify(h)
                editor.putString(sent, today.toString())
            }
            val future = h.nextReminder(now)?.toInstant()?.toEpochMilli() ?: Long.MAX_VALUE
            if (future != due) editor.putLong(key, future)
            next = minOf(next, future)
        }
        editor.apply()
        handler.removeCallbacks(tick)
        if (next == Long.MAX_VALUE) {
            alarms.cancel(alarm)
            return
        }
        handler.postDelayed(tick, (next - System.currentTimeMillis()).coerceAtLeast(1))
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
            try {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, alarm)
                return
            } catch (_: SecurityException) { /* Access changed while scheduling. */ }
        }
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, alarm)
    }

    private fun notify(h: Habit) {
        val open = PendingIntent.getActivity(app, ALERT, Intent(app, MainActivity::class.java)
            .setAction(OPEN).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE)
        notices.notify(h.id, ALERT, NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_break).setContentTitle(h.title)
            .setContentText("${h.plan} · 完成后记得打卡")
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setAutoCancel(true)
            .setContentIntent(open).build())
    }
}
