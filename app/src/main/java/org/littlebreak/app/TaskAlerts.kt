package org.littlebreak.app

import android.app.*
import android.content.*
import android.net.Uri
import android.os.*
import android.provider.Settings
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import java.time.LocalDate

internal data class TaskAlert(
    val kind: AlertKind, val task: String, val title: String, val message: String,
    val number: Int, val profile: AlertProfile
) {
    val key get() = if (kind == AlertKind.HABIT) "habit:$task" else "timer:$task"
    val channel get() = if (kind == AlertKind.HABIT) "habits" else "timers"
    fun intent(context: Context, action: String) = Intent(context, AlertReceiver::class.java)
        .setAction(action).putExtra("kind", kind.name).putExtra("task", task).putExtra("title", title)
        .putExtra("message", message).putExtra("number", number).putExtra("minutes", profile.snooze)

    fun notification(app: Context): Notification {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        fun control(action: String) = PendingIntent.getBroadcast(app, number, intent(app, action), flags)
        val open = PendingIntent.getActivity(app, number, Intent(app, MainActivity::class.java)
            .setAction(if (kind == AlertKind.HABIT) HabitStore.OPEN else TimerStore.OPEN)
            .setData(Uri.fromParts("littlebreak", task, null)).putExtra("alert", number)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP), flags)
        val stop = control("stop")
        val builder = NotificationCompat.Builder(app, channel).setSmallIcon(R.drawable.ic_break)
            .setContentTitle(title).setContentText(message).setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setAutoCancel(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(open).setDeleteIntent(stop).addAction(0, "停止提醒", stop)
        if (profile.snooze > 0) builder.addAction(0, profile.snooze.toString() + " 分钟后提醒", control("later"))
        return builder.build()
    }
}

class AlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val kind = AlertKind.valueOf(intent.getStringExtra("kind") ?: return)
        val a = TaskAlert(kind, intent.getStringExtra("task") ?: return,
            intent.getStringExtra("title") ?: return, intent.getStringExtra("message") ?: return,
            intent.getIntExtra("number", -1), context.profile(kind))
        when (intent.action) {
            "repeat" -> context.taskAlerts.repeat(context, a)
            "later" -> context.taskAlerts.dismiss(context, a.key, a.number, a, intent.getIntExtra("minutes", 0))
            "stop" -> context.taskAlerts.dismiss(context, a.key, a.number)
        }
    }
}

// Main-thread registry. Notification and snooze identities outlive this process.
// At most one task plays at a time. A continuing alarm takes priority over brief cues.
class LittleBreakApp : Application() {
    internal val alerts by lazy { TaskAlerts() }
}

internal val Context.taskAlerts get() = (applicationContext as LittleBreakApp).alerts

internal class TaskAlerts {
    val visible = MutableStateFlow<TaskAlert?>(null)
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private val cards = mutableListOf<TaskAlert>()
    private val sounds = mutableListOf<TaskAlert>()
    private val display = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            refresh(context, intent.action == Intent.ACTION_SCREEN_OFF)
        }
    }
    private var watching = false
    private var overlay: BreakOverlay? = null
    private var render: Job? = null
    private var service: RingingService? = null
    private var playing: TaskAlert? = null
    private var audio: AlertAudio? = null
    private var starting = false
    private val handler = Handler(Looper.getMainLooper())

    private fun prefs(c: Context) = c.getSharedPreferences("deliveries", Context.MODE_PRIVATE)
    private fun repeatIntent(c: Context, n: Int, a: TaskAlert? = null): PendingIntent =
        PendingIntent.getBroadcast(c, n, a?.intent(c, "repeat") ?: Intent(c, AlertReceiver::class.java)
            .setAction("repeat"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun post(context: Context, kind: AlertKind, task: String, title: String, text: String) {
        val app = context.applicationContext
        val store = prefs(app)
        val number = store.getInt("sequence", 100) + 1
        val a = TaskAlert(kind, task, title, text, number, app.profile(kind))
        dismiss(app, a.key)
        store.edit().putInt("sequence", number).putInt(a.key, number).apply()
        app.getSystemService(NotificationManager::class.java).notify(number, a.notification(app))
        if (!app.interruptions()) return
        if (a.profile.vibrate) app.pulse(false)
        if (a.profile.overlay) {
            cards.add(a)
            refresh(app)
            if (!a.profile.manual) handler.postDelayed({
                if (cards.remove(a)) refresh(app)
            }, a.profile.cardMs)
        }
        if (!a.profile.sound || (sounds.any { it.profile.manual } && !a.profile.manual)) return
        if (service == null && playing != null) {
            audio?.stop()
            sounds.clear()
            playing = null
        }
        sounds.removeAll { !it.profile.manual }
        sounds.add(a)
        if (service != null) reconcile(app)
        else if (!starting) {
            starting = true
            try { app.startForegroundService(Intent(app, RingingService::class.java)) }
            catch (_: RuntimeException) { fallback(app) }
        }
    }

    private fun expireCard(app: Context, a: TaskAlert) {
        handler.postDelayed({ if (cards.remove(a)) refresh(app) }, ReminderCycle.BANNER_MS)
    }

    fun refresh(context: Context, off: Boolean = false) {
        val app = context.applicationContext
        if (cards.isNotEmpty() && !watching) {
            app.registerReceiver(display, IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            })
            watching = true
        } else if (cards.isEmpty() && watching) {
            app.unregisterReceiver(display)
            watching = false
        }
        render?.cancel()
        overlay?.close()
        overlay = null
        val card = cards.firstOrNull { it.profile.manual } ?: cards.lastOrNull()
        visible.value = card
        if (off || card == null || ReminderService.appVisible || !Settings.canDrawOverlays(app) ||
            !app.getSystemService(PowerManager::class.java).isInteractive ||
            app.getSystemService(KeyguardManager::class.java).isKeyguardLocked || !app.interruptions()) return
        render = scope.launch {
            val options = app.options().first()
            try {
                overlay = BreakOverlay(app)
                overlay?.show(options, { act(app, card, false) }, null,
                    card.profile.snooze, { act(app, card, true) }, card)
            } catch (_: RuntimeException) {
                overlay?.close()
                overlay = null
            }
        }
    }

    fun act(c: Context, a: TaskAlert, later: Boolean) =
        dismiss(c, a.key, a.number, a, if (later) a.profile.snooze else 0)

    fun dismiss(context: Context, key: String, expected: Int? = null, a: TaskAlert? = null, minutes: Int = 0) {
        val app = context.applicationContext
        val store = prefs(app)
        val n = store.getInt(key, 0)
        if (n == 0 || (expected != null && n != expected)) return
        if (expected != null && n < 0) return
        val alarms = app.getSystemService(AlarmManager::class.java)
        if (n < 0) alarms.cancel(repeatIntent(app, -n))
        if (cards.removeAll { it.number == n }) refresh(app)
        if (sounds.removeAll { it.number == n }) reconcile(app)
        app.getSystemService(NotificationManager::class.java).cancel(n)
        if (a == null || minutes <= 0) {
            store.edit().remove(key).apply()
            return
        }
        // A negative token distinguishes a pending snooze from its dismissed notification.
        store.edit().putInt(key, -n).apply()
        val intent = repeatIntent(app, n, a)
        val whenMs = SystemClock.elapsedRealtime() + minutes * 60000L
        try {
            if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
                alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, whenMs, intent)
                return
            }
        } catch (_: SecurityException) { /* Permission changed during scheduling. */ }
        alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, whenMs, intent)
    }

    fun repeat(app: Context, a: TaskAlert) {
        if (prefs(app).getInt(a.key, 0) != -a.number) return
        prefs(app).edit().remove(a.key).apply()
        if (a.kind == AlertKind.HABIT) {
            val store = HabitStore.get(app)
            if (!store.canNotify() || store.habits.value.none {
                    it.id == a.task && it.remindsOn(LocalDate.now())
                }) return
        } else if (!TimerStore.get(app).canNotify()) return
        post(app, a.kind, a.task, a.title, a.message)
    }

    fun attach(s: RingingService) {
        starting = false
        service = s
        reconcile(s.applicationContext)
    }

    fun detach(s: RingingService) {
        if (service !== s) return
        service = null
        audio?.stop()
        playing = null
        sounds.clear()
    }

    private fun fallback(app: Context) {
        // Background starts can be denied for inexact alarms. Leave the actionable notification.
        starting = false
        val latest = sounds.lastOrNull()
        sounds.clear()
        latest?.let {
            if (it.profile.manual) expireCard(app, it)
            audio?.stop()
            sounds.add(it)
            playing = it
            audio = AlertAudio(app).apply {
                play(it.profile.copy(seconds = 5)) { _ ->
                    sounds.remove(it)
                    playing = null
                }
            }
        }
    }

    private fun reconcile(app: Context) {
        val next = sounds.firstOrNull()
        if (playing != null && playing != next) {
            audio?.stop()
            playing = null
            service?.stopForeground(Service.STOP_FOREGROUND_DETACH)
        }
        val s = service ?: return
        if (next == null) {
            service = null
            s.stopSelf()
            return
        }
        if (next == playing) return
        try { s.startForeground(next.number, next.notification(app)) }
        catch (_: RuntimeException) {
            service = null
            s.stopSelf()
            fallback(app)
            return
        }
        playing = next
        audio = AlertAudio(app).apply {
            play(next.profile) {
                sounds.remove(next)
                if (next.profile.manual) expireCard(app, next)
                reconcile(app)
            }
        }
    }
}

class RingingService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        taskAlerts.attach(this)
        return START_NOT_STICKY
    }
    override fun onDestroy() {
        taskAlerts.detach(this)
        super.onDestroy()
    }
}
