package org.littlebreak.app

import android.app.NotificationManager
import android.content.Context
import android.media.*
import android.net.Uri
import android.os.*
import android.provider.Settings
import kotlinx.coroutines.*

internal val tones = linkedMapOf("dew" to "晨露", "breeze" to "清风", "morning" to "晴日",
    "alarm" to "系统闹钟", "notification" to "系统通知")

internal fun Context.profile(kind: AlertKind): AlertProfile {
    val d = kind.defaults()
    val key = kind.name
    return with(getSharedPreferences("alerts", Context.MODE_PRIVATE)) {
        AlertProfile(getBoolean("$key.vibrate", d.vibrate), getBoolean("$key.sound", d.sound),
            getString("$key.tone", null) ?: d.tone, getString("$key.file", null).orEmpty(),
            getInt("$key.seconds", d.seconds).takeIf { it in lengths } ?: d.seconds,
            getBoolean("$key.overlay", d.overlay), getInt("$key.snooze", d.snooze).takeIf { it in delays } ?: d.snooze)
    }
}

internal fun Context.saveProfiles(profiles: List<AlertProfile>) {
    val edit = getSharedPreferences("alerts", Context.MODE_PRIVATE).edit()
    AlertKind.values().forEach { kind ->
        val key = kind.name
        val p = profiles[kind.ordinal]
        edit.putBoolean("$key.vibrate", p.vibrate).putBoolean("$key.sound", p.sound)
            .putString("$key.tone", p.tone).putString("$key.file", p.fileName)
            .putInt("$key.seconds", p.seconds).putBoolean("$key.overlay", p.overlay)
            .putInt("$key.snooze", p.snooze)
    }
    edit.apply()
}

internal fun Context.interruptions() = getSystemService(NotificationManager::class.java)
    .currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL

private val alarmAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()

@Suppress("DEPRECATION")
internal fun Context.pulse(short: Boolean) {
    val effect = if (short) VibrationEffect.createOneShot(160, VibrationEffect.DEFAULT_AMPLITUDE)
        else VibrationEffect.createWaveform(longArrayOf(0, 240, 140, 240), -1)
    getSystemService(Vibrator::class.java).vibrate(effect, alarmAttributes)
}

// Only open local resources or user-selected documents. Slow providers never block the UI.
internal class AlertAudio(context: Context) {
    private val app = context.applicationContext
    private var player: MediaPlayer? = null
    private var job: Job? = null

    fun stop() {
        job?.cancel()
        job = null
        player?.release()
        player = null
    }

    fun play(p: AlertProfile, preview: Boolean = false, ended: (Boolean) -> Unit) {
        stop()
        job = CoroutineScope(Dispatchers.Main).launch {
            val next = MediaPlayer()
            try {
                suspend fun prepare(tone: String) = withContext(Dispatchers.IO) {
                    next.reset()
                    next.setAudioAttributes(alarmAttributes)
                    val raw = when (tone) {
                        "morning" -> R.raw.morning
                        "breeze" -> R.raw.breeze
                        else -> R.raw.dew
                    }
                    val uri = when {
                        tone.startsWith("content://") -> Uri.parse(tone)
                        tone == "alarm" -> Settings.System.DEFAULT_ALARM_ALERT_URI
                        tone == "notification" -> Settings.System.DEFAULT_NOTIFICATION_URI
                        else -> Uri.parse("android.resource://" + app.packageName + "/" + raw)
                    }
                    next.setDataSource(app, uri)
                    next.prepare()
                    require(next.duration > 0)
                }
                try { prepare(p.tone) } catch (e: Exception) {
                    if (preview || e is CancellationException) throw e
                    prepare("dew")
                }
                ensureActive()
                next.setWakeMode(app, PowerManager.PARTIAL_WAKE_LOCK)
                next.isLooping = !preview && p.seconds != 0
                next.setOnCompletionListener { if (player === it) { stop(); ended(true) } }
                next.setOnErrorListener { mp, _, _ ->
                    if (player === mp) { stop(); ended(false) }
                    true
                }
                next.start()
                player = next
            } catch (e: Exception) {
                next.release()
                if (isActive) ended(false)
                return@launch
            }
            val duration = if (preview) 8 else p.seconds
            if (duration > 0) {
                delay(duration * 1000L)
                if (player === next) { stop(); ended(true) }
            }
        }
    }
}
