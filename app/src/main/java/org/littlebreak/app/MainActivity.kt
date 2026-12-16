package org.littlebreak.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable

class MainActivity : ComponentActivity() {
    private val model by viewModels<HomeModel>()
    private var blocked by mutableStateOf(false)
    private var foreground by mutableStateOf(false)
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) turnOn() else blocked = true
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
            ReminderService.command(this, ReminderService.QUIT)
        } else if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else turnOn()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val options by model.settings.collectAsState()
            val session by ReminderService.session.collectAsState()
            val failure by model.failed.collectAsState()
            var editing by rememberSaveable { mutableStateOf(false) }
            val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current.lifecycle
            DisposableEffect(lifecycle, editing) {
                val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                    when (event) {
                        androidx.lifecycle.Lifecycle.Event.ON_RESUME -> ReminderService.homeVisible = !editing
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
            ReminderHome(
                options, session, foreground, model, window, failure, blocked,
                onToggle = ::toggle,
                onDay = { ReminderService.command(this,
                    if (session?.muted == true) ReminderService.RESUME else ReminderService.TODAY) },
                onAcknowledge = { ReminderService.command(this, ReminderService.ACK) },
                onEdit = { editing = true },
                onPermission = {
                    startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
                }
            )
            if (editing) EditReminder(options, model, onDismiss = { editing = false })
        }
    }
}
