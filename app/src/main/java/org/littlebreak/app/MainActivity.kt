package org.littlebreak.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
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

class MainActivity : ComponentActivity() {
    private val model by viewModels<HomeModel>()
    private var blocked by mutableStateOf(false)
    private var foreground by mutableStateOf(false)
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) turnOn() else blocked = true
    }

    private val timers by lazy { TimerStore.get(this) }
    private var timerPage by mutableStateOf(false)
    private var targetTimer by mutableStateOf<String?>(null)
    private var canNotify by mutableStateOf(false)
    private var exact by mutableStateOf(false)
    private val timerPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        canNotify = timers.canNotify()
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

    override fun onResume() {
        super.onResume()
        timers.refresh()
        canNotify = timers.canNotify()
        exact = timers.precise()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        timerPage = intent.action == TimerStore.OPEN
        targetTimer = if (timerPage) intent.data?.schemeSpecificPart else null
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("timerPage", timerPage)
        outState.putString("targetTimer", targetTimer)
        super.onSaveInstanceState(outState)
    }

    override fun onStart() {
        super.onStart()
        foreground = true
        if (ReminderService.available(this)) blocked = false
    }

    override fun onStop() {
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
        timerPage = savedInstanceState?.getBoolean("timerPage") ?: (intent.action == TimerStore.OPEN)
        targetTimer = if (savedInstanceState != null) savedInstanceState.getString("targetTimer")
            else if (timerPage) intent.data?.schemeSpecificPart else null
        setContent {
            val clocks by timers.timers.collectAsState()
            val options by model.settings.collectAsState()
            val session by ReminderService.session.collectAsState()
            val failure by model.failed.collectAsState()
            var editing by rememberSaveable { mutableStateOf(false) }
            val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current.lifecycle
            DisposableEffect(lifecycle, editing, timerPage) {
                val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                    when (event) {
                        androidx.lifecycle.Lifecycle.Event.ON_RESUME -> ReminderService.homeVisible = !editing && !timerPage
                        androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> ReminderService.homeVisible = false
                        else -> Unit
                    }
                }
                lifecycle.addObserver(observer)
                onDispose {
                    lifecycle.removeObserver(observer)
                    ReminderService.homeVisible = false
                }
            }
            val tabState = rememberSaveableStateHolder()
            val running = clocks.count { it.running }
            fun selectTab(showTimers: Boolean) {
                targetTimer = null
                timerPage = showTimers
            }
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    tabState.SaveableStateProvider(timerPage) {
                        if (timerPage) {
                            TimerPage(options, window, foreground, timers, clocks, canNotify, exact,
                                targetId = targetTimer, onTargetHandled = { targetTimer = null },
                                onBack = { selectTab(false) },
                                askNotifications = ::askForTimerNotifications, settings = ::settings)
                        } else ReminderHome(
                            options, session, foreground, model, window, failure, blocked,
                            runningTimers = running,
                            onToggle = ::toggle,
                            onDay = { ReminderService.command(this@MainActivity,
                                if (session?.muted == true) ReminderService.RESUME else ReminderService.TODAY) },
                            onAcknowledge = { ReminderService.command(this@MainActivity, ReminderService.ACK) },
                            onEdit = { editing = true },
                            onPermission = { settings() }
                        )
                    }
                }
                BottomTabs(options, timerPage, ::selectTab)
            }
            if (editing && !timerPage) EditReminder(options, model, onDismiss = { editing = false })
        }
    }
}
