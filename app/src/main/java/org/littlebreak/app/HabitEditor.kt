package org.littlebreak.app

import android.app.TimePickerDialog
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.util.UUID

internal val habitColors = listOf(0xFFFFA66D, 0xFF86DAB4, 0xFF92C9FF, 0xFFBDACFA, 0xFFFF9CBD, 0xFFFFD567)
    .map { Color(it) }
private val colorNames = listOf("杏橙", "薄荷绿", "晴空蓝", "薰衣草紫", "莓果粉", "奶油黄")
internal const val WEEK = "一二三四五六日"
private val iconInk = Color(0xFF38282D)

@Composable
internal fun HabitSymbol(icon: HabitIcon, color: Int, size: Dp = 46.dp) {
    Box(Modifier.size(size).background(habitColors[color], RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center) {
        ControlIcon(Control.valueOf(icon.name), iconInk, 26.dp)
    }
}

@Composable
internal fun HabitSwitch(p: Palette, labels: List<String>, second: Boolean, choose: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().background(p.soft, RoundedCornerShape(22.dp))
        .padding(4.dp).selectableGroup()) {
        labels.forEachIndexed { i, title ->
            val chosen = second == (i == 1)
            Box(Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                .background(if (chosen) p.ink else Color.Transparent)
                .selectable(chosen, role = Role.Tab, onClick = { choose(i == 1) })
                .heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                Text(title, color = if (chosen) p.paper else p.ink, fontSize = 16.sp,
                    fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HabitEditor(old: Habit?, p: Palette, dismiss: () -> Unit, save: (Habit) -> Unit) {
    var title by rememberSaveable { mutableStateOf(old?.title.orEmpty()) }
    var icon by rememberSaveable { mutableStateOf(old?.icon ?: HabitIcon.SPORT) }
    var color by rememberSaveable { mutableStateOf(old?.color ?: 0) }
    var weekly by rememberSaveable { mutableStateOf((old?.perWeek ?: 0) > 0) }
    var quota by rememberSaveable { mutableStateOf(old?.perWeek?.takeIf { it > 0 } ?: 2) }
    var duration by rememberSaveable { mutableStateOf(old?.minutes?.takeIf { it > 0 }?.toString().orEmpty()) }
    var alerts by rememberSaveable { mutableStateOf(old?.reminder != null) }
    var minute by rememberSaveable { mutableStateOf(old?.reminder ?: 19 * 60) }
    var days by rememberSaveable { mutableStateOf(old?.weekdays ?: 127) }
    val minutes = duration.toIntOrNull() ?: 0
    val validTime = duration.isEmpty() || minutes in 1..1440
    val context = LocalContext.current
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.padding(12.dp).widthIn(max = 480.dp).fillMaxWidth(),
            shape = RoundedCornerShape(26.dp), color = p.paper, contentColor = p.ink) {
            Column(Modifier.padding(horizontal = 15.dp, vertical = 12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (old == null) "添加习惯" else "编辑习惯", fontSize = 21.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f))
                    TextButton(onClick = dismiss) { Text("取消") }
                }
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    OutlinedTextField(title, { if (it.length <= 24) title = it }, Modifier.fillMaxWidth(),
                        label = { Text("习惯名称") }, placeholder = { Text("例如，晚饭后散步") }, singleLine = true)

                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
                        horizontalArrangement = Arrangement.SpaceEvenly) {
                        HabitIcon.values().forEach { item ->
                            val active = icon == item
                            Column(Modifier.widthIn(min = 50.dp).clip(RoundedCornerShape(14.dp))
                                .selectable(active, role = Role.RadioButton, onClick = {
                                    if (title.isBlank() || title == icon.label) title = item.label
                                    icon = item
                                }).padding(vertical = 3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                if (active) HabitSymbol(item, color, 40.dp)
                                else Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                                    ControlIcon(Control.valueOf(item.name), p.ink)
                                }
                                Text(item.label, fontSize = minOf(13f, 21f / LocalDensity.current.fontScale).sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
                        horizontalArrangement = Arrangement.SpaceEvenly) {
                        habitColors.forEachIndexed { index, c ->
                            Box(Modifier.size(50.dp, 48.dp).clip(CircleShape)
                                .selectable(color == index, role = Role.RadioButton, onClick = { color = index })
                                .semantics { contentDescription = colorNames[index] }, contentAlignment = Alignment.Center) {
                                Box(Modifier.size(34.dp).background(c, CircleShape), contentAlignment = Alignment.Center) {
                                    if (color == index) ControlIcon(Control.CHECK, iconInk, 21.dp)
                                }
                            }
                        }
                    }
                    HabitSwitch(p, listOf("每天", "每周"), weekly) { weekly = it }
                    if (weekly) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("每周目标", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                            IconButton({ quota-- }, enabled = quota > 1,
                                modifier = Modifier.semantics { contentDescription = "减少次数" }) { Text("−", fontSize = 24.sp) }
                            Text("$quota 次", fontWeight = FontWeight.Bold)
                            IconButton({ quota++ }, enabled = quota < 7,
                                modifier = Modifier.semantics { contentDescription = "增加次数" }) { ControlIcon(Control.PLUS, p.ink) }
                        }
                        Text("周一重置，每天最多打卡一次。", fontSize = 13.sp)
                    }
                    OutlinedTextField(duration, { if (it.length <= 4 && it.all { c -> c in '0'..'9' }) duration = it },
                        Modifier.fillMaxWidth(), label = { Text("每次时长（分钟，可选）") },
                        placeholder = { Text("留空只打卡") }, singleLine = true, isError = !validTime,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    if (!validTime) Text("请填 1～1440 分钟，或留空。", color = MaterialTheme.colorScheme.error)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("定时提醒", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        if (alerts) TextButton(onClick = {
                            TimePickerDialog(context, { _, h, m -> minute = h * 60 + m },
                                minute / 60, minute % 60, true).show()
                        }, colors = ButtonDefaults.textButtonColors(containerColor = p.soft, contentColor = p.ink)) {
                            Text(minute.clockText() + " ›", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                        Switch(checked = alerts, onCheckedChange = { alerts = it },
                            modifier = Modifier.semantics { contentDescription = "定时提醒" },
                            colors = SwitchDefaults.colors(checkedTrackColor = p.accent, checkedThumbColor = p.on))
                    }
                    if (alerts && weekly) {
                        Text("提醒日 · 其他日子也能打卡", fontSize = 14.sp)
                        BoxWithConstraints(Modifier.fillMaxWidth()) {
                            val columns = if (maxWidth >= 336.dp) 7 else 4
                            Column {
                                for (group in WEEK.indices.chunked(columns)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                        for (i in group) {
                                            val mask = 1 shl i
                                            val enabled = days and mask != 0
                                            Box(Modifier.size(48.dp).clip(CircleShape)
                                                .toggleable(enabled, role = Role.Checkbox) { days = days xor mask }
                                                .semantics { contentDescription = "周${WEEK[i]}" }, contentAlignment = Alignment.Center) {
                                                Box(Modifier.size(38.dp).background(if (enabled) p.ink else p.soft,
                                                    CircleShape), contentAlignment = Alignment.Center) {
                                                    Text(WEEK[i].toString(), color = if (enabled) p.paper else p.ink)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Text(if (days == 0) "至少选择一个提醒日。" else "本周达标后自动停止提醒。", fontSize = 13.sp,
                            color = if (days == 0) MaterialTheme.colorScheme.error else p.ink)
                    }
                    Spacer(Modifier.height(1.dp))
                }
                Button(onClick = {
                    val base = old ?: Habit(UUID.randomUUID().toString(), title.trim())
                    save(base.copy(title = title.trim(), icon = icon, color = color,
                        perWeek = if (weekly) quota else 0, minutes = minutes,
                        reminder = if (alerts) minute else null, weekdays = if (days == 0) 127 else days))
                }, enabled = title.isNotBlank() && validTime && !(alerts && weekly && days == 0),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = p.accent, contentColor = p.on)) {
                    Text(if (old == null) "添加习惯" else "保存修改", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
