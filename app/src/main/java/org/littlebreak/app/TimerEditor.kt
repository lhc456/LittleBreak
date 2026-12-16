package org.littlebreak.app

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimerEditor(
    previous: Timer?, initial: TimerKind, p: Palette, dismiss: () -> Unit, save: (TimerConfig) -> Unit
) {
    val old = previous?.config
    var kind by rememberSaveable { mutableStateOf(old?.kind ?: initial) }
    var name by rememberSaveable { mutableStateOf(old?.name.orEmpty()) }
    var focus by rememberSaveable { mutableStateOf(((old?.seconds ?: 1500) / 60).toString()) }
    var rest by rememberSaveable { mutableStateOf(((old?.rest ?: 300) / 60).toString()) }
    var rounds by rememberSaveable { mutableStateOf((old?.rounds ?: 4).toString()) }
    val time = old?.seconds ?: 300
    var hours by rememberSaveable { mutableStateOf((time / 3600).toString()) }
    var minutes by rememberSaveable { mutableStateOf((time / 60 % 60).toString()) }
    var seconds by rememberSaveable { mutableStateOf((time % 60).toString()) }
    val title = name.trim().ifBlank { kind.label }
    val h = hours.toIntOrNull() ?: 0
    val m = minutes.toIntOrNull() ?: 0
    val s = seconds.toIntOrNull() ?: 0
    val total = h * 3600 + m * 60 + s
    val work = focus.toIntOrNull() ?: 0
    val pause = rest.toIntOrNull() ?: 0
    val count = rounds.toIntOrNull() ?: 0
    val config = when (kind) {
        TimerKind.POMODORO -> if (work in 1..180 && pause in 1..180 && count in 1..12)
            TimerConfig(kind, title, work * 60, pause * 60, count) else null
        TimerKind.COUNTDOWN -> if (m < 60 && s < 60 && total > 0)
            TimerConfig(kind, title, total) else null
        TimerKind.STOPWATCH -> TimerConfig(kind, title)
    }
    val resets = old != null && config != null && old.copy(name = title) != config &&
        (previous.running || previous.accumulated > 0)
    Dialog(onDismissRequest = dismiss) {
        Surface(shape = RoundedCornerShape(26.dp), color = p.paper, contentColor = p.ink) {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(if (old == null) "添加计时器" else "编辑${kind.label}",
                        fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    if (old == null) TimerChoices(p, kind, false) { if (it != null) kind = it }
                    OutlinedTextField(value = name, onValueChange = { if (it.length <= 24) name = it },
                        label = { Text("名称（可选）") }, placeholder = { Text(kind.label) },
                        singleLine = true, modifier = Modifier.fillMaxWidth())
                    when (kind) {
                        TimerKind.POMODORO -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                NumberBox("专注", focus, 3) { focus = it }
                                NumberBox("休息", rest, 3) { rest = it }
                                NumberBox("轮数", rounds, 2) { rounds = it }
                            }
                            Hint(if (config == null) "专注和休息各 1–180 分钟，轮数 1–12。"
                                else "专注 $work 分钟，休息 $pause 分钟。共 $count 轮，最后一轮专注后结束。", config == null)
                        }
                        TimerKind.COUNTDOWN -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                NumberBox("时", hours, 2) { hours = it }
                                NumberBox("分", minutes, 2) { minutes = it }
                                NumberBox("秒", seconds, 2) { seconds = it }
                            }
                            if (config == null) Hint(if (total == 0) "请至少设置 1 秒。" else "分和秒应在 0–59 之间。", true)
                        }
                        TimerKind.STOPWATCH -> Hint("从零开始累加，暂停后可以继续。", false)
                    }
                    if (resets) Hint("修改时长或轮数会重置这个计时器。", true)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = dismiss) { Text("取消") }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = { config?.let(save) }, enabled = config != null,
                        colors = ButtonDefaults.buttonColors(containerColor = p.accent, contentColor = p.on)) {
                        Text(when { resets -> "重置并保存"; old == null -> "添加"; else -> "保存" })
                    }
                }
            }
        }
    }
}

@Composable
private fun Hint(message: String, error: Boolean) {
    Text(message, fontSize = 14.sp, lineHeight = 21.sp,
        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RowScope.NumberBox(label: String, value: String, limit: Int, update: (String) -> Unit) {
    OutlinedTextField(value = value, onValueChange = {
        if (it.length <= limit && it.all { c -> c in '0'..'9' }) update(it)
    }, label = { Text(label) }, singleLine = true, modifier = Modifier.weight(1f),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
}
