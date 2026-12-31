package cn.edu.xyc.campus.walk.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.xyc.campus.walk.amap.MapPin
import cn.edu.xyc.campus.walk.amap.markEntrance

@Composable
internal fun EntranceEditor(pin: MapPin, onSave: (MapPin) -> Unit, onRemove: () -> Unit, onClose: () -> Unit) {
    val c = LocalWalkColors.current
    val editing = pin.draftGate != null
    var name by remember(pin) { mutableStateOf(if (editing) pin.name else "") }
    var gate by remember(pin) { mutableStateOf(pin.draftGate.orEmpty()) }
    val draft = remember(pin, name, gate) { pin.markEntrance(name, gate) }
    AlertDialog(
        onDismissRequest = onClose, containerColor = c.surface,
        title = { Text(if (editing) "修改入口" else "标注入口", color = c.text) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("请把图钉放在门口能走到的人行道上。标注只保留到关闭地图，不会自动上传。",
                    color = c.secondary, fontSize = 14.sp, lineHeight = 21.sp)
                Text("${pin.coordinates} · GCJ-02", color = c.secondary, fontSize = 12.sp)
                OutlinedTextField(name, { if (it.length <= 30) name = it }, label = { Text("楼名或地点") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next))
                OutlinedTextField(gate, { if (it.length <= 30) gate = it }, label = { Text("入口，如东门") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done))
                if (draft == null && name.isNotBlank() && gate.isNotBlank()) {
                    Text("请去掉换行或竖线", color = c.secondary, fontSize = 13.sp)
                }
                if (editing) TextButton(onClick = onRemove) { Text("删除这条标注", color = c.orbit.danger) }
            }
        },
        confirmButton = {
            Button(onClick = { draft?.let(onSave) }, enabled = draft != null,
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent)) {
                Text("保存标注")
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("取消", color = c.text) } },
    )
}

@Composable
internal fun LeaveReviewDialog(count: Int, onStay: () -> Unit, onLeave: () -> Unit, onCopyAndLeave: () -> Unit) {
    val c = LocalWalkColors.current
    AlertDialog(onDismissRequest = onStay, containerColor = c.surface,
        title = { Text("还有 $count 个待核对入口", color = c.text) },
        text = {
            Column {
                Text("关闭地图会清除本次标注。可以先复制核对单，再粘贴到聊天里。", color = c.secondary)
                TextButton(onClick = onLeave) { Text("不复制，直接退出", color = c.text) }
            }
        },
        confirmButton = { TextButton(onClick = onCopyAndLeave) { Text("复制并退出", color = c.accent) } },
        dismissButton = { TextButton(onClick = onStay) { Text("继续标注", color = c.text) } },
    )
}
