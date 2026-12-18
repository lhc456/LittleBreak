package org.littlebreak.app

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
import androidx.compose.ui.graphics.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.core.view.WindowCompat
import kotlinx.coroutines.delay
import java.time.LocalDate

@Composable
internal fun HabitPage(
    options: Options, window: Window, visible: Boolean, store: HabitStore, canNotify: Boolean, exact: Boolean,
    openToday: Boolean, handled: () -> Unit, back: () -> Unit, ask: () -> Unit, settings: (Boolean) -> Unit,
    onAlerts: () -> Unit, start: (Habit) -> Unit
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
    val habits by store.habits.collectAsState()
    var today by remember { mutableStateOf(LocalDate.now()) }
    LaunchedEffect(visible) {
        while (visible) {
            today = LocalDate.now()
            delay(1000L)
        }
    }
    var stats by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var archive by rememberSaveable { mutableStateOf<String?>(null) }
    var weeksAgo by rememberSaveable { mutableStateOf(0L) }
    val week = today.monday().minusWeeks(weeksAgo)
    val weekLabel = if (weeksAgo == 0L) "本周" else "该周"
    val active = habits.filterNot { it.archived }
    val pending = active.filter { it.pending(today) }.sortedBy { if (it.remindsOn(today)) it.reminder else 1440 }
    val done = active.count { today in it.history }
    val list = rememberLazyListState()
    var resetScroll by remember { mutableStateOf(false) }
    fun showStats(value: Boolean) {
        stats = value
        weeksAgo = 0
        resetScroll = true
    }
    LaunchedEffect(openToday, resetScroll) {
        if (openToday || resetScroll) {
            if (openToday) {
                stats = false
                weeksAgo = 0
                handled()
            }
            list.scrollToItem(0)
            resetScroll = false
        }
    }
    BackHandler { if (stats) showStats(false) else back() }
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val surface = if (dark) lerp(p.paper, p.soft, .53f) else lerp(p.paper, Color.White, .72f)
    MaterialTheme(colorScheme = base.copy(primary = p.ink, surface = p.paper, onSurface = p.ink,
        onSurfaceVariant = p.ink, surfaceTint = p.paper, onPrimary = p.paper)) {
        Box(Modifier.fillMaxSize().background(p.paper), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.fillMaxWidth().height(275.dp).background(Brush.verticalGradient(listOf(p.sky, p.paper))))
            Column(Modifier.widthIn(max = 540.dp).fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(20.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("习惯", color = p.ink, fontSize = 24.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f))
                    AlertButton(p, click = onAlerts)
                    Button(onClick = { editing = "" }, shape = CircleShape, modifier = Modifier.heightIn(min = 48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = p.accent, contentColor = p.on),
                        contentPadding = PaddingValues(horizontal = 16.dp)) {
                        ControlIcon(Control.PLUS, p.on, 20.dp)
                        Text("添加", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Box(Modifier.padding(horizontal = 18.dp)) {
                    HabitSwitch(p, listOf("今日", "统计"), stats, ::showStats)
                }
                LazyColumn(Modifier.fillMaxWidth(), state = list, contentPadding = PaddingValues(18.dp, 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (!stats) {
                        item {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${today.monthValue} 月 ${today.dayOfMonth} 日 · 周${WEEK[today.dayOfWeek.value - 1]}",
                                        fontSize = 14.sp, color = p.ink.copy(alpha = .8f))
                                    Text("已打卡 $done 项 · 待完成 ${pending.size} 项", color = p.ink,
                                        fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                }
                                Image(painterResource(thumbnails[options.pet]), null, Modifier.size(57.dp, 50.dp))
                            }
                        }
                        if (pending.isEmpty()) item {
                            Column(Modifier.fillMaxWidth().padding(vertical = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.size(64.dp).background(p.soft, CircleShape), contentAlignment = Alignment.Center) {
                                    ControlIcon(if (active.isEmpty()) Control.HABIT else Control.CHECK, p.ink, 32.dp)
                                }
                                Spacer(Modifier.height(12.dp))
                                Text(if (active.isEmpty()) "从一个小习惯开始" else "今天的习惯都完成了",
                                    color = p.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                                if (active.isEmpty()) Text("每天读 10 分钟，或每周运动 2 次", color = p.ink,
                                    modifier = Modifier.padding(vertical = 8.dp), textAlign = TextAlign.Center)
                                TextButton(onClick = { if (active.isEmpty()) editing = "" else showStats(true) }) {
                                    Text(if (active.isEmpty()) "添加习惯" else "查看统计")
                                }
                            }
                        }
                        items(pending, key = { "todo-" + it.id }) { habit ->
                            HabitCard(habit, p, surface, edit = { editing = habit.id }, archive = { archive = habit.id }) {
                                val reminder = when {
                                    habit.reminder == null -> "不提醒"
                                    habit.remindsOn(today) -> "今天 ${habit.reminder.clockText()} 提醒"
                                    else -> "今天不提醒"
                                }
                                Text(if (habit.perWeek == 0) reminder
                                    else "本周 ${habit.weekCount(today)}/${habit.perWeek} 次 · $reminder",
                                    color = p.ink, fontSize = 14.sp)
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (habit.minutes > 0) {
                                        OutlinedButton({ start(habit) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                            contentPadding = PaddingValues(4.dp), border = BorderStroke(1.dp, p.ink.copy(alpha = .45f))) {
                                            ControlIcon(Control.WATCH, p.ink, 20.dp)
                                            Spacer(Modifier.width(4.dp))
                                            Text("计时", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                        }
                                    }
                                    Button(onClick = {
                                        store.save(habit.check(LocalDate.now()))
                                    }, modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                        contentPadding = PaddingValues(4.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = p.accent, contentColor = p.on)) {
                                        ControlIcon(Control.CHECK, p.on, 20.dp)
                                        Spacer(Modifier.width(4.dp))
                                        Text("打卡", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                    }
                                }
                            }
                        }
                        if (done > 0 && pending.isNotEmpty()) item {
                            TextButton({ showStats(true) }, modifier = Modifier.fillMaxWidth()) {
                                Text("查看已打卡的习惯 · 可撤销")
                            }
                        }
                        if (active.any { it.reminder != null } && (!canNotify || !exact)) item {
                            TextButton({ settings(canNotify) }, modifier = Modifier.fillMaxWidth()) {
                                Text(if (!canNotify) "习惯通知已关闭，去开启 ›" else "提醒可能延迟，开启精确闹钟 ›",
                                    textAlign = TextAlign.Center)
                            }
                        }
                    } else {
                        item {
                            WeekNavigation(week, p, weeksAgo > 0, { weeksAgo++ }, { weeksAgo-- })
                            StatsLine(
                                "${weekLabel}打卡 ${habits.sumOf { it.weekCount(week) }} 次 · 累计 ${habits.sumOf { it.history.size }} 次",
                                MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, color = p.ink),
                                Modifier.fillMaxWidth()
                            )
                        }
                        if (habits.isEmpty()) item {
                            Text("还没有习惯。添加后就可以在这里查看每周的打卡记录。", color = p.ink)
                        }
                        items(habits.sortedBy { it.archived }, key = { "stats-" + it.id }) { h ->
                            HabitCard(h, p, surface, edit = { editing = h.id }, archive = { archive = h.id }) {
                                Row(Modifier.fillMaxWidth()) {
                                    WEEK.forEachIndexed { i, label ->
                                        val d = week.plusDays(i.toLong())
                                        val checked = d in h.history
                                        Column(Modifier.weight(1f).clearAndSetSemantics {
                                            contentDescription = "$d " + if (checked) "已打卡" else "未打卡"
                                        }, horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(label.toString(), color = p.ink, fontSize = 13.sp)
                                            Box(Modifier.size(32.dp).background(if (checked) habitColors[h.color] else p.soft,
                                                CircleShape), contentAlignment = Alignment.Center) {
                                                if (checked) ControlIcon(Control.CHECK, Color(0xFF38282D), 19.dp)
                                                else Text(d.dayOfMonth.toString(), color = p.ink, maxLines = 1,
                                                    fontSize = minOf(12f, 19f / LocalDensity.current.fontScale).sp)
                                            }
                                        }
                                    }
                                }
                                val count = h.weekCount(week)
                                val total = h.history.values.sum()
                                val progress = if (weeksAgo == 0L && h.perWeek > 0 && !h.archived)
                                    "$count/${h.perWeek}" else count.toString()
                                Text("$weekLabel $progress 次 · 累计 ${h.history.size} 次" +
                                    if (total > 0) "\n累计目标时长 $total 分钟" else "",
                                    fontSize = 14.sp, color = p.ink)
                                if (weeksAgo == 0L && today in h.history) {
                                    TextButton(onClick = { store.save(h.undo(today)) }) { Text("撤销今日打卡") }
                                }
                            }
                        }
                    }
                }
            }
        }
        editing?.let { id ->
            HabitEditor(habits.find { it.id == id }, p, options.pet, { editing = null }) { habit ->
                store.save(habit)
                editing = null
                if (id.isEmpty()) showStats(false)
                if (habit.reminder != null && !canNotify) ask()
            }
        }
        habits.find { it.id == archive }?.let { h ->
            val action = if (h.archived) "恢复" else "归档"
            ThemedDialog(p, options.pet, "${action}习惯？", action, { archive = null },
                confirm = {
                    store.save(h.copy(archived = !h.archived))
                    archive = null
                    if (h.archived && h.reminder != null && !canNotify) ask()
                }) {
                Text(h.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(if (h.archived) "恢复原来的计划和提醒。" else "停止提醒并移出今日列表。打卡记录会保留，随时可以恢复。")
            }
        }
    }
}

@Composable
private fun HabitCard(h: Habit, p: Palette, surface: Color, edit: () -> Unit, archive: () -> Unit,
                      content: @Composable ColumnScope.() -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(24.dp)
    Column(Modifier.fillMaxWidth().background(p.wash, shape).padding(bottom = 3.dp)
        .background(surface, shape).border(1.dp, p.wash, shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            HabitSymbol(h.icon, h.color)
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(h.title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.ink)
                Text(if (h.archived) "已归档" else h.plan, color = p.ink.copy(alpha = .8f), fontSize = 14.sp)
            }
            Box {
                IconButton(onClick = { menu = true },
                    modifier = Modifier.semantics { contentDescription = "${h.title} 更多操作" }) { ControlIcon(Control.MORE, p.ink) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (!h.archived) DropdownMenuItem(text = { Text("编辑") }, onClick = { menu = false; edit() })
                    DropdownMenuItem(text = { Text(if (h.archived) "恢复" else "归档") }, onClick = { menu = false; archive() })
                }
            }
        }
        content()
    }
}

@Composable
private fun WeekNavigation(week: LocalDate, p: Palette, hasNext: Boolean, previous: () -> Unit, next: () -> Unit) {
    val sunday = week.plusDays(6)
    val range = "${week.year}.${week.monthValue}.${week.dayOfMonth} – ${sunday.monthValue}.${sunday.dayOfMonth}"
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(previous, Modifier.semantics { contentDescription = "上周" }) {
            ControlIcon(Control.PREVIOUS, p.ink)
        }
        StatsLine(range, MaterialTheme.typography.titleSmall.copy(color = p.ink),
            Modifier.weight(1f).clearAndSetSemantics { contentDescription = "$week 至 $sunday" },
            Alignment.Center)
        IconButton(next, Modifier.semantics { contentDescription = "下周" }, enabled = hasNext) {
            ControlIcon(Control.NEXT, p.ink.copy(alpha = if (hasNext) 1f else .35f))
        }
    }
}

@OptIn(ExperimentalTextApi::class)
@Composable
private fun StatsLine(text: String, style: TextStyle, modifier: Modifier, alignment: Alignment = Alignment.CenterStart) {
    val measurer = rememberTextMeasurer()
    val bold = style.copy(fontWeight = FontWeight.Bold)
    BoxWithConstraints(modifier, contentAlignment = alignment) {
        val width = measurer.measure(text, bold, softWrap = false).size.width
        // Leave room for rounding when the device scales text to integer pixels.
        val scale = if (width <= constraints.maxWidth) 1f else .97f * constraints.maxWidth / width
        Text(text, style = bold, fontSize = bold.fontSize * scale, maxLines = 1, softWrap = false)
    }
}
