package org.littlebreak.app

import android.os.SystemClock
import android.view.Window
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.core.graphics.PathParser
import androidx.core.view.WindowCompat
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun ReminderHome(
    prefs: Options, session: Session?, visible: Boolean, model: HomeModel, window: Window,
    failure: Boolean, blocked: Boolean, runningTimers: Int, onToggle: () -> Unit,
    onDay: () -> Unit, onAlerts: () -> Unit, onEdit: () -> Unit, onPermission: () -> Unit
) {
    val night = when (prefs.night) { 0 -> false; 1 -> true; else -> isSystemInDarkTheme() }
    var hue by remember(prefs.hue) { mutableStateOf(prefs.hue.toFloat()) }
    val colors = palette(prefs.pet, night, if (prefs.custom) hue else null)
    val active = session != null
    val muted = session?.muted == true
    val alerting = session?.alerting == true
    val diary = prefs.pet == 2
    SideEffect {
        window.statusBarColor = colors.sky.toArgb()
        window.navigationBarColor = colors.paper.toArgb()
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !night
            isAppearanceLightNavigationBars = !night
        }
    }
    val center = Alignment.CenterHorizontally
    val headerInset = if (LocalDensity.current.fontScale > 1.25f) 58.dp else 36.dp
    HomeLayout(colors.paper, headerInset,
        header = {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(colors.sky, colors.wash)))) {
                HomeScene(scene(prefs.pet, night, active && !muted), headerInset)
                Row(Modifier.fillMaxWidth().padding(18.dp, 5.dp, 16.dp, 0.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("歇会儿 ✿", color = colors.ink, fontSize = 23.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f))
                    AlertButton(colors, LocalDensity.current.fontScale <= 1.2f, onAlerts)
                    val label = if (night) "切换到浅色" else "切换到深色"
                    Box(Modifier.size(48.dp).clip(CircleShape).background(colors.paper.copy(alpha = .8f))
                        .clickable(onClickLabel = label) { model.night(!night) }
                        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
                        Text(if (night) "☀" else "☾", color = colors.ink, fontSize = 24.sp)
                    }
                }
            }
        },
        controls = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = center) {
                Spacer(Modifier.height(4.dp))
                Box {
                    // Draw the notebook behind the controls without changing their measured size.
                    if (diary) {
                        val card = RoundedCornerShape(20.dp)
                        Box(Modifier.matchParentSize().padding(horizontal = 12.dp).padding(top = 8.dp)
                            .background(colors.ink, card).padding(end = 3.dp, bottom = 4.dp)
                            .background(colors.paper, card).border(2.dp, colors.ink, card))
                    }
                    Column(Modifier.fillMaxWidth().padding(start = 25.dp, end = 25.dp, top = 22.dp, bottom = 14.dp),
                        horizontalAlignment = center, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val title = when {
                            !active -> "提醒已关闭"
                            muted -> "今天不再提醒"
                            alerting -> "本轮计时结束"
                            session?.dueAt == null -> "本轮已清零"
                            else -> "距离下次提醒"
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Bar(colors); Text(title, color = colors.ink, fontSize = 15.sp); Bar(colors)
                        }
                        val due = session?.dueAt
                        if (due != null || alerting) Digits(due ?: 0L, colors.ink, visible)
                        else Box(Modifier.heightIn(min = 65.dp), contentAlignment = Alignment.Center) {
                            val label = when {
                                muted -> "明天解锁后重新计时"
                                active -> "解锁后重新计时"
                                else -> "好好放松吧"
                            }
                            Text(label, color = colors.ink, textAlign = TextAlign.Center,
                                fontSize = if (muted) 19.sp else 29.sp,
                                fontWeight = FontWeight.Bold)
                        }
                        Box(Modifier.clip(RoundedCornerShape(24.dp)).background(colors.soft)
                            .clickable(onClickLabel = "修改提醒") { onEdit() }
                            .heightIn(min = 48.dp).padding(16.dp, 10.dp), contentAlignment = Alignment.Center) {
                            Text("每 ${prefs.minutes} 分钟 · ${prefs.prompt}  ›", color = colors.ink,
                                textAlign = TextAlign.Center, fontSize = 15.sp)
                        }
                        val radius = RoundedCornerShape(if (diary) 15.dp else 30.dp)
                        val outline = if (diary) colors.ink else colors.edge
                        if (alerting) Spacer(Modifier.height(58.dp))
                        else Box(Modifier.fillMaxWidth().background(outline, radius).padding(bottom = 4.dp)) {
                            Row(Modifier.fillMaxWidth().clip(radius).background(colors.accent)
                                .then(if (diary) Modifier.border(2.dp, outline, radius) else Modifier)
                                .clickable(role = Role.Button, onClick = when {
                                    active -> onDay
                                    else -> onToggle
                                })
                                .heightIn(min = 54.dp).padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                Canvas(Modifier.size(19.dp)) {
                                    drawCircle(colors.on, style = Stroke(2.dp.toPx()), radius = 8.dp.toPx())
                                    if (active && !muted) {
                                        for (x in listOf(7.dp, 12.dp)) {
                                            drawLine(colors.on, Offset(x.toPx(), 6.dp.toPx()),
                                                Offset(x.toPx(), 13.dp.toPx()), 2.dp.toPx())
                                        }
                                    }
                                    else drawPath(Path().apply {
                                        moveTo(size.width*.4f, size.height*.28f)
                                        lineTo(size.width*.73f, size.height*.5f)
                                        lineTo(size.width*.4f, size.height*.72f)
                                        close()
                                    }, colors.on)
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(when {
                                    muted -> "现在恢复"
                                    active -> "今天不再提醒"
                                    else -> "开启提醒"
                                }, color = colors.on,
                                    fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            }
                        }
                        if (active) {
                            TextButton(onClick = onToggle) {
                                Text(if (runningTimers == 0) "关闭全部并退出" else "关闭用屏提醒", color = colors.ink)
                            }
                        }
                        if (failure) Text("设置未能保存，请检查手机存储空间", color = colors.ink)
                        if (blocked) Text("通知未开启，点这里去系统设置", color = colors.ink,
                            modifier = Modifier.clickable(onClick = onPermission).padding(10.dp))
                    }
                    if (diary) Box(Modifier.align(Alignment.TopCenter).size(75.dp, 17.dp)
                        .background(Color(0xFFFFDD9D)))
                }
                Text(if (muted) "今天的剩余时间都不会打扰你" else "息屏即清零 · 解锁后从头计时", color = colors.ink.copy(alpha = .8f),
                    fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                // Share a single touch-sized slot so selecting a custom hue never moves the theme row.
                if (prefs.custom) {
                    Box(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 25.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(10.dp)
                            .background(Brush.horizontalGradient((0..6).map { Color.hsl(it*60f,.8f,.7f) }), CircleShape))
                        Slider(value = hue, onValueChange = { hue = it }, valueRange = 0f..359f,
                            onValueChangeFinished = { model.tint(hue.roundToInt()) },
                            colors = SliderDefaults.colors(thumbColor = colors.accent,
                                activeTrackColor = Color.Transparent, inactiveTrackColor = Color.Transparent),
                            modifier = Modifier.semantics { contentDescription = "自选主色调" })
                    }
                } else Canvas(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 22.dp)) {
                    drawLine(colors.ink.copy(alpha = .28f), Offset(0f, size.height / 2), Offset(size.width, size.height / 2),
                        strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 7f)))
                }
                Row(Modifier.padding(horizontal = 15.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    pets.forEachIndexed { index, name ->
                        val chosen = index == if (prefs.custom) 3 else prefs.pet
                        val shape = RoundedCornerShape(if (diary) 12.dp else 18.dp)
                        Box(Modifier.weight(1f).clip(shape).background(if (chosen) colors.soft else colors.paper)
                            .then(if (chosen) Modifier.border(1.dp, colors.ink, shape) else Modifier)
                            .semantics { selected = chosen }
                            .clickable(role = Role.Button) { model.theme(index) }.padding(vertical = 6.dp)) {
                            Column(Modifier.fillMaxWidth(), horizontalAlignment = center) {
                                Image(painterResource(thumbnails[index]), null, Modifier.size(43.dp, 38.dp))
                                BoxWithConstraints {
                                    val labelSize = minOf(13f, maxWidth.value / (4.3f * LocalDensity.current.fontScale))
                                    Text(name, fontSize = labelSize.sp, color = colors.ink,
                                        textAlign = TextAlign.Center,
                                        fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal)
                                }
                            }
                            if (chosen) Text("✓", color = colors.paper, fontSize = 11.sp,
                                modifier = Modifier.align(Alignment.TopEnd).padding(end = 3.dp)
                                    .background(colors.ink, CircleShape).padding(horizontal = 3.dp))
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    )
}

@Composable
private fun HomeScene(resource: Int, headerInset: Dp) {
    val image = ImageBitmap.imageResource(resource)
    // Extend the scenery at the edges when space is tight, keeping the pet in proportion.
    val scenery = remember(image) { ShaderBrush(ImageShader(image, tileModeX = TileMode.Clamp)) }
    Canvas(Modifier.padding(top = headerInset).fillMaxSize()) {
        val scale = size.height / image.height
        val width = size.width / scale
        val left = (image.width - width) / 2f
        withTransform({
            scale(scale, scale, Offset.Zero)
            translate(-left, 0f)
        }) {
            drawRect(scenery, topLeft = Offset(left, 0f), size = Size(width, image.height.toFloat()))
        }
    }
}

// Measure the controls first. Use the remaining height for the illustration,
// retaining scrolling for short windows, long reminders and large fonts.
@Composable
private fun HomeLayout(
    paper: Color, headerInset: Dp, header: @Composable () -> Unit, controls: @Composable () -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxSize().background(paper), contentAlignment = Alignment.TopCenter) {
        val viewport = constraints.maxHeight
        Layout(
            content = { header(); controls() },
            modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState())
        ) { children, bounds ->
            val body = children[1].measure(bounds.copy(minHeight = 0))
            val fullHeight = headerInset.roundToPx() + (bounds.maxWidth * 216f / 360f).roundToInt()
            val minHeight = (headerInset + 120.dp).roundToPx().coerceAtMost(fullHeight)
            val height = (viewport - body.height).coerceIn(minHeight, fullHeight)
            val hero = children[0].measure(Constraints.fixed(bounds.maxWidth, height))
            layout(bounds.maxWidth, hero.height + body.height) {
                hero.placeRelative(0, 0)
                body.placeRelative(0, hero.height)
            }
        }
    }
}

@Composable
private fun Bar(colors: Palette) {
    Box(Modifier.padding(horizontal = 10.dp).size(18.dp, 2.dp).background(colors.edge.copy(alpha = .65f)))
}

@Composable
private fun Digits(due: Long, ink: Color, visible: Boolean) {
    fun left() = ((due - SystemClock.elapsedRealtime() + 999L) / 1000L).coerceAtLeast(0)
    var seconds by remember(due, visible) { mutableStateOf(left()) }
    LaunchedEffect(due, visible) {
        if (visible) while (seconds > 0) {
            delay((due - SystemClock.elapsedRealtime()).coerceAtLeast(0) % 1000 + 12)
            seconds = left()
        }
    }
    val text = String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
    ClockDigits(text, ink, Modifier.size(if (text.length == 5) 207.dp else 248.dp, 65.dp)
        .semantics { contentDescription = "倒计时 $text" })
}

@Composable
internal fun ClockDigits(text: String, ink: Color, modifier: Modifier) {
    val paths = remember { digitPaths.map { PathParser.createPathFromPathData(it).asComposePath() } }
    Canvas(modifier) {
        val width = 45 * text.length - 20 * text.count { it == ':' } + 2
        val scale = minOf(size.width / width, size.height / 65)
        withTransform({
            translate(top = (size.height - 65 * scale) / 2)
            scale(scale, scale, Offset.Zero)
        }) {
            var x = 2f
            for (ch in text) {
                if (ch == ':') {
                    drawCircle(ink, 5.5f, Offset(x+10f, 22f))
                    drawCircle(ink, 5.5f, Offset(x+10f, 43f))
                    x += 25f
                } else {
                    translate(x, 2f) { drawPath(paths[ch-'0'], ink, style = Stroke(10f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
                    x += 45f
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun EditReminder(
    prefs: Options, model: HomeModel, overlayAllowed: Boolean,
    manageOverlay: () -> Unit, onDismiss: () -> Unit
) {
    var minutes by rememberSaveable { mutableStateOf(prefs.minutes.toString()) }
    var message by rememberSaveable { mutableStateOf(prefs.prompt) }
    val valid = (minutes.toIntOrNull() ?: 0) in 1..180 && message.isNotBlank()
    val dark = if (prefs.night < 0) isSystemInDarkTheme() else prefs.night == 1
    val p = palette(prefs.pet, dark, if (prefs.custom) prefs.hue.toFloat() else null)
    val scheme = if (dark) darkColorScheme() else lightColorScheme()
    MaterialTheme(colorScheme = scheme.copy(primary = p.ink, surface = p.paper, onSurface = p.ink,
        onSurfaceVariant = p.ink, surfaceTint = p.paper)) {
        ThemedDialog(p, prefs.pet, "提醒设置", "保存设置", onDismiss, enabled = valid,
            confirm = {
                model.timing(minutes.toInt(), message.trim())
                onDismiss()
            }) {
            OutlinedTextField(value = minutes, onValueChange = { v ->
                if (v.length <= 3 && v.all { it in '0'..'9' }) minutes = v
            }, modifier = Modifier.fillMaxWidth(), shape = dialogFieldShape,
                label = { Text("提醒间隔（分钟）") }, singleLine = true,
                isError = minutes.toIntOrNull() !in 1..180,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            if (minutes.toIntOrNull() !in 1..180) {
                Text("请输入 1 到 180 分钟", color = MaterialTheme.colorScheme.error)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15, 20, 30, 45).forEach { value ->
                    val chosen = minutes.toIntOrNull() == value
                    TextButton(onClick = { minutes = value.toString() },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics {
                            selected = chosen
                            contentDescription = "$value 分钟"
                        }, contentPadding = PaddingValues(4.dp),
                        colors = ButtonDefaults.textButtonColors(
                            containerColor = if (chosen) p.ink else p.soft,
                            contentColor = if (chosen) p.paper else p.ink)) {
                        Text(value.toString(), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            OutlinedTextField(value = message, onValueChange = { if (it.length <= 24) message = it },
                modifier = Modifier.fillMaxWidth(), shape = dialogFieldShape,
                label = { Text("提醒内容") }, singleLine = true, isError = message.isBlank())
            if (message.isBlank()) Text("请输入提醒内容", color = MaterialTheme.colorScheme.error)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ControlIcon(Control.MOON, p.ink, 18.dp)
                Text("息屏即清零，解锁后从完整间隔开始。", style = MaterialTheme.typography.bodySmall)
            }
            Row(
                Modifier.fillMaxWidth().clip(dialogFieldShape).background(p.soft)
                    .clickable(role = Role.Button, onClick = manageOverlay)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("跨应用悬浮提醒", fontWeight = FontWeight.Bold, color = p.ink)
                    Text(if (overlayAllowed) "系统已授权 · 在「提醒方式」中可为各功能单独开关。"
                        else "当前仅发通知。在系统设置中选择「歇会儿」，允许显示在其他应用上层。",
                        style = MaterialTheme.typography.bodySmall, color = p.ink)
                }
                Text(if (overlayAllowed) "管理 ›" else "去授权 ›",
                    color = p.ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
            if (valid && prefs.minutes != minutes.toIntOrNull()) {
                Text("保存后将按新间隔重新计时。", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
