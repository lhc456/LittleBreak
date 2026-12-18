package org.littlebreak.app

import android.app.*
import android.content.*
import android.os.*
import android.hardware.display.DisplayManager
import android.view.Display
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.IOException
import java.time.LocalDate

internal data class Session(val dueAt: Long?, val muted: Boolean, val bannerUntil: Long?, val snooze: Int = 0) {
    val alerting get() = bannerUntil != null
    val nextEvent get() = bannerUntil?.takeUnless { it == Long.MAX_VALUE } ?: dueAt
}

class ReminderService : Service() {
    companion object {
        private const val STATUS = 1
        private const val ALERT = 2
        private const val RUNNING = "running"
        private const val BREAKS = "breaks"
        private const val TOKEN = "banner"
        private val live = MutableStateFlow<Session?>(null)
        internal var appVisible = false
        private const val SCREEN_BREAK = "org.littlebreak.app.SCREEN_BREAK"

        // Capture the state at pause/stop, even if the broadcast runs after wake-up.
        internal fun syncScreen(context: Context) {
            if (live.value == null) return
            val locked = !context.getSystemService(PowerManager::class.java).isInteractive ||
                context.getSystemService(KeyguardManager::class.java).isKeyguardLocked
            command(context, if (locked) SCREEN_BREAK else SYNC)
        }
        internal val session = live.asStateFlow()
        private const val SYNC = "org.littlebreak.app.SYNC"
        internal const val LATER = "org.littlebreak.app.LATER"
        internal const val ACK = "org.littlebreak.app.ACK"
        internal const val TODAY = "org.littlebreak.app.TODAY"
        internal const val RESUME = "org.littlebreak.app.RESUME"
        internal const val QUIT = "org.littlebreak.app.QUIT"

        internal fun available(context: Context): Boolean {
            val manager = context.getSystemService(NotificationManager::class.java)
            return manager.areNotificationsEnabled() &&
                manager.getNotificationChannel(BREAKS)?.importance != NotificationManager.IMPORTANCE_NONE
        }

        internal fun command(context: Context, action: String) {
            context.sendBroadcast(Intent(action).setPackage(context.packageName))
        }
    }

    private val manager by lazy { getSystemService(NotificationManager::class.java) }
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var cycle: ReminderCycle? = null
    private var options = Options()
    private var started = false
    private var exiting = false
    private val audio by lazy { AlertAudio(this) }
    private var current = AlertKind.SCREEN.defaults()
    private var shown: Long? = null
    private var overlay: BreakOverlay? = null
    private var delivery = BreakDelivery.NONE
    private var lastMuted: Long? = null
    private var lastStatus: Pair<String, Boolean>? = null
    private val deadline = Runnable { refresh() }
    private val finishSingle = Runnable {
        cycle?.acknowledge()
        refresh()
    }
    private var wakeChecks = 0
    private val checkUnlock = Runnable { refresh(rechecking = true) }

    private val displays by lazy { getSystemService(DisplayManager::class.java) }
    private fun screenLit() = displays.getDisplay(Display.DEFAULT_DISPLAY)?.state == Display.STATE_ON
    private var lastLit = false
    private val displayEvents = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(id: Int) = Unit
        override fun onDisplayRemoved(id: Int) = Unit
        override fun onDisplayChanged(id: Int) {
            if (id != Display.DEFAULT_DISPLAY) return
            val lit = screenLit()
            if (lit == lastLit) return // Ignore brightness and refresh rate changes.
            lastLit = lit
            refresh(off = !lit, wake = lit)
        }
    }

    private val events = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            refresh(off = intent.action == Intent.ACTION_SCREEN_OFF,
                wake = intent.action == Intent.ACTION_USER_PRESENT || intent.action == Intent.ACTION_SCREEN_ON,
                screenOn = intent.action == Intent.ACTION_SCREEN_ON)
        }
    }

    // Dynamic, private receiver. An old action cannot restart a stopped service.
    private val controls = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (exiting) return
            if (intent.hasExtra(TOKEN) && intent.getLongExtra(TOKEN, -1) != shown) return
            if (intent.action == QUIT) {
                exiting = true
                handler.removeCallbacks(deadline)
                audio.stop()
                scope.cancel()
                clearExternalReminder()
                stopForeground(STOP_FOREGROUND_REMOVE)
                live.value = null
                stopSelf()
                if (TimerStore.get(this@ReminderService).timers.value.none { it.running }) {
                    getSystemService(ActivityManager::class.java).appTasks.forEach { it.finishAndRemoveTask() }
                }
                return
            }
            val engine = cycle ?: return
            when (intent.action) {
                SYNC, SCREEN_BREAK -> Unit
                ACK -> engine.acknowledge()
                LATER -> engine.snooze(current.snooze)
                TODAY -> engine.mute(LocalDate.now().toEpochDay())
                RESUME -> engine.unmute()
                else -> return
            }
            refresh(screenOn = intent.action == SCREEN_BREAK)
        }
    }

    override fun onCreate() {
        super.onCreate()
        manager.createNotificationChannel(NotificationChannel(
            RUNNING, "计时状态", NotificationManager.IMPORTANCE_LOW
        ).apply { setSound(null, null); setShowBadge(false) })
        manager.createNotificationChannel(NotificationChannel(
            BREAKS, "休息提醒", NotificationManager.IMPORTANCE_HIGH
        ).apply {
            setSound(null, null)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 160, 90, 120)
            setShowBadge(false)
        })
        ContextCompat.registerReceiver(this, controls, IntentFilter().apply {
            listOf(LATER, ACK, TODAY, RESUME, QUIT, SYNC, SCREEN_BREAK).forEach { addAction(it) }
        }, ContextCompat.RECEIVER_NOT_EXPORTED)
        startForeground(STATUS, status("正在准备提醒", false, loading = true))
        lastLit = screenLit()
        displays.registerDisplayListener(displayEvents, handler)
        registerReceiver(events, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        })
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (started) return START_STICKY
        started = true
        val recovering = intent == null
        scope.launch {
            try {
                if (!recovering) applicationContext.saveMute(null)
                lastMuted = applicationContext.savedMute()
            } catch (_: IOException) {
                stopSelf()
                return@launch
            }
            applicationContext.options().distinctUntilChanged()
                .collect { prefs ->
                    val minutes = prefs.minutes
                    val first = cycle == null
                    if (first) cycle = ReminderCycle(minutes * 60_000L, lastMuted)
                    else cycle?.changeInterval(minutes * 60_000L)
                    options = prefs
                    refresh(wake = first && recovering)
                }
        }
        return START_STICKY
    }
    override fun onBind(intent: Intent?): IBinder? = null

    private fun refresh(off: Boolean = false, wake: Boolean = false, screenOn: Boolean = false,
                        rechecking: Boolean = false) {
        val engine = cycle ?: return
        if (exiting) return
        handler.removeCallbacks(deadline)
        if (!available(this)) { stopSelf(); return }
        val now = SystemClock.elapsedRealtime()
        val unlocked = !off && screenLit() && getSystemService(PowerManager::class.java).isInteractive &&
            !getSystemService(KeyguardManager::class.java).isKeyguardLocked
        // The display, keyguard and interactive flags can settle in different orders.
        if (off || unlocked || wake || rechecking) {
            handler.removeCallbacks(checkUnlock)
            if (wake) wakeChecks = 4
            if (off || unlocked) wakeChecks = 0
            if (wakeChecks > 0) {
                wakeChecks--
                handler.postDelayed(checkUnlock, 500L)
            }
        }
        val selected = profile(AlertKind.SCREEN)
        val canInterrupt = interruptions()
        engine.update(now, LocalDate.now().toEpochDay(), unlocked, wake || rechecking, screenOn,
            totalSleepMs = now - SystemClock.uptimeMillis(),
            cardMs = if (canInterrupt) selected.screenCardMs else ReminderCycle.BANNER_MS)
        val mutedOn = engine.mutedDay
        if (lastMuted != mutedOn) {
            lastMuted = mutedOn
            scope.launch {
                try { applicationContext.saveMute(mutedOn) }
                catch (_: IOException) { stopSelf() }
            }
        }
        val banner = engine.bannerUntil
        if (banner != shown) {
            handler.removeCallbacks(finishSingle)
            audio.stop()
            current = selected
            if (banner != null && canInterrupt) {
                if (current.vibrate) pulse(true)
                if (current.sound) audio.play(current) {
                    if (current.seconds == 0) {
                        val left = now + ReminderCycle.BANNER_MS - SystemClock.elapsedRealtime()
                        handler.postDelayed(finishSingle, left.coerceAtLeast(0L))
                    }
                }
            }
        }
        val target = breakDelivery(
            active = banner != null, inApp = appVisible,
            allowed = banner != null && current.overlay && !appVisible && Settings.canDrawOverlays(this),
            interruptions = banner != null &&
                manager.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL
        )
        if (banner != shown || target != delivery) {
            clearExternalReminder()
            shown = banner
            delivery = target
            if (banner != null && (target == BreakDelivery.OVERLAY || target == BreakDelivery.NOTIFICATION)) {
                if (target == BreakDelivery.OVERLAY) showOverlay(banner)
                // Keep an entry in the shade, even if the top app hides overlays.
                showReminder(banner)
            }
        }
        engine.nextEvent?.let {
            handler.postDelayed(deadline, (it - SystemClock.elapsedRealtime()).coerceAtLeast(1))
        }
        val muted = mutedOn != null
        live.value = Session(engine.dueAt, muted, banner, current.snooze)
        val text = when {
            muted -> "今日已暂停 · 次日解锁后重新计时"
            !unlocked -> "本轮已清零 · 解锁后从 ${options.minutes} 分钟开始"
            else -> "每 ${options.minutes} 分钟 · ${options.prompt}"
        }
        if (lastStatus != (text to muted)) {
            lastStatus = text to muted
            manager.notify(STATUS, status(text, muted))
        }
    }

    private fun action(name: String, token: Long? = null): PendingIntent {
        val intent = Intent(name).setPackage(packageName)
        if (token != null) intent.putExtra(TOKEN, token)
        return PendingIntent.getBroadcast(this, if (token == null) 0 else 1, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun notice(channel: String) = NotificationCompat.Builder(this, channel)
        .setSmallIcon(R.drawable.ic_break)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setAllowSystemGeneratedContextualActions(false)
        .setShowWhen(false)

    private fun clearExternalReminder() {
        overlay?.close()
        overlay = null
        manager.cancel(ALERT)
    }

    private fun showOverlay(token: Long) {
        fun send(name: String) {
            sendBroadcast(Intent(name).setPackage(packageName).putExtra(TOKEN, token))
        }
        try {
            overlay = BreakOverlay(this)
            overlay?.show(options, { send(ACK) }, { send(TODAY) }, current.snooze, { send(LATER) })
        } catch (failure: RuntimeException) {
            // Permission may have changed between the check and WindowManager.addView.
            android.util.Log.w("ReminderService", "Overlay unavailable, using notification", failure)
            overlay?.close()
            overlay = null
        }
    }

    private fun showReminder(token: Long) {
        val ack = action(ACK, token)
        val card = reminderNotification(options, ack, action(TODAY, token))
        manager.notify(ALERT, notice(BREAKS)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentTitle(options.prompt)
            .setContentText("已用屏 ${options.minutes} 分钟，歇会儿吧")
            .setSilent(true)
            .apply {
                if (token != Long.MAX_VALUE) setTimeoutAfter((token - SystemClock.elapsedRealtime()).coerceAtLeast(1L))
                if (current.snooze > 0) addAction(0, current.snooze.toString() + " 分钟后提醒", action(LATER, token))
            }
            .setDeleteIntent(ack)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomHeadsUpContentView(card)
            .setCustomBigContentView(card)
            .build())
    }

    private fun status(text: String, muted: Boolean, loading: Boolean = false): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val builder = notice(RUNNING).setContentIntent(open)
            .setContentTitle("歇会儿 · 用屏提醒")
            .setContentText(text).setSilent(true).setOngoing(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        if (!loading) {
            if (muted) builder.addAction(0, "现在恢复", action(RESUME))
            else builder.addAction(0, "今天不再提醒", action(TODAY))
        }
        return builder.build()
    }

    override fun onDestroy() {
        handler.removeCallbacks(deadline)
        handler.removeCallbacks(checkUnlock)
        audio.stop()
        scope.cancel()
        handler.removeCallbacks(finishSingle)
        displays.unregisterDisplayListener(displayEvents)
        unregisterReceiver(events)
        unregisterReceiver(controls)
        live.value = null
        clearExternalReminder()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}
