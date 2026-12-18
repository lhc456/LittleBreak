package org.littlebreak.app

import android.animation.ValueAnimator
import android.app.PendingIntent
import android.content.Context
import android.content.res.Configuration
import android.view.Gravity
import android.widget.RemoteViews
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider

private const val ENTER_MS = 240
private const val EXIT_MS = 520
private const val ACK_LABEL = "知道了"
private const val PAUSE_LABEL = "今天不再提醒"

@Composable
internal fun BreakBanner(
    show: Boolean, prefs: Options, acknowledge: () -> Unit, mute: (() -> Unit)?, snooze: Int = 0,
    later: () -> Unit = {}, task: TaskAlert? = null
) {
    val visibility = remember { MutableTransitionState(false) }
    visibility.targetState = show
    if (!show && !visibility.currentState && visibility.isIdle) return
    // A separate app window keeps the reminder above editors as well as all tabs.
    Dialog(onDismissRequest = acknowledge, properties = DialogProperties(
        usePlatformDefaultWidth = false, dismissOnClickOutside = false
    )) {
        val window = (LocalView.current.parent as DialogWindowProvider).window
        SideEffect {
            window.setGravity(Gravity.TOP)
            window.setDimAmount(.18f)
        }
        BannerCard(visibility, prefs, acknowledge, mute, snooze, later, task)
    }
}

@Composable
internal fun BannerCard(
    visibility: MutableTransitionState<Boolean>, prefs: Options,
    acknowledge: () -> Unit, mute: (() -> Unit)?, snooze: Int = 0,
    later: () -> Unit = {}, task: TaskAlert? = null
) {
    val dark = if (prefs.night == -1) isSystemInDarkTheme() else prefs.night == 1
    val colors = palette(prefs.pet, dark, prefs.hue.toFloat().takeIf { prefs.custom })
    val show = visibility.targetState
    val ack = if (task == null) ACK_LABEL else "停止提醒"
    val secondary = if (snooze > 0) "$snooze 分钟后提醒" else PAUSE_LABEL
    val secondAction = if (snooze > 0) later else mute
    val motion = ValueAnimator.areAnimatorsEnabled()
    AnimatedVisibility(
        visibleState = visibility,
        enter = if (motion) slideInVertically(tween(ENTER_MS, easing = LinearOutSlowInEasing)) { -it / 2 } +
            fadeIn(tween(ENTER_MS)) else EnterTransition.None,
        exit = if (motion) slideOutVertically(tween(EXIT_MS, easing = CubicBezierEasing(.4f, 0f, .6f, 1f))) { -it * 2 / 3 } +
            fadeOut(tween(EXIT_MS - 70, delayMillis = 70, easing = LinearEasing)) else ExitTransition.None
    ) {
        val shape = RoundedCornerShape(26.dp)
        val wideText = LocalDensity.current.fontScale > 1.35f
        Column(Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(12.dp)
            .shadow(10.dp, shape).background(
                Brush.verticalGradient(listOf(colors.soft, colors.paper)), shape)
            .border(1.dp, colors.wash, shape).verticalScroll(rememberScrollState()).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
                liveRegion = LiveRegionMode.Polite
            }, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(56.dp).background(colors.paper, RoundedCornerShape(19.dp)),
                    contentAlignment = Alignment.Center) {
                    Image(painterResource(thumbnails[prefs.pet]), null, Modifier.size(49.dp))
                }
                Column(Modifier.weight(1f).padding(horizontal = 11.dp)) {
                    Text(task?.message ?: "已连续用屏 ${prefs.minutes} 分钟", fontSize = 13.sp,
                        color = colors.ink.copy(alpha = .82f))
                    Text(task?.title ?: prefs.prompt, fontSize = 21.sp, fontWeight = FontWeight.Bold,
                        lineHeight = 27.sp, color = colors.ink)
                }
                if (!wideText && prefs.prompt.length <= 8) Canvas(Modifier.size(32.dp)) {
                    fun sparkle(x: Float, y: Float, r: Float) {
                        drawPath(Path().apply {
                            moveTo(x, y - r)
                            quadraticBezierTo(x, y, x + r * .75f, y)
                            quadraticBezierTo(x, y, x, y + r)
                            quadraticBezierTo(x, y, x - r * .75f, y)
                            quadraticBezierTo(x, y, x, y - r)
                        }, colors.accent)
                    }
                    sparkle(size.width * .38f, size.height * .60f, size.width * .38f)
                    sparkle(size.width * .82f, size.height * .22f, size.width * .18f)
                }
            }
            if (wideText || secondAction == null) {
                BannerAction(Modifier.fillMaxWidth(), ack, colors.accent, colors.on, show, acknowledge)
                if (secondAction != null) BannerAction(Modifier.fillMaxWidth(), secondary, colors.soft, colors.ink, show, secondAction)
            } else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BannerAction(Modifier.weight(.46f), ack, colors.accent, colors.on, show, acknowledge)
                BannerAction(Modifier.weight(.54f), secondary, colors.soft, colors.ink, show, secondAction)
            }
            if (mute != null && snooze > 0)
                BannerAction(Modifier.fillMaxWidth(), PAUSE_LABEL, colors.paper, colors.ink, show, mute)
        }
    }
}

@Composable
private fun BannerAction(
    modifier: Modifier, label: String, fill: Color, ink: Color, enabled: Boolean, onClick: () -> Unit
) {
    Box(modifier.clip(RoundedCornerShape(24.dp)).background(fill)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .heightIn(min = 48.dp).padding(4.dp), contentAlignment = Alignment.Center) {
        Text(label, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = ink, textAlign = TextAlign.Center)
    }
}

// SystemUI hosts the compact card. No window permission or animation loop is needed.
internal fun Context.reminderNotification(prefs: Options, ack: PendingIntent, pause: PendingIntent): RemoteViews {
    val dark = when (prefs.night) {
        0 -> false
        1 -> true
        else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }
    val colors = palette(prefs.pet, dark, prefs.hue.toFloat().takeIf { prefs.custom })
    return RemoteViews(packageName, R.layout.notification_break).apply {
        setImageViewResource(R.id.pet, thumbnails[prefs.pet])
        setTextViewText(R.id.prompt, prefs.prompt)
        setTextViewText(R.id.elapsed, "已连续用屏 ${prefs.minutes} 分钟")
        setInt(R.id.ackFill, "setColorFilter", colors.accent.toArgb())
        setInt(R.id.pauseFill, "setColorFilter", colors.soft.toArgb())
        setTextViewText(R.id.ack, ACK_LABEL)
        setTextViewText(R.id.pause, PAUSE_LABEL)
        setTextColor(R.id.ack, colors.on.toArgb())
        setTextColor(R.id.pause, colors.ink.toArgb())
        setOnClickPendingIntent(R.id.ack, ack)
        setOnClickPendingIntent(R.id.pause, pause)
    }
}
