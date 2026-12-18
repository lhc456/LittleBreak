package org.littlebreak.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val model by viewModels<HomeModel>()
    private var overlayAllowed by mutableStateOf(false)
    private var blocked by mutableStateOf(false)
    private var resumed by mutableStateOf(false)
    private var foreground by mutableStateOf(false)
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) turnOn() else blocked = true
    }

    private val timers by lazy { TimerStore.get(this) }
    private val habits by lazy { HabitStore.get(this) }
    private var tab by mutableStateOf(AppTab.HOME)
    private var openToday by mutableStateOf(false)
    private var habitNotifications by mutableStateOf(false)
    private var timerFromHabit by mutableStateOf(false)
    private var targetTimer by mutableStateOf<String?>(null)
    private var canNotify by mutableStateOf(false)
    private var exact by mutableStateOf(false)
    private val timerPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        canNotify = timers.canNotify()
        habitNotifications = habits.canNotify()
    }

    private fun askForTimerNotifications() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) timerPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun settings(alarms: Boolean = false) {
        val target = if (alarms && Build.VERSION.SDK_INT >= 31)
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName"))
        else Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        try {
            startActivity(target)
        } catch (_: android.content.ActivityNotFoundException) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
    }

    private fun manageOverlay() {
        val app = Uri.parse("package:$packageName")
        val targets = listOf(
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, app),
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app)
        )
        for (target in targets) {
            try {
                startActivity(target)
                return
            } catch (_: android.content.ActivityNotFoundException) {
                // Some vendors provide only the list of apps or the app details page.
            } catch (_: SecurityException) {
                // Try the less specific settings page.
            }
        }
        android.widget.Toast.makeText(this, "请在系统设置中搜索「悬浮窗」", android.widget.Toast.LENGTH_LONG).show()
    }

    override fun onResume() {
        super.onResume()
        overlayAllowed = Settings.canDrawOverlays(this)
        resumed = true
        ReminderService.appVisible = true
        taskAlerts.refresh(this)
        ReminderService.syncScreen(this)
        timers.refresh()
        habits.refresh()
        canNotify = timers.canNotify()
        habitNotifications = habits.canNotify()
        exact = timers.precise()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (resumed && hasFocus) ReminderService.syncScreen(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        route(intent)
    }

    private fun route(intent: Intent) {
        tab = when (intent.action) {
            TimerStore.OPEN -> AppTab.TIMERS
            HabitStore.OPEN -> AppTab.HABITS
            else -> AppTab.HOME
        }
        val number = intent.getIntExtra("alert", 0)
        if (number > 0 && tab != AppTab.HOME) {
            val type = if (tab == AppTab.HABITS) "habit" else "timer"
            taskAlerts.dismiss(this, type + ":" + intent.data?.schemeSpecificPart, number)
        }
        openToday = tab == AppTab.HABITS
        timerFromHabit = false
        targetTimer = if (tab == AppTab.TIMERS) intent.data?.schemeSpecificPart else null
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("tab", tab.name)
        outState.putBoolean("fromHabit", timerFromHabit)
        outState.putBoolean("openToday", openToday)
        outState.putString("targetTimer", targetTimer)
        super.onSaveInstanceState(outState)
    }

    override fun onStart() {
        super.onStart()
        foreground = true
        if (ReminderService.available(this)) blocked = false
    }

    override fun onPause() {
        resumed = false
        ReminderService.appVisible = false
        taskAlerts.refresh(this)
        ReminderService.syncScreen(this)
        super.onPause()
    }

    override fun onStop() {
        ReminderService.syncScreen(this)
        foreground = false
        super.onStop()
    }

    private fun turnOn() {
        if (!ReminderService.available(this)) { blocked = true; return }
        blocked = false
        startForegroundService(Intent(this, ReminderService::class.java))
    }

    private fun toggle() {
        if (ReminderService.session.value != null) {
            ReminderService.command(this@MainActivity, ReminderService.QUIT)
        } else if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else turnOn()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) route(intent) else {
            tab = AppTab.valueOf(savedInstanceState.getString("tab") ?: AppTab.HOME.name)
            targetTimer = savedInstanceState.getString("targetTimer")
            timerFromHabit = savedInstanceState.getBoolean("fromHabit")
            openToday = savedInstanceState.getBoolean("openToday")
        }
        setContent {
            val clocks by timers.timers.collectAsState()
            val options by model.settings.collectAsState()
            val session by ReminderService.session.collectAsState()
            val failure by model.failed.collectAsState()
            var alerts by rememberSaveable { mutableStateOf<AlertKind?>(null) }
            val task by taskAlerts.visible.collectAsState()
            var editing by rememberSaveable { mutableStateOf(false) }
            // If the service callback is late, reconcile both the zero crossing
            // and banner expiry. The service alone advances the cycle.
            val next = session?.nextEvent
            LaunchedEffect(resumed, next) {
                if (resumed && next != null) {
                    // A single long delay also runs on uptime. Recheck elapsed time
                    // while visible in case sleep did not pause this Activity.
                    val sleepAtStart = SystemClock.elapsedRealtime() - SystemClock.uptimeMillis()
                    while (true) {
                        val now = SystemClock.elapsedRealtime()
                        if (now - SystemClock.uptimeMillis() - sleepAtStart >= ReminderCycle.SLEEP_GAP_MS) break
                        val left = next - now + 250L
                        if (left <= 0) break
                        delay(minOf(left, 1_000L))
                    }
                    if (ReminderService.session.value?.nextEvent == next)
                        ReminderService.syncScreen(this@MainActivity)
                }
            }
            val tabState = rememberSaveableStateHolder()
            val running = clocks.count { it.running }
            fun selectTab(next: AppTab) {
                targetTimer = null
                openToday = false
                timerFromHabit = false
                tab = next
            }
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    tabState.SaveableStateProvider(tab.name) {
                        if (tab == AppTab.HABITS) {
                            HabitPage(options, window, foreground, habits, habitNotifications, exact,
                                openToday, { openToday = false }, { selectTab(AppTab.HOME) },
                                ::askForTimerNotifications, ::settings, { alerts = AlertKind.HABIT }) { habit ->
                                if (!canNotify) askForTimerNotifications()
                                targetTimer = timers.startHabit(habit)
                                timerFromHabit = true
                                tab = AppTab.TIMERS
                            }
                        } else if (tab == AppTab.TIMERS) {
                            TimerPage(options, window, foreground, timers, clocks, canNotify, exact,
                                targetId = targetTimer, onTargetHandled = { targetTimer = null },
                                onBack = { selectTab(if (timerFromHabit) AppTab.HABITS else AppTab.HOME) },
                                askNotifications = ::askForTimerNotifications, settings = ::settings,
                                onAlerts = { alerts = it })
                        } else ReminderHome(
                            options, session, foreground, model, window, failure, blocked,
                            runningTimers = running,
                            onToggle = ::toggle,
                            onDay = { ReminderService.command(this@MainActivity,
                                if (session?.muted == true) ReminderService.RESUME else ReminderService.TODAY) },
                            onAlerts = { alerts = AlertKind.SCREEN },
                            onEdit = { editing = true },
                            onPermission = { settings() }
                        )
                    }
                }
                BottomTabs(options, tab, ::selectTab)
            }
            if (editing && tab == AppTab.HOME) EditReminder(
                options, model, overlayAllowed, ::manageOverlay, onDismiss = { editing = false }
            )
            alerts?.let { kind ->
                AlertSettings(options, kind, overlayAllowed, ::manageOverlay,
                    resumed && task == null && session?.alerting != true) { alerts = null }
            }
            if (resumed) BreakBanner(session?.alerting == true, options,
                acknowledge = { ReminderService.command(this, ReminderService.ACK) },
                mute = { ReminderService.command(this, ReminderService.TODAY) },
                snooze = session?.snooze ?: 0,
                later = { ReminderService.command(this, ReminderService.LATER) })
            if (resumed) task?.let { a ->
                key(a.number) {
                    BreakBanner(true, options, { taskAlerts.act(this, a, false) }, null,
                        a.profile.snooze, { taskAlerts.act(this, a, true) }, a)
                }
            }
        }
    }
}
