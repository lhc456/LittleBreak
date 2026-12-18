package org.littlebreak.app

import android.content.Intent
import android.media.MediaPlayer
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

@Composable
internal fun AlertButton(p: Palette, full: Boolean = false, click: () -> Unit) {
    Row(Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).clip(CircleShape)
        .background(p.paper.copy(alpha = .9f)).clickable(role = Role.Button, onClick = click)
        .semantics { if (!full) contentDescription = "提醒方式" }.padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        ControlIcon(Control.BELL, p.ink, 21.dp)
        if (full) Text("提醒方式", Modifier.padding(start = 6.dp), color = p.ink,
            fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
    Spacer(Modifier.width(8.dp))
}

@Composable
private fun ToggleRow(p: Palette, label: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Switch, onValueChange = change),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
        Switch(checked, onCheckedChange = null, colors = SwitchDefaults.colors(
            checkedThumbColor = p.on, checkedTrackColor = p.accent, checkedBorderColor = p.on,
            uncheckedThumbColor = p.ink, uncheckedTrackColor = p.paper, uncheckedBorderColor = p.ink))
    }
}

@Composable
private fun Choice(p: Palette, label: String, value: String, modifier: Modifier = Modifier,
                   choices: Map<String, String>, select: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(dialogFieldShape).background(p.soft)
            .clickable(role = Role.Button) { open = true }.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, fontSize = 14.sp)
            Spacer(Modifier.weight(1f))
            Text(value, Modifier.widthIn(max = 120.dp), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text("▾", fontSize = 16.sp)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.background(p.paper)) {
            choices.forEach { (key, name) ->
                DropdownMenuItem(text = { Text(name, color = p.ink) }, onClick = { open = false; select(key) },
                    trailingIcon = { if (value == name) ControlIcon(Control.CHECK, p.ink, 18.dp) })
            }
        }
    }
}

@Composable
internal fun AlertSettings(options: Options, initial: AlertKind, overlayAllowed: Boolean,
                          manageOverlay: () -> Unit, active: Boolean, dismiss: () -> Unit) {
    val app = LocalContext.current.applicationContext
    val dark = if (options.night == -1) isSystemInDarkTheme() else options.night == 1
    val p = palette(options.pet, dark, options.hue.toFloat().takeIf { options.custom })
    var kind by rememberSaveable { mutableStateOf(initial) }
    var drafts by rememberSaveable { mutableStateOf(AlertKind.values().map { app.profile(it) }.toTypedArray()) }
    val pref = drafts[kind.ordinal]
    val audio = remember { AlertAudio(app) }
    var playing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var reading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun stop() { audio.stop(); playing = false }
    fun update(value: AlertProfile) {
        stop()
        error = ""
        drafts = drafts.copyOf().also { it[kind.ordinal] = value }
    }
    DisposableEffect(audio) { onDispose { audio.stop() } }
    LaunchedEffect(active) { if (!active) stop() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            reading = true
            try {
                val name = withContext(Dispatchers.IO) {
                    require(uri.scheme == "content")
                    val check = MediaPlayer()
                    try {
                        check.setDataSource(app, uri)
                        check.prepare()
                        require(check.duration > 0 && check.videoWidth == 0)
                    } finally { check.release() }
                    val resolver = app.contentResolver
                    val display = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { if (it.moveToFirst()) it.getString(0) else null }
                    display ?: "本地音频"
                }
                update(pref.copy(tone = uri.toString(), fileName = name))
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                error = "无法读取这段音频，请换一个本地文件。"
            } finally { reading = false }
        }
    }
    val scheme = if (dark) darkColorScheme() else lightColorScheme()
    MaterialTheme(colorScheme = scheme.copy(surface = p.paper, onSurface = p.ink, primary = p.ink)) {
        ThemedDialog(p, options.pet, "提醒方式", "保存设置", dismiss, {
            stop()
            val saved = drafts.toList()
            val needed = saved.map { it.tone }.filter { it.startsWith("content://") }.toSet()
            val resolver = app.contentResolver
            val before = AlertKind.values().map { app.profile(it).tone }.toSet()
            val added = mutableListOf<String>()
            fun release(tone: String) {
                try { resolver.releasePersistableUriPermission(android.net.Uri.parse(tone), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                catch (_: SecurityException) { /* Provider or grant no longer available. */ }
            }
            try {
                for (tone in needed - before) {
                    resolver.takePersistableUriPermission(android.net.Uri.parse(tone), Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    added.add(tone)
                }
                app.saveProfiles(saved)
                (before - needed).filter { it.startsWith("content://") }.forEach { release(it) }
                dismiss()
            } catch (_: SecurityException) {
                added.forEach { release(it) }
                kind = AlertKind.values().first { drafts[it.ordinal].tone in needed - before - added }
                error = "无法保存此音频的读取权限，请换一个本地文件。"
            }
        }, enabled = !reading) {
            Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AlertKind.values().toList().chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { item ->
                            val chosen = kind == item
                            val ink = if (chosen) p.on else p.ink
                            Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(dialogFieldShape)
                                .background(if (chosen) p.accent else p.soft)
                                .selectable(chosen, enabled = !reading, role = Role.Tab) {
                                    stop(); error = ""; kind = item
                                }.padding(4.dp), horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically) {
                                if (LocalDensity.current.fontScale < 1.4f) {
                                    when (item) {
                                        AlertKind.SCREEN -> ControlIcon(Control.BELL, ink, 20.dp)
                                        AlertKind.HABIT -> ControlIcon(Control.HABIT, ink, 20.dp)
                                        AlertKind.COUNTDOWN -> TimerIcon(TimerKind.COUNTDOWN, ink, 21.dp)
                                        AlertKind.POMODORO -> TimerIcon(TimerKind.POMODORO, ink, 21.dp)
                                    }
                                    Spacer(Modifier.width(6.dp))
                                }
                                Text(item.label, fontSize = 15.sp, color = ink,
                                    fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal)
                            }
                        }
                    }
                }
            }
            if (reading) Text("正在读取音频…") else {
                ToggleRow(p, "振动", pref.vibrate) { update(pref.copy(vibrate = it)) }
                ToggleRow(p, "铃声", pref.sound) { update(pref.copy(sound = it)) }
                if (pref.sound) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Choice(p, "曲目", tones[pref.tone] ?: pref.fileName, Modifier.weight(1f),
                            tones + ("file" to "选择本地音频…")) {
                            if (it == "file") {
                                stop()
                                try { picker.launch(arrayOf("audio/*")) }
                                catch (_: android.content.ActivityNotFoundException) { error = "未找到文件选择器。" }
                            } else update(pref.copy(tone = it, fileName = ""))
                        }
                        Row(Modifier.heightIn(min = 48.dp).clip(dialogFieldShape).background(p.ink)
                            .clickable(role = Role.Button, enabled = active) {
                                if (playing) stop() else {
                                    error = ""
                                    playing = true
                                    audio.play(pref, preview = true) { ok ->
                                        playing = false
                                        if (!ok) error = "无法试听，请重新选择铃声。"
                                    }
                                }
                            }.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            ControlIcon(if (playing) Control.PAUSE else Control.PLAY, p.paper, 18.dp)
                            Text(if (playing) "停止" else "试听", color = p.paper, fontSize = 14.sp)
                        }
                    }
                    Choice(p, "响铃时长", lengths.getValue(pref.seconds), choices = lengths.mapKeys { it.key.toString() }) {
                        update(pref.copy(seconds = it.toInt()))
                    }
                }
                if (error.isNotEmpty()) Text(error, color = scheme.error, fontSize = 14.sp)
                ToggleRow(p, "悬浮弹框", pref.overlay) { update(pref.copy(overlay = it)) }
                if (pref.overlay && !overlayAllowed) {
                    Text("跨应用显示需要悬浮窗权限，去授权 ›", Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .clickable(role = Role.Button, onClick = manageOverlay).padding(vertical = 10.dp),
                        color = p.ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                }
                Choice(p, "稍后提醒", delays.getValue(pref.snooze), choices = delays.mapKeys { it.key.toString() }) {
                    update(pref.copy(snooze = it.toInt()))
                }
                Text(if (kind == AlertKind.SCREEN) "应用内始终显示用屏提醒，息屏后重置。"
                    else "稍后提醒只会再次提醒，不改变任务进度。",
                    color = p.ink, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
