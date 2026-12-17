package org.littlebreak.app

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

internal val dialogFieldShape = RoundedCornerShape(16.dp)

@Composable
internal fun ThemedDialog(
    p: Palette, pet: Int, title: String, action: String,
    dismiss: () -> Unit, confirm: () -> Unit, enabled: Boolean = true,
    destructive: Boolean = false, content: @Composable ColumnScope.() -> Unit
) {
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.padding(12.dp).widthIn(max = 440.dp).fillMaxWidth(),
            shape = RoundedCornerShape(28.dp), color = p.paper, contentColor = p.ink,
            border = BorderStroke(1.dp, p.wash)) {
            Column {
                Row(Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(p.soft, p.wash)))
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Image(painterResource(thumbnails[pet]), null, Modifier.size(60.dp, 48.dp))
                }
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
                Row(Modifier.fillMaxWidth().padding(16.dp, 4.dp, 16.dp, 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = dismiss, modifier = Modifier.weight(.38f).heightIn(min = 48.dp),
                        contentPadding = PaddingValues(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = p.soft, contentColor = p.ink)) {
                        Text("取消", fontSize = 16.sp)
                    }
                    val scheme = MaterialTheme.colorScheme
                    Button(onClick = confirm, enabled = enabled,
                        modifier = Modifier.weight(.62f).heightIn(min = 48.dp),
                        contentPadding = PaddingValues(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (destructive) scheme.error else p.accent,
                            contentColor = if (destructive) scheme.onError else p.on)) {
                        Text(action, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                }
            }
        }
    }
}
