package org.littlebreak.app

import android.os.SystemClock
import android.view.Window
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.core.view.WindowCompat
import kotlinx.coroutines.delay

@Composable
internal fun TimerPage(
    options: Options, window: Window, visible: Boolean, store: TimerStore, timers: List<Timer>,
    canNotify: Boolean, exact: Boolean, onBack: () -> Unit,
    targetId: String?, onTargetHandled: () -> Unit,
    askNotifications: () -> Unit, settings: (Boolean) -> Unit, onAlerts: (AlertKind) -> Unit
) {
    val dark = if (options.night == -1) isSystemInDarkTheme() else options.night == 1
    val p = palette(options.pet, dark, if (options.custom) options.hue.toFloat() else null)
    SideEffect {
        window.statusBarColor = p.sky.toArgb()
        window.navigationBarColor = p.paper.toArgb()
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
    BackHandler(onBack = onBack)
    var filter by rememberSaveable { mutableStateOf<TimerKind?>(null) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var removing by rememberSaveable { mutableStateOf<String?>(null) }
    var resetting by rememberSaveable { mutableStateOf<String?>(null) }
    val shown = timers.filter { filter == null || it.kind == filter }
    val list = rememberLazyListState()
    var scrollToTop by remember { mutableStateOf(false) }
    LaunchedEffect(targetId, filter, scrollToTop, shown.firstOrNull()?.id) {
        if (targetId != null) {
            val index = shown.indexOfFirst { it.id == targetId }
            if (index < 0 && timers.any { it.id == targetId }) {
                filter = null
                return@LaunchedEffect
            }
            if (index >= 0) list.scrollToItem(index)
            onTargetHandled()
        } else if (scrollToTop) {
            list.scrollToItem(0)
            scrollToTop = false
        }
    }
    fun add(config: TimerConfig) {
        if (filter != null) filter = config.kind
        store.add(config)
        scrollToTop = true
    }
    val base = if (dark) darkColorScheme() else lightColorScheme()
    MaterialTheme(colorScheme = base.copy(primary = p.ink, surface = p.paper, onSurface = p.ink,
        onSurfaceVariant = p.ink, surfaceTint = p.paper)) {
        Box(Modifier.fillMaxSize().background(p.paper), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.fillMaxWidth().height(275.dp)
                .background(Brush.verticalGradient(listOf(p.sky, p.paper))))
            Column(Modifier.widthIn(max = 540.dp).fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(20.dp, 8.dp, 20.dp, 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("计时器", color = p.ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    AlertButton(p) {
                        onAlerts(if (filter == TimerKind.COUNTDOWN) AlertKind.COUNTDOWN else AlertKind.POMODORO)
                    }
                    Button(onClick = { editing = "" }, shape = CircleShape,
                        modifier = Modifier.heightIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = p.accent, contentColor = p.on)) {
                        ControlIcon(Control.PLUS, p.on, 20.dp)
                        Text("添加", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
                TimerChoices(p, filter, true, Modifier.padding(horizontal = 18.dp)) {
                    filter = it
                    scrollToTop = true
                }
                LazyColumn(Modifier.fillMaxWidth(), state = list,
                    contentPadding = PaddingValues(18.dp, 16.dp, 18.dp, 24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(shown, key = { it.id }) { timer ->
                        TimerCard(timer, p, dark, visible,
                            toggle = {
                                if (!timer.running && timer.kind != TimerKind.STOPWATCH && !canNotify)
                                    askNotifications()
                                store.change(timer.id) { item, now -> item.toggle(now) }
                            },
                            reset = { resetting = timer.id },
                            edit = { editing = timer.id },
                            duplicate = { add(timer.config.copy(name = timer.config.name.take(17) + " 副本")) },
                            delete = { removing = timer.id })
                    }
                    item {
                        val active = timers.count { it.running }
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Image(painterResource(thumbnails[options.pet]), null, Modifier.size(47.dp, 42.dp))
                            Text(when {
                                shown.isEmpty() -> "还没有${filter?.label ?: "计时器"}，点右上角添加"
                                active == 0 -> "可以同时计时，锁屏后也会继续"
                                else -> "共 $active 个计时器运行中 · 锁屏后继续"
                            }, fontSize = 14.sp, color = p.ink.copy(alpha = .84f), textAlign = TextAlign.Center)
                            if (timers.any { it.kind != TimerKind.STOPWATCH && it.running }) {
                                if (!canNotify) TextButton(onClick = { settings(false) }) {
                                    Text("到点通知已关闭，去开启 ›", textAlign = TextAlign.Center)
                                } else if (!exact) TextButton(onClick = { settings(true) }) {
                                    Text("后台提醒可能延迟，开启精确闹钟 ›", textAlign = TextAlign.Center)
                                }
                            }
                        }
                    }
                }
            }
        }
        editing?.let { id ->
            val previous = timers.find { it.id == id }
            TimerEditor(previous, filter ?: TimerKind.POMODORO, p, options.pet, dismiss = { editing = null }) { config ->
                if (previous == null) add(config)
                else store.change(id) { item, _ -> item.edit(config.distinctName(timers, exceptId = item.id)) }
                editing = null
            }
        }
        timers.find { it.id == removing || it.id == resetting }?.let { timer ->
            val delete = removing != null
            val verb = if (delete) "删除" else "重置"
            val dismiss = { removing = null; resetting = null }
            ThemedDialog(p, options.pet, "${verb}计时器？", verb, dismiss, destructive = true,
                confirm = {
                    store.change(timer.id) { item, _ -> if (delete) null else item.reset() }
                    dismiss()
                }) {
                Text(timer.config.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(if (delete) "计时器和当前进度将一并删除。" else "清除本次进度，保留计时设置。")
            }
        }
    }
}

@Composable
internal fun TimerChoices(
    p: Palette, current: TimerKind?, showAll: Boolean, modifier: Modifier = Modifier,
    choose: (TimerKind?) -> Unit
) {
    val options = (if (showAll) listOf(null) else emptyList()) + TimerKind.values().toList()
    BoxWithConstraints(modifier.fillMaxWidth()
        .background(p.paper.copy(alpha = .85f), RoundedCornerShape(22.dp)).padding(4.dp)) {
        val font = minOf(15f, (maxWidth.value / options.size - 16) / (3 * LocalDensity.current.fontScale))
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            options.forEach { kind ->
                val chosen = current == kind
                Box(Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp).clip(RoundedCornerShape(18.dp))
                    .background(if (chosen) p.ink else Color.Transparent)
                    .clickable(role = Role.Tab) { choose(kind) }
                    .semantics { selected = chosen }, contentAlignment = Alignment.Center) {
                    Text(kind?.label ?: "全部", fontSize = font.sp, textAlign = TextAlign.Center,
                        color = if (chosen) p.paper else p.ink,
                        fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun TimerCard(
    item: Timer, p: Palette, dark: Boolean, visible: Boolean,
    toggle: () -> Unit, reset: () -> Unit, edit: () -> Unit, duplicate: () -> Unit, delete: () -> Unit
) {
    val name = item.config.name
    var menu by remember { mutableStateOf(false) }
    var now by remember(item, visible) { mutableStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(item, visible) {
        if (visible && item.running) while (true) {
            delay(1000 - item.elapsed(now) % 1000)
            now = SystemClock.elapsedRealtime()
        }
    }
    val reading = item.read(now)
    val text = reading.formatted(item.kind == TimerKind.STOPWATCH || item.config.seconds >= 3600)
    val ready = !item.running && item.accumulated == 0L
    val button = when {
        item.running -> "暂停"
        item.finished -> "再来"
        ready -> "开始"
        else -> "继续"
    }
    val card = RoundedCornerShape(25.dp)
    val surface = if (dark) lerp(p.paper, p.soft, .53f) else lerp(p.paper, Color.White, .72f)
    Column(Modifier.fillMaxWidth().background(p.wash, card).padding(bottom = 3.dp)
        .background(surface, card)
        .border(if (item.running) 2.dp else 1.dp, if (item.running) p.accent else p.wash, card)
        .padding(16.dp, 12.dp, 12.dp, 16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).background(p.soft, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center) {
                TimerIcon(item.kind, Color(0xFF482F31))
            }
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(name, fontWeight = FontWeight.Bold, color = p.ink, fontSize = 18.sp)
                val prefix = if (name == item.kind.label || name.startsWith(item.kind.label + " ")) ""
                    else "${item.kind.label} · "
                Text(prefix + reading.status, color = p.ink.copy(alpha = .8f), fontSize = 13.sp)
            }
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.semantics {
                    contentDescription = "$name 更多操作"
                }) { ControlIcon(Control.MORE, p.ink) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    for ((title, action) in listOf("编辑" to edit, "复制" to duplicate, "删除" to delete)) {
                        DropdownMenuItem(text = { Text(title) }, onClick = { menu = false; action() })
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        val controls: @Composable () -> Unit = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(onClick = reset, enabled = !ready,
                    modifier = Modifier.semantics { contentDescription = "重置$name" }) {
                    ControlIcon(Control.RESET, if (ready) p.ink.copy(alpha = .32f) else p.ink)
                }
                val bg = if (item.running) p.soft else p.accent
                val fg = if (item.running) p.ink else p.on
                Row(Modifier.clip(CircleShape).background(bg)
                    .clickable(role = Role.Button, onClickLabel = "$button$name", onClick = toggle)
                    .heightIn(min = 48.dp).padding(horizontal = 15.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    ControlIcon(if (item.running) Control.PAUSE else Control.PLAY, fg, 20.dp)
                    Text(button, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = fg)
                }
            }
        }
        val digits = Modifier.padding(start = 3.dp, end = 6.dp).height(42.dp)
            .semantics { contentDescription = "$name $text" }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val fontScale = LocalDensity.current.fontScale
            if (maxWidth < 275.dp || (fontScale > 1.25f && maxWidth < 440.dp)) {
                Column(horizontalAlignment = Alignment.End) {
                    ClockDigits(text, p.ink, digits.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    controls()
                }
            } else Row(verticalAlignment = Alignment.CenterVertically) {
                ClockDigits(text, p.ink, digits.weight(1f))
                controls()
            }
        }
        reading.progress?.let { fraction ->
            Box(Modifier.padding(top = 14.dp, start = 3.dp, end = 5.dp).fillMaxWidth().height(6.dp)
                .clip(CircleShape).background(p.soft)) {
                Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(p.accent, CircleShape))
            }
        }
    }
}
