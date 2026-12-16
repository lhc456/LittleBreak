package org.littlebreak.app

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal enum class AppTab(val label: String, val icon: Control) {
    HOME("用屏提醒", Control.BELL), TIMERS("计时器", Control.WATCH), HABITS("习惯", Control.HABIT)
}

@Composable
internal fun BottomTabs(
    prefs: Options, current: AppTab, select: (AppTab) -> Unit
) {
    val dark = if (prefs.night == -1) isSystemInDarkTheme() else prefs.night == 1
    val p = palette(prefs.pet, dark, if (prefs.custom) prefs.hue.toFloat() else null)
    val compact = LocalConfiguration.current.screenHeightDp < 480
    Column(Modifier.fillMaxWidth().background(p.paper), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.fillMaxWidth().height(1.dp).background(p.ink.copy(alpha = .12f)))
        Row(Modifier.widthIn(max = 540.dp).fillMaxWidth().selectableGroup()
            .padding(horizontal = 8.dp, vertical = if (compact) 0.dp else 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (tab in AppTab.values()) {
                val selected = current == tab
                val label = tab.label
                val icon: @Composable () -> Unit = {
                    Box(Modifier.size(if (compact) 40.dp else 64.dp, 32.dp)
                        .background(if (selected) p.accent else Color.Transparent, CircleShape),
                        contentAlignment = Alignment.Center) {
                        ControlIcon(tab.icon,
                            if (selected) p.on else p.ink)
                    }
                }
                val title: @Composable () -> Unit = {
                    Text(label, color = p.ink, fontSize = 13.sp, lineHeight = 18.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                }
                Box(Modifier.weight(1f).clip(CircleShape)
                    .selectable(selected, role = Role.Tab, onClick = { select(tab) })
                    .heightIn(min = if (compact) 48.dp else 60.dp), contentAlignment = Alignment.Center) {
                    if (compact) {
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            icon()
                            title()
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            icon()
                            title()
                        }
                    }
                }
            }
        }
    }
}
